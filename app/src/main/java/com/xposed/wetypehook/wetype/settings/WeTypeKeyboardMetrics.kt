package com.xposed.wetypehook.wetype.settings

import android.content.Context
import android.util.Log
import com.xposed.wetypehook.wetype.graphics.BACKGROUND_IMAGE_DIRECTORY
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * 记录最近一次正常键盘面板的宽高，供设置页裁剪框默认比例使用。
 *
 * 键盘服务运行在 :hld 进程，设置页运行在主进程；两边共享宿主 filesDir，所以用一个小文件传递，
 * 不走 SharedPreferences，避免每次键盘尺寸变化都触发设置快照失效。
 */
internal object WeTypeKeyboardMetrics {
    private const val TAG = "MIUIIME.KeyboardMetrics"
    private const val FILE_NAME = "keyboard_metrics"
    private const val MIN_WRITE_INTERVAL_MS = 800L

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "WeTypeKeyboardMetrics").apply { isDaemon = true }
    }
    @Volatile private var lastWidth = 0
    @Volatile private var lastHeight = 0
    @Volatile private var lastWriteAt = 0L

    fun record(context: Context, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        val now = System.currentTimeMillis()
        val sameShape = lastWidth > 0 && lastHeight > 0 &&
            abs(width - lastWidth) * 100 / lastWidth < 2 &&
            abs(height - lastHeight) * 100 / lastHeight < 2
        if (sameShape && now - lastWriteAt < MIN_WRITE_INTERVAL_MS) return
        lastWidth = width
        lastHeight = height
        lastWriteAt = now
        executor.execute {
            runCatching {
                val directory = File(context.filesDir, BACKGROUND_IMAGE_DIRECTORY).apply { mkdirs() }
                val target = File(directory, FILE_NAME)
                val temporary = File(directory, "$FILE_NAME.tmp")
                temporary.writeText("$width,$height")
                if (!temporary.renameTo(target)) {
                    target.delete()
                    check(temporary.renameTo(target)) { "Failed to replace keyboard metrics" }
                }
            }.onFailure {
                Log.e(TAG, "Failed to record keyboard size", it)
            }
        }
    }

    /** 最近一次键盘面板的宽高比；没有记录时返回 1。 */
    fun readAspect(context: Context): Float {
        return runCatching {
            val file = File(File(context.filesDir, BACKGROUND_IMAGE_DIRECTORY), FILE_NAME)
            if (!file.isFile) return@runCatching 1f
            val parts = file.readText().trim().split(',')
            if (parts.size != 2) return@runCatching 1f
            val width = parts[0].toFloatOrNull() ?: return@runCatching 1f
            val height = parts[1].toFloatOrNull() ?: return@runCatching 1f
            if (width <= 0f || height <= 0f) 1f else (width / height).coerceIn(0.4f, 3f)
        }.getOrDefault(1f)
    }
}
