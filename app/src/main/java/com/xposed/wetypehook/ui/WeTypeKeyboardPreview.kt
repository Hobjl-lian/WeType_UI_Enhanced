package com.xposed.wetypehook.ui

import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.xposed.wetypehook.R
import com.xposed.wetypehook.wetype.graphics.SfSymbols
import com.xposed.wetypehook.wetype.graphics.WeTypeColorOsMaterial
import com.xposed.wetypehook.wetype.graphics.WeTypeHyperMaterial
import com.xposed.wetypehook.wetype.graphics.createWeTypeContinuousRoundedPath
import com.xposed.wetypehook.wetype.settings.GlassMaterialOverrides
import com.xposed.wetypehook.wetype.settings.WeTypeSettings
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/**
 * 顶部完整迷你键盘实时预览所需的全部可视化状态。
 */
internal data class WeTypeKeyboardPreviewState(
    val glassOverrides: GlassMaterialOverrides,
    val hyperMaterialEnabled: Boolean,
    val colorOsEffects: WeTypeColorOsMaterial.Effects?,
    val backgroundColor: Int,
    val blurRadius: Int,
    val cornerRadius: Int,
    val keyCornerRadius: Int,
    val edgeHighlightEnabled: Boolean,
    val edgeHighlightIntensity: Int,
    val edgeHighlightStyle: Int,
    val edgeHighlightBorderLevel: Int,
    val iosKeyShadowEnabled: Boolean,
    val iosKeyShadowIntensity: Int,
    val functionKeyTintEnabled: Boolean,
    val functionKeyTintIntensity: Int,
    val lightKeyColor: Int,
    val darkKeyColor: Int,
    val themeColor: Int,
    val candidateColor: Int,
    val iconColor: Int,
    val toolbarIconBgOpacity: Int,
    val candidateBackgroundAlpha: Int,
    val candidateBackgroundCorner: Int,
    val candidateLeftMarginDp: Int,
    val pinyinLeftMarginDp: Int,
    val followSystemFont: Boolean,
    val fontWeight: Int,
    val isDark: Boolean,
    val backgroundImage: ImageBitmap?,
    val backgroundImageOpacity: Int,
    val backgroundImageDim: Int,
    val backgroundImageDarkDim: Int,
    val backgroundImageScaleMode: Int
)

private val ROW_TOP_KEYS = listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P")
private val ROW_MID_KEYS = listOf("A", "S", "D", "F", "G", "H", "J", "K", "L")
private val ROW_BOT_KEYS = listOf("Z", "X", "C", "V", "B", "N", "M")

@Composable
internal fun WeTypeKeyboardPreviewSection(
    state: WeTypeKeyboardPreviewState,
    hyperMaterialOverlay: @Composable (Modifier) -> Unit,
    bloomModifier: @Composable (cornerRadius: Dp, enabled: Boolean) -> Modifier
) {
    var backdropMode by rememberSaveable { mutableIntStateOf(0) }
    Column(
        modifier = Modifier.padding(bottom = 12.dp)
    ) {
        Card(
            modifier = Modifier.padding(horizontal = 16.dp),
            insideMargin = PaddingValues(0.dp),
            colors = CardDefaults.defaultColors(
                color = ComposeColor.Transparent
            )
        ) {
            Box(
                modifier = Modifier.fillMaxWidth()
            ) {
                PreviewBackdropLayer(backdropMode = backdropMode, blur = 0.dp, modifier = Modifier.matchParentSize())
                Column(modifier = Modifier.fillMaxWidth()) {
                    // 顶部模拟 App 区域：右侧提供「壁纸 / 纯白 / 纯黑」底图切换。
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, top = 8.dp, end = 14.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val modeLabel = if (state.isDark) {
                            stringResource(R.string.settings_preview_mode_dark)
                        } else {
                            stringResource(R.string.settings_preview_mode_light)
                        }
                        val fontLabel = if (state.followSystemFont) {
                            stringResource(R.string.settings_preview_system_font)
                        } else {
                            "SF Pro ${state.fontWeight}"
                        }
                        Text(
                            text = "$modeLabel · $fontLabel",
                            color = if (backdropMode == 1) {
                                ComposeColor.Black.copy(alpha = 0.55f)
                            } else {
                                ComposeColor.White.copy(alpha = 0.78f)
                            },
                            style = MiuixTheme.textStyles.footnote1,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        PreviewBackdropToggle(
                            backdropMode = backdropMode,
                            onSelect = { backdropMode = it }
                        )
                    }
                    MiniKeyboardBody(
                        state = state,
                        backdropMode = backdropMode,
                        hyperMaterialOverlay = hyperMaterialOverlay,
                        bloomModifier = bloomModifier
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewBackdropLayer(
    backdropMode: Int,
    blur: Dp,
    modifier: Modifier
) {
    when (backdropMode) {
        1 -> Box(modifier = modifier.background(ComposeColor.White))
        2 -> Box(modifier = modifier.background(ComposeColor(0xFF0E0E10)))
        else -> Image(
            painter = painterResource(R.drawable.natural_texture_004),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = if (blur > 0.dp) modifier.blur(blur) else modifier
        )
    }
}

@Composable
private fun PreviewBackdropToggle(
    backdropMode: Int,
    onSelect: (Int) -> Unit
) {
    val labels = listOf(
        stringResource(R.string.settings_preview_backdrop_wallpaper),
        stringResource(R.string.settings_preview_backdrop_white),
        stringResource(R.string.settings_preview_backdrop_black)
    )
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(
                if (backdropMode == 1) {
                    ComposeColor.Black.copy(alpha = 0.08f)
                } else {
                    ComposeColor.Black.copy(alpha = 0.34f)
                }
            )
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        labels.forEachIndexed { index, label ->
            val selected = backdropMode == index
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(
                        when {
                            selected && backdropMode == 1 -> ComposeColor.White
                            selected -> ComposeColor.White.copy(alpha = 0.28f)
                            else -> ComposeColor.Transparent
                        }
                    )
                    .clickable { onSelect(index) }
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = label,
                    color = if (backdropMode == 1) {
                        ComposeColor.Black.copy(alpha = if (selected) 0.9f else 0.55f)
                    } else {
                        ComposeColor.White.copy(alpha = if (selected) 0.96f else 0.72f)
                    },
                    style = MiuixTheme.textStyles.footnote1
                )
            }
        }
    }
}

@Composable
private fun MiniKeyboardBody(
    state: WeTypeKeyboardPreviewState,
    backdropMode: Int,
    hyperMaterialOverlay: @Composable (Modifier) -> Unit,
    bloomModifier: @Composable (cornerRadius: Dp, enabled: Boolean) -> Modifier
) {
    val context = LocalContext.current
    val colorOsBlurActive = state.colorOsEffects?.blur == true
    val colorOsStrokeActive = state.colorOsEffects?.stroke == true
    val displayColor = when {
        colorOsBlurActive -> WeTypeColorOsMaterial.backgroundTint(state.isDark)
        state.hyperMaterialEnabled && state.glassOverrides.glass == null -> WeTypeHyperMaterial.fallbackColor(state.isDark)
        else -> state.backgroundColor
    }
    val systemBackgroundActive = state.hyperMaterialEnabled || colorOsBlurActive
    val previewBlur = if (colorOsBlurActive) {
        with(LocalDensity.current) { WeTypeColorOsMaterial.BACKGROUND_BLUR_RADIUS.toDp() }
    } else {
        (state.blurRadius / 3f).coerceAtLeast(0f).dp
    }
    val hostAssets = remember(context) {
        runCatching {
            val application = context.applicationContext
            if (application.packageName == "com.tencent.wetype") application.assets
            else context.createPackageContext("com.tencent.wetype", 0).assets
        }.getOrNull()
    }
    val primaryFont = remember(context, hostAssets, state.followSystemFont, state.fontWeight) {
        if (state.followSystemFont) {
            FontFamily.Default
        } else {
            SfSymbols.getTypeface(context.assets, weight = state.fontWeight, hostAssets = hostAssets)
                ?.let { FontFamily(it) } ?: FontFamily.Default
        }
    }
    val secondaryFont = remember(context, hostAssets, state.followSystemFont, state.fontWeight) {
        if (state.followSystemFont) {
            FontFamily.Default
        } else {
            val lightWeight = (state.fontWeight - 50).coerceAtLeast(WeTypeSettings.MIN_FONT_WEIGHT)
            SfSymbols.getTypeface(context.assets, weight = lightWeight, hostAssets = hostAssets)
                ?.let { FontFamily(it) } ?: primaryFont
        }
    }

    val cornerValue = state.cornerRadius.coerceIn(0, WeTypeSettings.MAX_CORNER_RADIUS)
    val previewCorner = cornerValue.dp
    val previewShape = ContinuousRoundedRectangle(
        topStart = CornerSize(previewCorner),
        topEnd = CornerSize(previewCorner),
        bottomEnd = CornerSize(0.dp),
        bottomStart = CornerSize(0.dp)
    )

    val rawKeyColor = if (state.isDark) state.darkKeyColor else state.lightKeyColor
    val keyColor = if (colorOsStrokeActive) WeTypeColorOsMaterial.keyFill(state.isDark, rawKeyColor) else rawKeyColor
    val funcKeyColor = if (state.functionKeyTintEnabled) {
        WeTypeSettings.deriveFunctionKeyColor(keyColor, state.isDark, state.functionKeyTintIntensity)
    } else {
        keyColor
    }
    val keyHeight = 25.dp
    val keyGap = 3.5.dp
    val keyRadius = 18.dp * (WeTypeSettings.keyCornerRadiusToHostUnits(state.keyCornerRadius) / 92f)
    val shadowScale = (state.iosKeyShadowIntensity.coerceIn(0, WeTypeSettings.MAX_IOS_KEY_SHADOW_INTENSITY) / 100f)

    val letterKeyMod = rememberKeySurfaceModifier(
        fillColor = keyColor,
        keyRadius = keyRadius,
        isDark = state.isDark,
        colorOsStrokeActive = colorOsStrokeActive,
        iosKeyShadowEnabled = state.iosKeyShadowEnabled,
        iosKeyShadowScale = shadowScale
    )
    val funcKeyMod = rememberKeySurfaceModifier(
        fillColor = funcKeyColor,
        keyRadius = keyRadius,
        isDark = state.isDark,
        colorOsStrokeActive = colorOsStrokeActive,
        iosKeyShadowEnabled = state.iosKeyShadowEnabled,
        iosKeyShadowScale = shadowScale
    )
    val enterKeyMod = rememberKeySurfaceModifier(
        fillColor = state.themeColor,
        keyRadius = keyRadius,
        isDark = state.isDark,
        colorOsStrokeActive = false,
        iosKeyShadowEnabled = state.iosKeyShadowEnabled,
        iosKeyShadowScale = shadowScale
    )

    val baseTextColor = if (state.backgroundImage != null && state.backgroundImageOpacity >= 128) {
        if (state.isDark || state.backgroundImageDim >= 35) ComposeColor.White else contrastTextColor(displayColor)
    } else {
        contrastTextColor(displayColor)
    }
    val keyTextColor = contrastTextColor(keyColor)
    val funcKeyTextColor = contrastTextColor(funcKeyColor)
    val enterTextColor = contrastTextColor(state.themeColor)

    val candCornerDp = (state.candidateBackgroundCorner.coerceIn(0, WeTypeSettings.MAX_CANDIDATE_BACKGROUND_CORNER) / 3.5f).dp
    val candBgColor = (if (state.isDark) ComposeColor.White else ComposeColor.Black).copy(
        alpha = (state.candidateBackgroundAlpha.coerceIn(0, 255) / 255f) * 0.22f
    )
    val toolbarSlotColor = (if (state.isDark) ComposeColor.White else ComposeColor.Black).copy(
        alpha = (state.toolbarIconBgOpacity.coerceIn(0, 255) / 255f) * 0.25f
    )
    val candMarginStart = (state.candidateLeftMarginDp.coerceIn(0, 64) * 0.35f).dp
    val pinyinMarginStart = (state.pinyinLeftMarginDp.coerceIn(0, 64) * 0.35f).dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .defaultMinSize(minHeight = maxOf(148.dp, (cornerValue * 2).dp))
            .then(bloomModifier(previewCorner, state.edgeHighlightEnabled && !systemBackgroundActive))
            .clip(previewShape)
    ) {
        if (state.hyperMaterialEnabled) {
            hyperMaterialOverlay(Modifier.matchParentSize())
        } else {
            PreviewBackdropLayer(backdropMode = backdropMode, blur = previewBlur, modifier = Modifier.matchParentSize())
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(ComposeColor(displayColor))
            )
        }

        if (state.backgroundImage != null) {
            Image(
                bitmap = state.backgroundImage,
                contentDescription = null,
                contentScale = if (state.backgroundImageScaleMode == 1) ContentScale.FillBounds else ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .alpha((state.backgroundImageOpacity / 255f).coerceIn(0f, 1f))
            )
            if (state.backgroundImageDim > 0) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(ComposeColor.Black.copy(alpha = state.backgroundImageDim / 100f))
                )
            }
            if (state.isDark && state.backgroundImageDarkDim > 0) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(ComposeColor.Black.copy(alpha = state.backgroundImageDarkDim / 100f))
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, top = 7.dp, end = 6.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // 拼音提示 + 工具栏图标 + 候选词条
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "ni hao",
                    color = baseTextColor.copy(alpha = 0.68f),
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    fontFamily = secondaryFont,
                    modifier = Modifier.padding(start = 2.dp + pinyinMarginStart)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(toolbarSlotColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(ComposeColor(state.iconColor))
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp + candMarginStart))
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(candCornerDp))
                            .background(candBgColor)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.settings_preview_cand_primary),
                            color = ComposeColor(state.candidateColor),
                            fontSize = 11.sp,
                            fontFamily = primaryFont,
                            maxLines = 1
                        )
                        Text(
                            text = stringResource(R.string.settings_preview_cand_secondary),
                            color = baseTextColor.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            fontFamily = secondaryFont,
                            maxLines = 1
                        )
                        Text(
                            text = stringResource(R.string.settings_preview_cand_tertiary),
                            color = baseTextColor.copy(alpha = 0.62f),
                            fontSize = 11.sp,
                            fontFamily = secondaryFont,
                            maxLines = 1
                        )
                    }
                }
            }

            // 第一排：Q ~ P
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(keyGap)
            ) {
                ROW_TOP_KEYS.forEach { label ->
                    MiniKeyCap(
                        label = label,
                        textColor = keyTextColor,
                        fontFamily = primaryFont,
                        fontSizeSp = 11f,
                        modifier = Modifier
                            .weight(1f)
                            .height(keyHeight)
                            .then(letterKeyMod)
                    )
                }
            }

            // 第二排：A ~ L（两侧自然缩进）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(keyGap)
            ) {
                ROW_MID_KEYS.forEach { label ->
                    MiniKeyCap(
                        label = label,
                        textColor = keyTextColor,
                        fontFamily = primaryFont,
                        fontSizeSp = 11f,
                        modifier = Modifier
                            .weight(1f)
                            .height(keyHeight)
                            .then(letterKeyMod)
                    )
                }
            }

            // 第三排：⇧ + Z ~ M + ⌫
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(keyGap)
            ) {
                MiniKeyCap(
                    label = "⇧",
                    textColor = funcKeyTextColor,
                    fontFamily = secondaryFont,
                    fontSizeSp = 11f,
                    modifier = Modifier
                        .weight(1.38f)
                        .height(keyHeight)
                        .then(funcKeyMod)
                )
                ROW_BOT_KEYS.forEach { label ->
                    MiniKeyCap(
                        label = label,
                        textColor = keyTextColor,
                        fontFamily = primaryFont,
                        fontSizeSp = 11f,
                        modifier = Modifier
                            .weight(1f)
                            .height(keyHeight)
                            .then(letterKeyMod)
                    )
                }
                MiniKeyCap(
                    label = "⌫",
                    textColor = funcKeyTextColor,
                    fontFamily = secondaryFont,
                    fontSizeSp = 10.5f,
                    modifier = Modifier
                        .weight(1.38f)
                        .height(keyHeight)
                        .then(funcKeyMod)
                )
            }

            // 第四排：123 + 中/英 + 空格 + 发送
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(keyGap)
            ) {
                MiniKeyCap(
                    label = "123",
                    textColor = funcKeyTextColor,
                    fontFamily = secondaryFont,
                    fontSizeSp = 9.5f,
                    modifier = Modifier
                        .weight(1.45f)
                        .height(keyHeight)
                        .then(funcKeyMod)
                )
                MiniKeyCap(
                    label = "中",
                    textColor = funcKeyTextColor,
                    fontFamily = secondaryFont,
                    fontSizeSp = 9.5f,
                    modifier = Modifier
                        .weight(1.1f)
                        .height(keyHeight)
                        .then(funcKeyMod)
                )
                MiniKeyCap(
                    label = stringResource(R.string.settings_preview_space),
                    textColor = keyTextColor.copy(alpha = 0.72f),
                    fontFamily = secondaryFont,
                    fontSizeSp = 9.5f,
                    modifier = Modifier
                        .weight(4.3f)
                        .height(keyHeight)
                        .then(letterKeyMod)
                )
                MiniKeyCap(
                    label = stringResource(R.string.settings_preview_enter),
                    textColor = enterTextColor,
                    fontFamily = secondaryFont,
                    fontSizeSp = 9.5f,
                    modifier = Modifier
                        .weight(1.85f)
                        .height(keyHeight)
                        .then(enterKeyMod)
                )
            }
        }
    }
}

@Composable
private fun MiniKeyCap(
    label: String,
    textColor: ComposeColor,
    fontFamily: FontFamily,
    fontSizeSp: Float,
    modifier: Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp + 2f).sp,
            fontFamily = fontFamily,
            maxLines = 1
        )
    }
}

@Composable
private fun rememberKeySurfaceModifier(
    fillColor: Int,
    keyRadius: Dp,
    isDark: Boolean,
    colorOsStrokeActive: Boolean,
    iosKeyShadowEnabled: Boolean,
    iosKeyShadowScale: Float
): Modifier = if (colorOsStrokeActive) {
    Modifier.drawWithCache {
        val contour = WeTypeColorOsMaterial.KeyContour()
        val radius = keyRadius.toPx()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = fillColor }
        val path = createWeTypeContinuousRoundedPath(size.width, size.height, radius)
        onDrawBehind {
            drawIntoCanvas { canvas ->
                val target = canvas.nativeCanvas
                target.drawPath(path, paint)
                if (paint.alpha != 0) {
                    contour.draw(target, path, 0f, 0f, size.width, size.height, isDark)
                }
            }
        }
    }
} else {
    Modifier.drawWithCache {
        val radius = keyRadius.toPx()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = fillColor }
        val path = createWeTypeContinuousRoundedPath(size.width, size.height, radius)
        val keyAlpha = Color.alpha(fillColor) / 255f
        val lum = (0.299f * Color.red(fillColor) + 0.587f * Color.green(fillColor) + 0.114f * Color.blue(fillColor)) / 255f
        val shadowAlpha = ((if (lum < 0.5f) 0.44f else 0.22f) * iosKeyShadowScale * keyAlpha * 255f).roundToInt().coerceIn(0, 255)
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.argb(shadowAlpha, 0, 0, 0)
        }
        val offsetY = (size.height * 0.045f).coerceIn(1.2f, 2.6f)
        onDrawBehind {
            drawIntoCanvas { canvas ->
                val target = canvas.nativeCanvas
                if (iosKeyShadowEnabled && shadowAlpha > 0) {
                    val saveCount = target.save()
                    target.clipOutPath(path)
                    target.translate(0f, offsetY)
                    target.drawPath(path, shadowPaint)
                    target.restoreToCount(saveCount)
                }
                target.drawPath(path, paint)
            }
        }
    }
}

private fun contrastTextColor(color: Int): ComposeColor {
    val luminance = (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f
    return if (luminance > 0.55f) ComposeColor.Black else ComposeColor.White
}
