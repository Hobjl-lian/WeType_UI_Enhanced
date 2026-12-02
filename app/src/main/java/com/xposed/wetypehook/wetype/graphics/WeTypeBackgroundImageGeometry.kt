package com.xposed.wetypehook.wetype.graphics

import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** 归一化的图片裁剪区域，四个分量都在 0..1。 */
internal data class WeTypeCrop(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    companion object {
        val FULL = WeTypeCrop(0f, 0f, 1f, 1f)

        fun parse(value: String): WeTypeCrop {
            val parts = value.split(',')
            if (parts.size != 4) return FULL
            val values = parts.map { it.trim().toFloatOrNull() ?: return FULL }
            val left = values[0].coerceIn(0f, 1f)
            val top = values[1].coerceIn(0f, 1f)
            val right = values[2].coerceIn(0f, 1f)
            val bottom = values[3].coerceIn(0f, 1f)
            val normalized = WeTypeCrop(
                left = min(left, right),
                top = min(top, bottom),
                right = max(left, right),
                bottom = max(top, bottom)
            )
            return if (normalized.width < MIN_SIZE || normalized.height < MIN_SIZE) FULL
            else normalized
        }

        fun format(crop: WeTypeCrop): String {
            val safe = WeTypeCrop(
                left = crop.left.coerceIn(0f, 1f),
                top = crop.top.coerceIn(0f, 1f),
                right = crop.right.coerceIn(0f, 1f),
                bottom = crop.bottom.coerceIn(0f, 1f)
            )
            return String.format(
                Locale.US,
                "%.4f,%.4f,%.4f,%.4f",
                safe.left,
                safe.top,
                safe.right,
                safe.bottom
            )
        }

        private const val MIN_SIZE = 0.005f
    }
}

internal data class WeTypeIntRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

internal data class WeTypeDrawRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

internal data class WeTypeCropViewport(
    val zoom: Float,
    val offsetX: Float,
    val offsetY: Float
)

internal enum class WeTypeBackgroundScaleMode(val value: Int) {
    Crop(0),
    Stretch(1);

    companion object {
        fun fromValue(value: Int): WeTypeBackgroundScaleMode =
            if (value == Stretch.value) Stretch else Crop
    }
}

/** 把归一化裁剪区域换算成源图像素区域，坐标会夹在图像范围内。 */
internal fun cropToPixelRect(crop: WeTypeCrop, width: Int, height: Int): WeTypeIntRect {
    if (width <= 0 || height <= 0) return WeTypeIntRect(0, 0, 0, 0)
    val left = (crop.left * width).toInt().coerceIn(0, width - 1)
    val top = (crop.top * height).toInt().coerceIn(0, height - 1)
    val right = (crop.right * width).toInt().coerceIn(left + 1, width)
    val bottom = (crop.bottom * height).toInt().coerceIn(top + 1, height)
    return WeTypeIntRect(left, top, right, bottom)
}

/** center-crop 的目标矩形；overscan 稍微放大以避免放大过滤在边缘露出透明像素。 */
internal fun centerCropDrawRect(
    bitmapWidth: Int,
    bitmapHeight: Int,
    viewWidth: Int,
    viewHeight: Int,
    overscan: Float = 1.02f
): WeTypeDrawRect {
    if (bitmapWidth <= 0 || bitmapHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) {
        return WeTypeDrawRect(0f, 0f, 0f, 0f)
    }
    val scale = max(
        viewWidth.toFloat() / bitmapWidth,
        viewHeight.toFloat() / bitmapHeight
    ) * overscan.coerceAtLeast(1f)
    val drawWidth = bitmapWidth * scale
    val drawHeight = bitmapHeight * scale
    val left = (viewWidth - drawWidth) / 2f
    val top = (viewHeight - drawHeight) / 2f
    return WeTypeDrawRect(left, top, left + drawWidth, top + drawHeight)
}

/**
 * 模糊半径换算：0–100 映射到约 0–5dp 的 box-blur 半径（三遍叠加约等于该值的 1.7 倍高斯 sigma），
 * 再按“预模糊小图宽度 / 键盘宽度”缩放到小图坐标系。
 *
 * 注意不要沿用系统背景模糊的 0–100 直通或 blur/3 dp：对 720px 小图会产生 30–40px 的 box 半径，
 * 三遍后整张图会被抹成纯色。图片模糊的观感尺度必须比系统取景模糊小一个量级。
 */
internal fun blurRadiusForTarget(
    blur: Int,
    density: Float,
    targetWidth: Int,
    carrierWidth: Int
): Float {
    if (blur <= 0 || targetWidth <= 0 || carrierWidth <= 0) return 0f
    val displayRadius = (blur / 20f) * density
    return displayRadius * targetWidth / carrierWidth
}

/**
 * 由已有裁剪区域反推裁剪进页面需要的缩放/位移。
 * zoom 相对于“图片覆盖取景框”的最小缩放；offset 是取景框像素坐标。
 */
internal fun viewportForCrop(
    crop: WeTypeCrop,
    imageWidth: Int,
    imageHeight: Int,
    viewportWidth: Int,
    viewportHeight: Int
): WeTypeCropViewport {
    if (imageWidth <= 0 || imageHeight <= 0 || viewportWidth <= 0 || viewportHeight <= 0) {
        return WeTypeCropViewport(1f, 0f, 0f)
    }
    val baseScale = max(
        viewportWidth.toFloat() / imageWidth,
        viewportHeight.toFloat() / imageHeight
    )
    val cropWidth = (crop.width * imageWidth).coerceAtLeast(1f)
    val cropHeight = (crop.height * imageHeight).coerceAtLeast(1f)
    val displayScale = max(
        viewportWidth.toFloat() / cropWidth,
        viewportHeight.toFloat() / cropHeight
    )
    val zoom = (displayScale / baseScale).coerceAtLeast(1f)
    val cropCenterX = (crop.left + crop.right) / 2f * imageWidth
    val cropCenterY = (crop.top + crop.bottom) / 2f * imageHeight
    val offsetX = (imageWidth / 2f - cropCenterX) * displayScale
    val offsetY = (imageHeight / 2f - cropCenterY) * displayScale
    val clamped = clampViewport(
        WeTypeCropViewport(zoom, offsetX, offsetY),
        imageWidth,
        imageHeight,
        viewportWidth,
        viewportHeight
    )
    return clamped
}

/** 由当前缩放/位移反推归一化裁剪区域。 */
internal fun cropForViewport(
    viewport: WeTypeCropViewport,
    imageWidth: Int,
    imageHeight: Int,
    viewportWidth: Int,
    viewportHeight: Int
): WeTypeCrop {
    if (imageWidth <= 0 || imageHeight <= 0 || viewportWidth <= 0 || viewportHeight <= 0) {
        return WeTypeCrop.FULL
    }
    val baseScale = max(
        viewportWidth.toFloat() / imageWidth,
        viewportHeight.toFloat() / imageHeight
    )
    val displayScale = baseScale * viewport.zoom.coerceAtLeast(1f)
    val imageWidthPx = imageWidth * displayScale
    val imageHeightPx = imageHeight * displayScale
    val imageLeft = (viewportWidth - imageWidthPx) / 2f + viewport.offsetX
    val imageTop = (viewportHeight - imageHeightPx) / 2f + viewport.offsetY
    val left = (-imageLeft / displayScale / imageWidth).coerceIn(0f, 1f)
    val top = (-imageTop / displayScale / imageHeight).coerceIn(0f, 1f)
    val right = ((viewportWidth - imageLeft) / displayScale / imageWidth).coerceIn(0f, 1f)
    val bottom = ((viewportHeight - imageTop) / displayScale / imageHeight).coerceIn(0f, 1f)
    val crop = WeTypeCrop(
        left = min(left, right),
        top = min(top, bottom),
        right = max(left, right),
        bottom = max(top, bottom)
    )
    return if (crop.width < 0.005f || crop.height < 0.005f) WeTypeCrop.FULL else crop
}

/** 夹紧缩放和位移，保证取景框始终被图片完全覆盖。 */
internal fun clampViewport(
    viewport: WeTypeCropViewport,
    imageWidth: Int,
    imageHeight: Int,
    viewportWidth: Int,
    viewportHeight: Int
): WeTypeCropViewport {
    if (imageWidth <= 0 || imageHeight <= 0 || viewportWidth <= 0 || viewportHeight <= 0) {
        return WeTypeCropViewport(1f, 0f, 0f)
    }
    val baseScale = max(
        viewportWidth.toFloat() / imageWidth,
        viewportHeight.toFloat() / imageHeight
    )
    val zoom = viewport.zoom.coerceIn(1f, MAX_ZOOM)
    val displayScale = baseScale * zoom
    val overflowX = max(0f, (imageWidth * displayScale - viewportWidth) / 2f)
    val overflowY = max(0f, (imageHeight * displayScale - viewportHeight) / 2f)
    return WeTypeCropViewport(
        zoom = zoom,
        offsetX = viewport.offsetX.coerceIn(-overflowX, overflowX),
        offsetY = viewport.offsetY.coerceIn(-overflowY, overflowY)
    )
}

internal const val MAX_CROP_ZOOM = 5f
private const val MAX_ZOOM = MAX_CROP_ZOOM
