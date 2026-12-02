package com.xposed.wetypehook.wetype.hook

import android.graphics.Canvas
import android.graphics.Paint
import com.xposed.wetypehook.wetype.settings.WeTypeSettings
import com.xposed.wetypehook.xposed.Log
import com.xposed.wetypehook.xposed.hookBefore
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 标点偏移：按符号微调键盘标点的绘制位置（左右 / 上下，单位 dp）。
 *
 * 微信输入法的按键标点（字母键上方的小提示、逗号/句号键等）通过 Canvas.drawText 绘制，
 * 坐标为键盘视图坐标。hook 到绘制调用后，若该文本在用户配置的偏移表中，直接改写 x/y 参数，
 * 不改变 canvas 状态（BaseRecordingCanvas.drawText 是 native 方法，after-hook 不可靠，
 * canvas.save/restore 会泄漏平移）。
 */
internal object WeTypePunctOffsetHooks {
    private val installed = AtomicBoolean(false)

    fun install(density: Float) {
        if (!installed.compareAndSet(false, true)) return

        fun installOn(clazz: Class<*>, label: String) {
            runCatching {
                // drawText(String text, float x, float y, Paint paint)
                clazz.getDeclaredMethod(
                    "drawText",
                    String::class.java,
                    Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType,
                    Paint::class.java
                ).hookBefore { param ->
                    val text = param.args.getOrNull(0) as? String ?: return@hookBefore
                    if (text.length != 1) return@hookBefore
                    val offset = resolveOffset(text) ?: return@hookBefore
                    val x = param.args.getOrNull(1) as? Float ?: return@hookBefore
                    val y = param.args.getOrNull(2) as? Float ?: return@hookBefore
                    param.args[1] = x + offset.first * density
                    param.args[2] = y + offset.second * density
                }
                Log.i("Success: Hook punctuation drawing on $label")
            }.onFailure {
                Log.i("Failed: Hook punctuation drawing(4) on $label")
                Log.i(it)
            }
            runCatching {
                // drawText(CharSequence text, int start, int end, float x, float y, Paint paint)
                clazz.getDeclaredMethod(
                    "drawText",
                    CharSequence::class.java,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType,
                    Paint::class.java
                ).hookBefore { param ->
                    val text = param.args.getOrNull(0)?.toString() ?: return@hookBefore
                    if (text.length != 1) return@hookBefore
                    val offset = resolveOffset(text) ?: return@hookBefore
                    val x = param.args.getOrNull(3) as? Float ?: return@hookBefore
                    val y = param.args.getOrNull(4) as? Float ?: return@hookBefore
                    param.args[3] = x + offset.first * density
                    param.args[4] = y + offset.second * density
                }
                Log.i("Success: Hook punctuation drawing(6) on $label")
            }.onFailure {
                Log.i("Failed: Hook punctuation drawing(6) on $label")
                Log.i(it)
            }
        }

        // BaseRecordingCanvas 是 @hide 类，硬件加速下 drawText 的实际落点，需反射获取。
        runCatching { Class.forName("android.graphics.BaseRecordingCanvas") }
            .getOrNull()
            ?.let { installOn(it, "BaseRecordingCanvas") }
        installOn(Canvas::class.java, "Canvas")
    }

    /** 查询符号的偏移（dp）；未配置或为零返回 null。 */
    private fun resolveOffset(symbol: String): Pair<Float, Float>? {
        val raw = WeTypeSettings.getPunctOffsetsXposed()[symbol] ?: return null
        val parts = raw.split(',')
        val x = parts.getOrNull(0)?.toFloatOrNull() ?: return null
        val y = parts.getOrNull(1)?.toFloatOrNull() ?: 0f
        if (x == 0f && y == 0f) return null
        return x to y
    }
}
