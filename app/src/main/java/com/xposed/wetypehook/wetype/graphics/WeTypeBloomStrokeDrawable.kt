package com.xposed.wetypehook.wetype.graphics

import android.content.Context
import android.content.res.Configuration
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderNode
import android.graphics.drawable.Drawable
import android.util.TypedValue
import com.xposed.wetypehook.wetype.settings.WeTypeSettings
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A single CSS-style box-shadow layer. All length values are expressed in CSS px and are mapped to
 * density-independent pixels at draw time, matching the rest of this drawable.
 */
private data class BoxShadow(
    val inset: Boolean,
    val offsetX: Float,
    val offsetY: Float,
    val blur: Float,
    val spread: Float,
    val color: Int
)

private class RenderedShadow(
    val inset: Boolean,
    val path: Path,
    val paint: Paint,
    val baseColor: Int
)

/**
 * Renders the keyboard edge highlight as a faithful reproduction of the following CSS box-shadow
 * stack (the first listed shadow paints on top, per the CSS spec):
 *
 * ```
 * box-shadow:
 *   inset 2px 2px 0.25px -1.5px rgba(255, 255, 255, 0.70),
 *   inset 1px 1px 2px 0 rgb(255 255 255 / 80%),
 *   inset -1px -1px 2px 0 rgb(255 255 255 / 60%),
 *   inset 0 0 8px 1px rgba(0, 0, 0, 0.20);
 * ```
 *
 * Outer shadows are clipped to the region outside the content shape so the overlay never darkens the
 * surface interior; inset shadows are clipped to the inside of the content shape. The public API is
 * unchanged so existing call sites keep working.
 */
internal class WeTypeBloomStrokeDrawable(
    private val context: Context,
    private val cornerRadii: WeTypeCornerRadii,
    private var surfaceColor: Int,
    private var intensityScale: Float = 1f,
    private val darkMode: Boolean = context.resources.configuration.uiMode and
        Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES,
    private var highlightStyle: Int = WeTypeSettings.DEFAULT_EDGE_HIGHLIGHT_STYLE,
    private var borderLevel: Int = WeTypeSettings.DEFAULT_EDGE_HIGHLIGHT_BORDER_LEVEL
) : Drawable() {
    private val contentPath = Path()
    private val renderedShadows = mutableListOf<RenderedShadow>()
    private val hairlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private var hardwareLayer: RenderNode? = null

    private var drawableAlpha = 255
    private var activeColorFilter: ColorFilter? = null

    override fun draw(canvas: Canvas) {
        val hasHairline = highlightStyle == WeTypeSettings.EDGE_HIGHLIGHT_STYLE_CLEAR_GLASS && hairlinePaint.alpha != 0
        if (contentPath.isEmpty || (renderedShadows.none { it.paint.alpha != 0 } && !hasHairline)) return
        if (!canvas.isHardwareAccelerated) {
            drawShadows(canvas)
            return
        }
        // Cache the complete four-shadow result at native resolution. A display list
        // alone still replays every blurred path/clip on each keyboard frame; an HWUI
        // layer reuses those pixels until bounds, shadow colors or the color filter changes.
        val layer = hardwareLayer ?: RenderNode("WeType edge highlight").apply {
            setUseCompositingLayer(true, null)
        }.also { hardwareLayer = it }
        if (!layer.hasDisplayList()) {
            layer.setPosition(bounds.left, bounds.top, bounds.right, bounds.bottom)
            val recording = layer.beginRecording(bounds.width(), bounds.height())
            try {
                recording.translate(-bounds.left.toFloat(), -bounds.top.toFloat())
                drawShadows(recording)
            } finally {
                layer.endRecording()
            }
        }
        canvas.drawRenderNode(layer)
    }

    private fun drawShadows(canvas: Canvas) {
        renderedShadows.forEach { shadow ->
            if (shadow.paint.alpha == 0) return@forEach
            val saveCount = canvas.save()
            if (shadow.inset) {
                canvas.clipPath(contentPath)
            } else {
                canvas.clipOutPath(contentPath)
            }
            canvas.drawPath(shadow.path, shadow.paint)
            canvas.restoreToCount(saveCount)
        }
        // 清透玻璃风格：在紧贴边缘处画一条极细发丝轮廓线，替代向内发脏的宽黑影。
        if (highlightStyle == WeTypeSettings.EDGE_HIGHLIGHT_STYLE_CLEAR_GLASS && hairlinePaint.alpha != 0) {
            val saveCount = canvas.save()
            canvas.clipPath(contentPath)
            canvas.drawPath(contentPath, hairlinePaint)
            canvas.restoreToCount(saveCount)
        }
    }

    override fun setAlpha(alpha: Int) {
        val clamped = alpha.coerceIn(0, 255)
        if (clamped == drawableAlpha) return
        drawableAlpha = clamped
        updateShadowColors()
    }

    fun updateStyle(
        surfaceColor: Int,
        intensityScale: Float,
        highlightStyle: Int = this.highlightStyle,
        borderLevel: Int = this.borderLevel
    ) {
        val styleChanged = this.highlightStyle != highlightStyle
        val borderChanged = this.borderLevel != borderLevel
        if (this.surfaceColor == surfaceColor && this.intensityScale == intensityScale && !styleChanged && !borderChanged) return
        this.surfaceColor = surfaceColor
        this.intensityScale = intensityScale
        this.highlightStyle = highlightStyle
        this.borderLevel = borderLevel
        if (styleChanged && !bounds.isEmpty) {
            rebuild(bounds)
            invalidateSelf()
        } else {
            updateShadowColors()
        }
    }

    private fun shadowAlphaScale(): Float = surfaceAlphaScale(surfaceColor) *
        (drawableAlpha / 255f) * intensityScale.coerceAtLeast(0f) *
        if (darkMode) DARK_MODE_ALPHA_SCALE else 1f

    private fun updateHairlinePaint(): Boolean {
        val (widthDp, lightColor, darkColor) = when (borderLevel) {
            WeTypeSettings.EDGE_BORDER_SUBTLE -> Triple(HAIRLINE_WIDTH_SUBTLE_DP, HAIRLINE_COLOR_LIGHT_SUBTLE, HAIRLINE_COLOR_DARK_SUBTLE)
            WeTypeSettings.EDGE_BORDER_CRISP -> Triple(HAIRLINE_WIDTH_CRISP_DP, HAIRLINE_COLOR_LIGHT_CRISP, HAIRLINE_COLOR_DARK_CRISP)
            else -> Triple(HAIRLINE_WIDTH_STANDARD_DP, HAIRLINE_COLOR_LIGHT_STANDARD, HAIRLINE_COLOR_DARK_STANDARD)
        }
        val targetWidth = dp(widthDp)
        val baseColor = if (darkMode) darkColor else lightColor
        val hairlineScale = (drawableAlpha / 255f) * intensityScale.coerceIn(0f, 1.4f)
        val targetColor = if (highlightStyle == WeTypeSettings.EDGE_HIGHLIGHT_STYLE_CLEAR_GLASS) {
            scaleColorAlpha(baseColor, hairlineScale)
        } else {
            0
        }
        val changed = hairlinePaint.color != targetColor || hairlinePaint.strokeWidth != targetWidth
        hairlinePaint.strokeWidth = targetWidth
        hairlinePaint.color = targetColor
        hairlinePaint.colorFilter = activeColorFilter
        return changed
    }

    private fun updateShadowColors() {
        val scale = shadowAlphaScale()
        var changed = updateHairlinePaint()
        renderedShadows.forEach { shadow ->
            val color = scaleColorAlpha(shadow.baseColor, scale)
            if (shadow.paint.color != color) {
                shadow.paint.color = color
                changed = true
            }
        }
        if (changed) {
            hardwareLayer?.discardDisplayList()
            invalidateSelf()
        }
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        activeColorFilter = colorFilter
        renderedShadows.forEach { it.paint.colorFilter = colorFilter }
        hardwareLayer?.discardDisplayList()
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        rebuild(bounds)
    }

    private fun rebuild(bounds: Rect) {
        hardwareLayer?.discardDisplayList()
        contentPath.reset()
        renderedShadows.clear()
        if (bounds.width() <= 0 || bounds.height() <= 0) return

        val alphaScale = shadowAlphaScale()

        val contentRect = RectF(bounds).apply { inset(0.5f, 0.5f) }
        if (contentRect.width() <= 0f || contentRect.height() <= 0f) return
        contentPath.set(createOffsetRoundedPath(contentRect, cornerRadii))

        // CSS paints the first listed shadow on top, so build the list reversed: earlier list
        // entries are appended last and therefore drawn last (on top).
        val activeShadows = when (highlightStyle) {
            WeTypeSettings.EDGE_HIGHLIGHT_STYLE_LEGACY_SHADOW -> BOX_SHADOWS_LEGACY
            else -> BOX_SHADOWS_HIGHLIGHT_ONLY
        }
        activeShadows.asReversed().forEach { shadow ->
            buildShadow(shadow, contentRect, alphaScale)?.let(renderedShadows::add)
        }
        updateHairlinePaint()
    }

    private fun buildShadow(
        shadow: BoxShadow,
        contentRect: RectF,
        alphaScale: Float
    ): RenderedShadow? {
        val color = scaleColorAlpha(shadow.color, alphaScale)

        val offsetX = dp(shadow.offsetX)
        val offsetY = dp(shadow.offsetY)
        val spread = dp(shadow.spread)
        val blur = dp(shadow.blur)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
            colorFilter = activeColorFilter
            val maskRadius = blur * CSS_BLUR_TO_MASK_RADIUS
            if (maskRadius > MIN_MASK_RADIUS_PX) {
                maskFilter = BlurMaskFilter(maskRadius, BlurMaskFilter.Blur.NORMAL)
            }
        }

        val path = if (shadow.inset) {
            buildInsetShadowPath(contentRect, offsetX, offsetY, spread)
        } else {
            buildOuterShadowPath(contentRect, offsetX, offsetY, spread)
        } ?: return null

        return RenderedShadow(shadow.inset, path, paint, shadow.color)
    }

    /**
     * Builds the fill region for an inset shadow: everything inside the content shape except the
     * "hole" (the content shape contracted by [spread] and translated by the offset). Drawing this
     * while clipped to the content shape produces a shadow that hugs the inner edges, exactly like a
     * CSS `inset` box-shadow. A negative spread expands the hole, leaving only a thin band on the
     * edge opposite the offset direction (e.g. the top white highlight).
     */
    private fun buildInsetShadowPath(
        contentRect: RectF,
        offsetX: Float,
        offsetY: Float,
        spread: Float
    ): Path? {
        val holeRect = RectF(contentRect).apply { inset(spread, spread) }
        if (holeRect.width() <= 0f || holeRect.height() <= 0f) {
            // Hole fully collapsed: the whole interior is in shadow.
            return Path(contentPath)
        }
        val holePath = createOffsetRoundedPath(holeRect, cornerRadii.inset(spread)).apply {
            offset(offsetX, offsetY)
        }
        val coverInset = -(abs(offsetX) + abs(offsetY) + dp(64f))
        val fill = Path().apply {
            addRect(RectF(contentRect).apply { inset(coverInset, coverInset) }, Path.Direction.CW)
        }
        fill.op(holePath, Path.Op.DIFFERENCE)
        return fill
    }

    /**
     * Builds the silhouette for an outer shadow: the content shape grown by [spread] and translated
     * by the offset. Drawing it while clipped to the area outside the content shape keeps the overlay
     * from tinting the surface interior.
     */
    private fun buildOuterShadowPath(
        contentRect: RectF,
        offsetX: Float,
        offsetY: Float,
        spread: Float
    ): Path? {
        val shapeRect = RectF(contentRect).apply { inset(-spread, -spread) }
        if (shapeRect.width() <= 0f || shapeRect.height() <= 0f) return null
        return createOffsetRoundedPath(shapeRect, cornerRadii.outset(spread)).apply {
            offset(offsetX, offsetY)
        }
    }

    private fun createOffsetRoundedPath(rect: RectF, cornerRadii: WeTypeCornerRadii): Path =
        createWeTypeContinuousRoundedPath(rect.width(), rect.height(), cornerRadii).apply {
            offset(rect.left, rect.top)
        }

    private fun dp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics)

    private fun surfaceAlphaScale(color: Int): Float {
        val alpha = Color.alpha(color) / 255f
        return (1.10f - alpha * 0.20f).coerceIn(0.88f, 1.08f)
    }

    private fun scaleColorAlpha(color: Int, scale: Float): Int {
        val scaledAlpha = (Color.alpha(color) * scale).roundToInt().coerceIn(0, 255)
        return Color.argb(scaledAlpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    private companion object {
        // Android BlurMaskFilter radius maps to a Gaussian sigma of ~0.5773*radius, while a CSS blur
        // radius maps to sigma = blur/2. Matching the two sigmas gives radius ≈ 0.866 * cssBlur.
        private const val CSS_BLUR_TO_MASK_RADIUS = 0.8660f
        private const val MIN_MASK_RADIUS_PX = 0.05f

        // The highlight reads much brighter on dark keyboards, so dim every shadow layer's opacity
        // in night mode (mirrors the previous bloom behaviour).
        private const val DARK_MODE_ALPHA_SCALE = 0.25f
        // 清透玻璃三档发丝轮廓线（clipped to contentPath，实际可见宽度约一半，干净利落不发灰）。
        private const val HAIRLINE_WIDTH_SUBTLE_DP = 0.7f
        private const val HAIRLINE_COLOR_LIGHT_SUBTLE = 0x10000000
        private const val HAIRLINE_COLOR_DARK_SUBTLE = 0x1AFFFFFF
        private const val HAIRLINE_WIDTH_STANDARD_DP = 1.0f
        private const val HAIRLINE_COLOR_LIGHT_STANDARD = 0x18000000
        private const val HAIRLINE_COLOR_DARK_STANDARD = 0x26FFFFFF
        private const val HAIRLINE_WIDTH_CRISP_DP = 1.4f
        private const val HAIRLINE_COLOR_LIGHT_CRISP = 0x28000000
        private const val HAIRLINE_COLOR_DARK_CRISP = 0x3AFFFFFF

        private val BOX_SHADOWS_HIGHLIGHT_ONLY = listOf(
            BoxShadow(inset = true, offsetX = 2f, offsetY = 2f, blur = 0.25f, spread = -1.5f, color = 0xB3FFFFFF.toInt()),
            BoxShadow(inset = true, offsetX = 1f, offsetY = 1f, blur = 2f, spread = 0f, color = 0xCCFFFFFF.toInt()),
            BoxShadow(inset = true, offsetX = -1f, offsetY = -1f, blur = 2f, spread = 0f, color = 0x99FFFFFF.toInt())
        )

        private val BOX_SHADOWS_LEGACY = BOX_SHADOWS_HIGHLIGHT_ONLY + listOf(
            BoxShadow(inset = true, offsetX = 0f, offsetY = 0f, blur = 10f, spread = 0.5f, color = 0x18000000)
        )
    }
}
