package com.xposed.wetypehook.wetype.graphics

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.LruCache
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal const val BACKGROUND_IMAGE_DIRECTORY = "wetype_ui_enhanced"
private const val SOURCE_FILE_PREFIX = "background_source_"
private const val SOURCE_FILE_SUFFIX = ".webp"
private const val LEGACY_SOURCE_FILE = "background_source.webp"
private const val TAG = "MIUIIME.BgImage"
private const val MAX_SOURCE_SIZE = 2048
private const val MAX_RUNTIME_DECODE_SIZE = 1280
private const val PREVIEW_DECODE_SIZE = 512
private const val MIN_TARGET_WIDTH = 512
private const val MAX_TARGET_WIDTH = 1024
private const val FALLBACK_TARGET_WIDTH = 720
private const val CACHE_BITMAP_COUNT = 3
private const val DISK_CACHE_DIRECTORY = "cache"
private const val MAX_DISK_CACHE_FILES = 8
private const val DISK_CACHE_VERSION = 1
private const val HEX_DIGITS = "0123456789abcdef"

/** 背景图片的完整渲染参数；参与 BackgroundStyle 的相等比较。 */
internal data class WeTypeBackgroundImageSpec(
    val path: String,
    val version: Long,
    val crop: WeTypeCrop,
    val opacity: Int,
    val blur: Int,
    val dim: Int,
    val darkDim: Int,
    val scaleMode: WeTypeBackgroundScaleMode
)

/**
 * 图片的导入、解码、裁剪、预模糊与缓存。
 *
 * 模糊只做一次并缓存成小图；键盘绘制时只是把这张小图放大，不会每帧跑模糊。
 */
internal object WeTypeBackgroundImageStore {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "WeTypeBgImage").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val cacheLock = Any()
    private val bitmapCache = object : LruCache<String, Bitmap>(CACHE_BITMAP_COUNT) {}
    // 预览只需要 256px，源图按 512px 解码并复用，避免每次拖动模糊滑杆都重新解码 1280px。
    private val previewSourceCache = object : LruCache<String, Bitmap>(1) {}

    fun relativeSourcePath(): String =
        "$BACKGROUND_IMAGE_DIRECTORY/${SOURCE_FILE_PREFIX}${System.currentTimeMillis()}$SOURCE_FILE_SUFFIX"

    fun directory(context: Context): File =
        File(context.filesDir, BACKGROUND_IMAGE_DIRECTORY).apply { mkdirs() }

    fun sourceFile(context: Context, path: String): File? {
        if (path.isEmpty()) return null
        return runCatching {
            val root = directory(context).canonicalFile
            val file = File(context.filesDir, path).canonicalFile
            if (!file.path.startsWith(root.path + File.separator) || !file.isFile) null else file
        }.getOrNull()
    }

    /** 从系统文件选择器复制并压缩源图，返回可存进设置的相对路径。 */
    fun importFromUri(context: Context, uri: Uri): String? {
        val bitmap = runCatching {
            decodeImage(ImageDecoder.createSource(context.contentResolver, uri), MAX_SOURCE_SIZE)
        }.onFailure {
            Log.e(TAG, "Failed to decode selected image", it)
        }.getOrNull() ?: return null
        val directory = directory(context)
        val relativePath = relativeSourcePath()
        val fileName = File(relativePath).name
        val temporary = File(directory, "$fileName.tmp")
        val target = File(directory, fileName)
        val imported = runCatching {
            temporary.outputStream().use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, 92, output)) {
                    "Failed to encode selected image"
                }
            }
            if (!temporary.renameTo(target)) {
                target.delete()
                check(temporary.renameTo(target)) { "Failed to replace background image" }
            }
            true
        }.onFailure {
            Log.e(TAG, "Failed to import background image", it)
        }.getOrDefault(false)
        temporary.delete()
        if (!imported) return null
        if (!bitmap.isRecycled) bitmap.recycle()
        synchronized(cacheLock) {
            bitmapCache.evictAll()
            previewSourceCache.evictAll()
        }
        return relativePath
    }

    /**
     * 清理不再被设置引用的源图。选图后用户可能取消保存，所以旧图会保留到下一次成功保存。
     */
    fun prune(context: Context, keepPath: String) {
        val directory = directory(context)
        val keepName = if (keepPath.isEmpty()) "" else File(keepPath).name
        directory.listFiles()?.forEach { file ->
            val name = file.name
            val isSource = name == LEGACY_SOURCE_FILE ||
                (name.startsWith(SOURCE_FILE_PREFIX) && name.endsWith(SOURCE_FILE_SUFFIX))
            if ((isSource && name != keepName) || name.endsWith(".tmp")) {
                file.delete()
            }
        }
        if (keepPath.isEmpty()) {
            diskCacheDirectory(context).listFiles()?.forEach { it.delete() }
        } else {
            trimDiskCache(context)
        }
        synchronized(cacheLock) {
            bitmapCache.evictAll()
            previewSourceCache.evictAll()
        }
    }

    fun delete(context: Context, path: String): Boolean {
        val file = sourceFile(context, path)
        synchronized(cacheLock) {
            bitmapCache.evictAll()
            previewSourceCache.evictAll()
        }
        return file == null || !file.exists() || file.delete()
    }

    /** 裁剪页使用的源图，限制尺寸避免大图占用过多内存。 */
    fun loadSourceForCrop(context: Context, path: String, maxSize: Int = 1280): Bitmap? {
        val file = sourceFile(context, path) ?: return null
        return runCatching {
            decodeImage(ImageDecoder.createSource(file), maxSize)
        }.onFailure {
            Log.e(TAG, "Failed to decode background source", it)
        }.getOrNull()
    }

    fun peek(
        context: Context,
        spec: WeTypeBackgroundImageSpec,
        carrierWidthPx: Int,
        density: Float
    ): Bitmap? {
        val file = sourceFile(context, spec.path) ?: return null
        val targetWidth = targetWidthFor(carrierWidthPx)
        val key = cacheKey(spec, file, targetWidth, carrierWidthPx, density)
        return synchronized(cacheLock) { bitmapCache.get(key) }
    }

    /** 设置页缩略图/预览使用的小图，同步解码（调用方应在 IO 线程）。 */
    fun loadPreview(
        context: Context,
        spec: WeTypeBackgroundImageSpec,
        targetWidthPx: Int = 256
    ): Bitmap? {
        val file = sourceFile(context, spec.path) ?: return null
        val targetWidth = targetWidthPx.coerceIn(128, 512)
        val carrierWidth = context.resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val density = context.resources.displayMetrics.density
        val key = cacheKey(spec, file, targetWidth, carrierWidth, density)
        synchronized(cacheLock) { bitmapCache.get(key) }?.let { return it }
        val source = previewSource(context, file, spec) ?: return null
        val blurred = runCatching {
            renderBlocking(source, spec, targetWidth, carrierWidth, density, recycleSource = false)
        }.onFailure {
            Log.e(TAG, "Failed to prepare background preview", it)
        }.getOrNull() ?: return null
        synchronized(cacheLock) { bitmapCache.put(key, blurred) }
        return blurred
    }

    /** 进程启动后从磁盘缓存预热运行时 bitmap；没有磁盘结果时不做任何事。 */
    fun preload(
        context: Context,
        spec: WeTypeBackgroundImageSpec,
        carrierWidthPx: Int,
        density: Float
    ) {
        val file = sourceFile(context, spec.path) ?: return
        val targetWidth = targetWidthFor(carrierWidthPx)
        val key = cacheKey(spec, file, targetWidth, carrierWidthPx, density)
        if (synchronized(cacheLock) { bitmapCache.get(key) } != null) return
        if (!diskCacheFile(context, key).isFile) return
        executor.execute {
            if (synchronized(cacheLock) { bitmapCache.get(key) } != null) return@execute
            val bitmap = readDiskBitmap(context, key) ?: return@execute
            synchronized(cacheLock) { bitmapCache.put(key, bitmap) }
        }
    }

    fun loadAsync(
        context: Context,
        spec: WeTypeBackgroundImageSpec,
        carrierWidthPx: Int,
        density: Float,
        callback: (Bitmap?) -> Unit
    ) {
        val file = sourceFile(context, spec.path)
        if (file == null) {
            callback(null)
            return
        }
        val targetWidth = targetWidthFor(carrierWidthPx)
        val key = cacheKey(spec, file, targetWidth, carrierWidthPx, density)
        synchronized(cacheLock) { bitmapCache.get(key) }?.let {
            callback(it)
            return
        }
        executor.execute {
            // 预加载或另一个 drawable 可能已经填好缓存，避免重复解码和模糊。
            synchronized(cacheLock) { bitmapCache.get(key) }?.let {
                mainHandler.post { callback(it) }
                return@execute
            }
            val diskBitmap = readDiskBitmap(context, key)
            val bitmap = diskBitmap ?: runCatching {
                loadBlocking(context, file, spec, targetWidth, carrierWidthPx, density, key)
            }.onFailure {
                Log.e(TAG, "Failed to prepare background image", it)
            }.getOrNull()
            if (diskBitmap != null) {
                synchronized(cacheLock) { bitmapCache.put(key, diskBitmap) }
            }
            mainHandler.post { callback(bitmap) }
        }
    }

    private fun loadBlocking(
        context: Context,
        file: File,
        spec: WeTypeBackgroundImageSpec,
        targetWidth: Int,
        carrierWidthPx: Int,
        density: Float,
        key: String
    ): Bitmap? {
        val decodedRaw = decodeImage(ImageDecoder.createSource(file), MAX_RUNTIME_DECODE_SIZE)
            ?: return null
        // getPixels()/blur 只接受软件 ARGB_8888；HDR 图可能解出 RGBA_F16。
        val decoded = ensureArgb8888(decodedRaw, recycleOriginal = true)
        val result = renderBlocking(
            source = decoded,
            spec = spec,
            targetWidth = targetWidth,
            carrierWidthPx = carrierWidthPx,
            density = density,
            recycleSource = true
        )
        synchronized(cacheLock) { bitmapCache.put(key, result) }
        writeDiskBitmap(context, key, result)
        return result
    }

    private fun previewSource(
        context: Context,
        file: File,
        spec: WeTypeBackgroundImageSpec
    ): Bitmap? {
        val key = "preview|v$DISK_CACHE_VERSION|${spec.path}|${file.lastModified()}|${spec.version}"
        synchronized(cacheLock) { previewSourceCache.get(key) }?.let { return it }
        val decoded = decodeImage(ImageDecoder.createSource(file), PREVIEW_DECODE_SIZE)
            ?: return null
        val source = ensureArgb8888(decoded, recycleOriginal = true)
        synchronized(cacheLock) { previewSourceCache.put(key, source) }
        return source
    }

    private fun renderBlocking(
        source: Bitmap,
        spec: WeTypeBackgroundImageSpec,
        targetWidth: Int,
        carrierWidthPx: Int,
        density: Float,
        recycleSource: Boolean
    ): Bitmap {
        val pixelRect = cropToPixelRect(spec.crop, source.width, source.height)
        val cropped = if (pixelRect.left == 0 && pixelRect.top == 0 &&
            pixelRect.right == source.width && pixelRect.bottom == source.height
        ) {
            source
        } else {
            Bitmap.createBitmap(
                source,
                pixelRect.left,
                pixelRect.top,
                pixelRect.width,
                pixelRect.height
            )
        }
        val scaledWidth = targetWidth.coerceAtLeast(1)
        val targetHeight = (cropped.height * scaledWidth.toFloat() / cropped.width)
            .roundToInt()
            .coerceAtLeast(1)
        val scaled = if (cropped.width == scaledWidth && cropped.height == targetHeight) {
            cropped
        } else {
            Bitmap.createScaledBitmap(cropped, scaledWidth, targetHeight, true)
        }
        val radius = blurRadiusForTarget(spec.blur, density, scaledWidth, carrierWidthPx)
        val blurred = if (radius >= 0.5f) {
            blurBitmap(scaled, radius.roundToInt().coerceAtLeast(1))
        } else {
            scaled
        }
        if (recycleSource && source !== blurred) source.recycle()
        if (cropped !== blurred && cropped !== source) cropped.recycle()
        if (scaled !== blurred && scaled !== source && scaled !== cropped) scaled.recycle()
        return blurred
    }

    private fun ensureArgb8888(bitmap: Bitmap, recycleOriginal: Boolean): Bitmap {
        if (bitmap.config == Bitmap.Config.ARGB_8888) return bitmap
        val converted = bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return bitmap
        if (recycleOriginal && !bitmap.isRecycled) bitmap.recycle()
        return converted
    }

    private fun diskCacheDirectory(context: Context): File =
        File(directory(context), DISK_CACHE_DIRECTORY).apply { mkdirs() }

    private fun diskCacheFile(context: Context, key: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
        val name = buildString(digest.size * 2) {
            digest.forEach { byte ->
                val value = byte.toInt() and 0xFF
                append(HEX_DIGITS[value ushr 4])
                append(HEX_DIGITS[value and 0x0F])
            }
        }.substring(0, 32)
        return File(diskCacheDirectory(context), "bg_$name.webp")
    }

    private fun readDiskBitmap(context: Context, key: String): Bitmap? {
        val file = diskCacheFile(context, key)
        if (!file.isFile) return null
        val decoded = runCatching {
            BitmapFactory.decodeFile(file.absolutePath)
        }.onFailure {
            Log.e(TAG, "Failed to read background cache", it)
        }.getOrNull()
        if (decoded == null) {
            file.delete()
            return null
        }
        return ensureArgb8888(decoded, recycleOriginal = true)
    }

    private fun writeDiskBitmap(context: Context, key: String, bitmap: Bitmap) {
        runCatching {
            val directory = diskCacheDirectory(context)
            val target = diskCacheFile(context, key)
            val temporary = File(directory, "${target.name}.tmp")
            temporary.outputStream().use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, output)) {
                    "Failed to encode background cache"
                }
            }
            if (!temporary.renameTo(target)) {
                target.delete()
                check(temporary.renameTo(target)) { "Failed to replace background cache" }
            }
            trimDiskCache(context)
        }.onFailure {
            Log.e(TAG, "Failed to write background cache", it)
        }
    }

    private fun trimDiskCache(context: Context) {
        val files = diskCacheDirectory(context).listFiles() ?: return
        files.filter { it.name.endsWith(".tmp") }.forEach { it.delete() }
        val cached = files.filter { it.isFile && it.name.startsWith("bg_") }
        if (cached.size <= MAX_DISK_CACHE_FILES) return
        cached.sortedBy { it.lastModified() }
            .take(cached.size - MAX_DISK_CACHE_FILES)
            .forEach { it.delete() }
    }

    private fun targetWidthFor(carrierWidthPx: Int): Int {
        if (carrierWidthPx <= 0) return FALLBACK_TARGET_WIDTH
        return (carrierWidthPx / 2).coerceIn(MIN_TARGET_WIDTH, MAX_TARGET_WIDTH)
    }

    private fun cacheKey(
        spec: WeTypeBackgroundImageSpec,
        file: File,
        targetWidth: Int,
        carrierWidthPx: Int,
        density: Float
    ): String = buildString {
        append("v$DISK_CACHE_VERSION")
        append('|').append(spec.path)
        append('|').append(file.lastModified())
        append('|').append(spec.version)
        append('|').append(WeTypeCrop.format(spec.crop))
        append('|').append(spec.blur)
        append('|').append(targetWidth)
        append('|').append(carrierWidthPx)
        append('|').append((density * 100f).roundToInt())
    }

    private fun decodeImage(source: ImageDecoder.Source, maxSize: Int): Bitmap? {
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val sourceWidth = info.size.width
            val sourceHeight = info.size.height
            val longest = max(sourceWidth, sourceHeight)
            if (longest > maxSize && longest > 0) {
                val scale = maxSize.toFloat() / longest
                decoder.setTargetSize(
                    (sourceWidth * scale).roundToInt().coerceAtLeast(1),
                    (sourceHeight * scale).roundToInt().coerceAtLeast(1)
                )
            }
        }
    }

    /** 三遍滑动窗口 box blur，近似高斯；在后台线程执行。 */
    private fun blurBitmap(source: Bitmap, radius: Int): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= 0 || height <= 0) return source
        val safeRadius = radius.coerceIn(1, max(width, height) / 2)
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        var current = pixels
        var scratch = IntArray(pixels.size)
        repeat(3) {
            boxBlurPass(current, scratch, width, height, safeRadius, horizontal = true)
            boxBlurPass(scratch, current, width, height, safeRadius, horizontal = false)
        }
        return Bitmap.createBitmap(current, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun boxBlurPass(
        source: IntArray,
        target: IntArray,
        width: Int,
        height: Int,
        radius: Int,
        horizontal: Boolean
    ) {
        val lineCount = if (horizontal) height else width
        val lineLength = if (horizontal) width else height
        val safeRadius = radius.coerceAtMost(lineLength - 1)
        val window = safeRadius * 2 + 1
        for (line in 0 until lineCount) {
            var sumAlpha = 0
            var sumRed = 0
            var sumGreen = 0
            var sumBlue = 0
            for (offset in -safeRadius..safeRadius) {
                val pixel = source[pixelIndex(line, offset, width, lineLength, horizontal)]
                sumAlpha += (pixel ushr 24) and 0xFF
                sumRed += (pixel ushr 16) and 0xFF
                sumGreen += (pixel ushr 8) and 0xFF
                sumBlue += pixel and 0xFF
            }
            for (position in 0 until lineLength) {
                val color = ((sumAlpha / window) shl 24) or
                    ((sumRed / window) shl 16) or
                    ((sumGreen / window) shl 8) or
                    (sumBlue / window)
                target[pixelIndex(line, position, width, lineLength, horizontal)] = color
                val addIndex = clampIndex(position + safeRadius + 1, lineLength)
                val removeIndex = clampIndex(position - safeRadius, lineLength)
                val add = source[pixelIndex(line, addIndex, width, lineLength, horizontal)]
                val remove = source[pixelIndex(line, removeIndex, width, lineLength, horizontal)]
                sumAlpha += ((add ushr 24) and 0xFF) - ((remove ushr 24) and 0xFF)
                sumRed += ((add ushr 16) and 0xFF) - ((remove ushr 16) and 0xFF)
                sumGreen += ((add ushr 8) and 0xFF) - ((remove ushr 8) and 0xFF)
                sumBlue += (add and 0xFF) - (remove and 0xFF)
            }
        }
    }

    private fun pixelIndex(
        line: Int,
        position: Int,
        width: Int,
        lineLength: Int,
        horizontal: Boolean
    ): Int {
        val clamped = clampIndex(position, lineLength)
        return if (horizontal) line * width + clamped else clamped * width + line
    }

    private fun clampIndex(index: Int, length: Int): Int = when {
        index < 0 -> 0
        index >= length -> length - 1
        else -> index
    }
}

/**
 * 把预模糊 bitmap 画到 carrier 背景层。图片异步加载，加载完成前只画 tint/系统模糊。
 */
internal class WeTypeBackgroundImageDrawable(
    private val context: Context,
    private val spec: WeTypeBackgroundImageSpec,
    private val onReady: (() -> Unit)? = null
) : Drawable() {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
        isFilterBitmap = true
        isAntiAlias = true
    }
    private var bitmap: Bitmap? = null
    private var loading = false
    private var failed = false
    private var readyNotified = false
    private var generation = 0
    private var alphaOverride = 255
    private var lastRequestedWidth = 0

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val width = bounds.width()
        if (width <= 0) return
        if (width != lastRequestedWidth) {
            failed = false
        }
        if (width != lastRequestedWidth && loading) {
            generation++
            loading = false
        }
        lastRequestedWidth = width
        val cached = WeTypeBackgroundImageStore.peek(
            context,
            spec,
            width,
            context.resources.displayMetrics.density
        )
        if (cached != null) {
            bitmap = cached
            loading = false
            notifyReady()
            invalidateSelf()
        } else if (!loading && !failed) {
            requestLoad(width)
        }
    }

    override fun draw(canvas: Canvas) {
        val bounds = bounds
        if (bounds.isEmpty) return
        val current = bitmap ?: run {
            if (!failed) requestLoad(bounds.width())
            return
        }
        paint.alpha = (spec.opacity.coerceIn(0, 255) * alphaOverride / 255).coerceIn(0, 255)
        if (spec.scaleMode == WeTypeBackgroundScaleMode.Stretch) {
            canvas.drawBitmap(current, null, RectF(bounds), paint)
        } else {
            val target = centerCropDrawRect(
                current.width,
                current.height,
                bounds.width(),
                bounds.height()
            )
            val save = canvas.save()
            canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
            canvas.drawBitmap(
                current,
                null,
                RectF(target.left, target.top, target.right, target.bottom),
                paint
            )
            canvas.restoreToCount(save)
        }
    }

    private fun requestLoad(width: Int) {
        if (loading || failed || width <= 0) return
        loading = true
        val requestGeneration = ++generation
        WeTypeBackgroundImageStore.loadAsync(
            context,
            spec,
            width,
            context.resources.displayMetrics.density
        ) { loaded ->
            if (requestGeneration != generation) return@loadAsync
            loading = false
            if (loaded == null) failed = true
            bitmap = loaded
            if (loaded != null) notifyReady()
            invalidateSelf()
        }
    }

    private fun notifyReady() {
        if (readyNotified) return
        readyNotified = true
        val current = bitmap ?: return
        // 图片有透明区域时不能去掉系统背景模糊，否则透明处会直接透出清晰的 App 内容。
        // 用 16x16 采样快速判断，避免在主线程扫描整张 bitmap。
        if (!isLikelyOpaque(current)) return
        runCatching { onReady?.invoke() }
    }

    private fun isLikelyOpaque(bitmap: Bitmap): Boolean {
        if (bitmap.width <= 0 || bitmap.height <= 0) return true
        val stepX = (bitmap.width / 16).coerceAtLeast(1)
        val stepY = (bitmap.height / 16).coerceAtLeast(1)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                if (Color.alpha(bitmap.getPixel(x, y)) < 255) return false
                x += stepX
            }
            y += stepY
        }
        return true
    }

    override fun setAlpha(alpha: Int) {
        alphaOverride = alpha.coerceIn(0, 255)
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
