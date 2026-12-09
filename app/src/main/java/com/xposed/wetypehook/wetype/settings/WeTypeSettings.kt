package com.xposed.wetypehook.wetype.settings

import android.content.Context
import android.graphics.Color
import android.content.SharedPreferences
import android.content.res.Configuration
import android.content.res.Resources
import android.os.FileObserver
import android.util.Log
import com.xposed.wetypehook.wetype.graphics.WeTypeCrop
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt
import java.util.concurrent.atomic.AtomicBoolean

object WeTypeSettings {
    const val PREF_GROUP = "wetype_settings"
    private const val TAG = "MIUIIME.Settings"
    private const val WETYPE_PACKAGE_NAME = "com.tencent.wetype"
    private const val KEY_WRITE_TOKEN = "settings_write_token"
    private const val KEY_PROFILES_VERSION = "appearance_profiles_version"
    private const val LIGHT_PROFILE_PREFIX = "appearance_light_"
    private const val DARK_PROFILE_PREFIX = "appearance_dark_"
    const val BACKGROUND_COLOR_ID = "background_color"
    private const val KEY_FOLLOWING_COLORS = "following_colors"
    private const val KEY_LIGHT_COLOR = "light_color"
    private const val KEY_DARK_COLOR = "dark_color"
    private const val KEY_HYPER_MATERIAL_ENABLED = "hyper_material_enabled"
    private const val KEY_BLUR_RADIUS = "blur_radius"
    private const val KEY_CORNER_RADIUS = "corner_radius"
    private const val KEY_KEY_CORNER_RADIUS = "key_corner_radius"
    private const val KEY_EDGE_HIGHLIGHT_ENABLED = "edge_highlight_enabled"
    private const val KEY_EDGE_HIGHLIGHT_INTENSITY = "edge_highlight_intensity"
    private const val KEY_EDGE_HIGHLIGHT_STYLE = "edge_highlight_style"
    private const val KEY_EDGE_HIGHLIGHT_BORDER_LEVEL = "edge_highlight_border_level"
    private const val KEY_IOS_KEY_SHADOW = "ios_key_shadow"
    private const val KEY_IOS_KEY_SHADOW_INTENSITY = "ios_key_shadow_intensity"
    private const val KEY_FUNCTION_KEY_TINT = "function_key_tint"
    private const val KEY_FUNCTION_KEY_TINT_INTENSITY = "function_key_tint_intensity"
    private const val KEY_KEY_OPACITY = "key_opacity"
    private const val KEY_KEY_OPACITY_MIGRATED = "key_opacity_migrated"
    // Keep the original suffix so legacy appearance values migrate without translation.
    private const val KEY_CANDIDATE_BACKGROUND_ALPHA = "key_color_hook_alpha"
    private const val KEY_CANDIDATE_BACKGROUND_CORNER = "candidate_background_corner"
    private const val KEY_CANDIDATE_BACKGROUND_LEFT_MARGIN_DP =
        "candidate_background_left_margin_dp"
    private const val KEY_CANDIDATE_PINYIN_LEFT_MARGIN_DP = "candidate_pinyin_left_margin_dp"
    private const val KEY_APPEARANCE_COLOR_PREFIX = "appearance_color_"
    private const val KEY_DISABLE_HOT_UPDATE = "disable_hot_update"
    private const val KEY_TOOLBAR_ICON_BG_OPACITY = "toolbar_icon_bg_opacity"
    private const val KEY_CUSTOM_ICON_PATH = "custom_icon_path"
    private const val KEY_ICON_SCALE = "icon_scale"
    private const val KEY_CLIPBOARD_CROSS_DEVICE = "clipboard_cross_device"
    private const val KEY_CLIPBOARD_UNLIMITED_RETENTION = "clipboard_unlimited_retention"
    private const val KEY_CLIPBOARD_UNLIMITED_TEXT_LENGTH = "clipboard_unlimited_text_length"
    private const val KEY_BACKGROUND_IMAGE_ENABLED = "background_image_enabled"
    private const val KEY_BACKGROUND_IMAGE_PATH = "background_image_path"
    private const val KEY_BACKGROUND_IMAGE_VERSION = "background_image_version"
    private const val KEY_BACKGROUND_IMAGE_CROP = "background_image_crop"
    private const val KEY_BACKGROUND_IMAGE_OPACITY = "background_image_opacity"
    private const val KEY_BACKGROUND_IMAGE_BLUR = "background_image_blur"
    private const val KEY_BACKGROUND_IMAGE_DIM = "background_image_dim"
    private const val KEY_BACKGROUND_IMAGE_DARK_DIM = "background_image_dark_dim"
    private const val KEY_BACKGROUND_IMAGE_SCALE_MODE = "background_image_scale_mode"
    /** 字体跟随系统：关闭时键盘文字用内置 SF Pro（iOS 原生字形），开启时沿用宿主/系统字体。 */
    private const val KEY_FOLLOW_SYSTEM_FONT = "follow_system_font"
    /** 内置 SF Pro 字体粗细（字重 wght 轴，300~700，默认 400 标准）。 */
    private const val KEY_FONT_WEIGHT = "font_weight"
    const val DEFAULT_LIGHT_COLOR = 0xBDD4D4D4.toInt()
    const val DEFAULT_DARK_COLOR = 0x40000000
    const val DEFAULT_HYPER_MATERIAL_ENABLED = false
    const val DEFAULT_BLUR_RADIUS = 60
    const val DEFAULT_CORNER_RADIUS = 28
    const val MAX_CORNER_RADIUS = DEFAULT_CORNER_RADIUS * 2
    const val DEFAULT_KEY_CORNER_RADIUS = 10
    const val MAX_KEY_CORNER_RADIUS = 40
    private const val HOST_KEY_CORNER_OFFSET = 10
    const val DEFAULT_EDGE_HIGHLIGHT_ENABLED = true
    const val DEFAULT_EDGE_HIGHLIGHT_INTENSITY = 80
    /** 边缘高光风格：0=清透玻璃（极细轮廓线+纯净白高光），1=纯高光（无阴影无描边），2=原版阴影（含内阴影）。 */
    const val EDGE_HIGHLIGHT_STYLE_CLEAR_GLASS = 0
    const val EDGE_HIGHLIGHT_STYLE_PURE_HIGHLIGHT = 1
    const val EDGE_HIGHLIGHT_STYLE_LEGACY_SHADOW = 2
    const val DEFAULT_EDGE_HIGHLIGHT_STYLE = EDGE_HIGHLIGHT_STYLE_CLEAR_GLASS
    /** 清透玻璃描边分档：0=极淡，1=标准，2=清晰。 */
    const val EDGE_BORDER_SUBTLE = 0
    const val EDGE_BORDER_STANDARD = 1
    const val EDGE_BORDER_CRISP = 2
    const val DEFAULT_EDGE_HIGHLIGHT_BORDER_LEVEL = EDGE_BORDER_STANDARD
    const val DEFAULT_IOS_KEY_SHADOW = true
    const val DEFAULT_IOS_KEY_SHADOW_INTENSITY = 100
    const val MAX_IOS_KEY_SHADOW_INTENSITY = 200
    const val DEFAULT_FUNCTION_KEY_TINT = true
    const val DEFAULT_FUNCTION_KEY_TINT_INTENSITY = 100
    const val MAX_FUNCTION_KEY_TINT_INTENSITY = 200
    const val DEFAULT_CANDIDATE_BACKGROUND_ALPHA = 150
    const val DEFAULT_CANDIDATE_BACKGROUND_CORNER = 60f
    const val MAX_CANDIDATE_BACKGROUND_CORNER = 60
    const val DEFAULT_CANDIDATE_BACKGROUND_LEFT_MARGIN_DP = 6
    const val DEFAULT_CANDIDATE_PINYIN_LEFT_MARGIN_DP = 16
    const val DEFAULT_TOOLBAR_ICON_BG_OPACITY = 150
    const val DEFAULT_DISABLE_HOT_UPDATE = true
    const val DEFAULT_CUSTOM_ICON_PATH = ""
    const val DEFAULT_ICON_SCALE = 1.0f
    const val MIN_ICON_SCALE = 0.6f
    const val MAX_ICON_SCALE = 1.4f
    const val DEFAULT_CLIPBOARD_CROSS_DEVICE = true
    const val DEFAULT_CLIPBOARD_UNLIMITED_RETENTION = true
    const val DEFAULT_CLIPBOARD_UNLIMITED_TEXT_LENGTH = true
    const val DEFAULT_BACKGROUND_IMAGE_ENABLED = false
    const val DEFAULT_BACKGROUND_IMAGE_PATH = ""
    const val DEFAULT_BACKGROUND_IMAGE_CROP = "0.0000,0.0000,1.0000,1.0000"
    const val DEFAULT_BACKGROUND_IMAGE_OPACITY = 255
    const val DEFAULT_BACKGROUND_IMAGE_BLUR = 50
    const val DEFAULT_BACKGROUND_IMAGE_DIM = 0
    const val DEFAULT_BACKGROUND_IMAGE_DARK_DIM = 25
    const val DEFAULT_BACKGROUND_IMAGE_SCALE_MODE = 0
    const val DEFAULT_FOLLOW_SYSTEM_FONT = false
    const val MIN_FONT_WEIGHT = 300
    const val MAX_FONT_WEIGHT = 700
    const val DEFAULT_FONT_WEIGHT = 400

    private val legacyKeyColorDefaults = mapOf(
        LIGHT_KEY_COLOR_GROUP_ID to 0xFFfcfcfe.toInt(),
        DARK_KEY_COLOR_GROUP_ID to 0xFF707070.toInt()
    )
    private val colorIds = setOf(BACKGROUND_COLOR_ID) + WeTypeAppearanceColorGroups.groups.map { it.id }

    private val settingsLock = Any()
    private val snapshotDirty = AtomicBoolean(true)

    @Volatile
    private var cachedXposedProfiles: Profiles? = null
    @Volatile
    private var hostContext: Context? = null
    @Volatile
    private var hostDarkModeProvider: (() -> Boolean?)? = null
    private var hostFile: HostPreferencesFile? = null
    private var hostFileObserver: FileObserver? = null

    data class Snapshot(
        val backgroundColor: Int,
        val blurRadius: Int,
        val cornerRadius: Int,
        val keyCornerRadius: Int,
        val edgeHighlightEnabled: Boolean,
        val edgeHighlightIntensity: Int,
        val edgeHighlightStyle: Int = DEFAULT_EDGE_HIGHLIGHT_STYLE,
        val edgeHighlightBorderLevel: Int = DEFAULT_EDGE_HIGHLIGHT_BORDER_LEVEL,
        val iosKeyShadowEnabled: Boolean = DEFAULT_IOS_KEY_SHADOW,
        val iosKeyShadowIntensity: Int = DEFAULT_IOS_KEY_SHADOW_INTENSITY,
        val functionKeyTintEnabled: Boolean = DEFAULT_FUNCTION_KEY_TINT,
        val functionKeyTintIntensity: Int = DEFAULT_FUNCTION_KEY_TINT_INTENSITY,
        val candidateBackgroundAlpha: Int,
        val candidateBackgroundCorner: Float,
        val candidateBackgroundLeftMarginDp: Int,
        val candidatePinyinLeftMarginDp: Int,
        val appearanceColors: Map<String, Int>,
        val toolbarIconBgOpacity: Int,
        val customIconPath: String,
        val iconScale: Float,
        val hyperMaterialEnabled: Boolean,
        val clipboardCrossDevice: Boolean,
        val clipboardUnlimitedRetention: Boolean,
        val clipboardUnlimitedTextLength: Boolean,
        val backgroundImageEnabled: Boolean,
        val backgroundImagePath: String,
        val backgroundImageVersion: Long,
        val backgroundImageCrop: String,
        val backgroundImageOpacity: Int,
        val backgroundImageBlur: Int,
        val backgroundImageDim: Int,
        val backgroundImageDarkDim: Int,
        val backgroundImageScaleMode: Int,
        val glassOverrides: GlassMaterialOverrides = GlassMaterialOverrides(),
        val followingColors: Set<String> = emptySet(),
        val followSystemFont: Boolean = DEFAULT_FOLLOW_SYSTEM_FONT,
        val fontWeight: Int = DEFAULT_FONT_WEIGHT
    )

    data class Profiles(
        val light: Snapshot,
        val dark: Snapshot,
        val disableHotUpdate: Boolean = DEFAULT_DISABLE_HOT_UPDATE
    ) {
        // Stable map identities keep the resource-color cache valid across draw calls.
        private val resolvedLight by lazy { resolveProfile(light, dark, isDark = false) }
        private val resolvedDark by lazy { resolveProfile(dark, light, isDark = true) }

        fun profile(isDark: Boolean): Snapshot = if (isDark) resolvedDark else resolvedLight
    }

    fun oppositeColorId(colorId: String): String = when (colorId) {
        LIGHT_KEY_COLOR_GROUP_ID -> DARK_KEY_COLOR_GROUP_ID
        DARK_KEY_COLOR_GROUP_ID -> LIGHT_KEY_COLOR_GROUP_ID
        else -> colorId
    }

    private fun resolveProfile(own: Snapshot, opposite: Snapshot, isDark: Boolean): Snapshot {
        val following = own.followingColors.filterTo(mutableSetOf()) { id ->
            id in colorIds && (isDark || oppositeColorId(id) !in opposite.followingColors)
        }
        if (following.isEmpty()) {
            return if (own.followingColors.isEmpty()) own else own.copy(followingColors = emptySet())
        }
        val colors = if (following.any { it != BACKGROUND_COLOR_ID }) {
            WeTypeAppearanceColorGroups.groups.associate { group ->
                val color = if (group.id in following) {
                    val sourceId = oppositeColorId(group.id)
                    opposite.appearanceColors[sourceId]
                        ?: WeTypeAppearanceColorGroups.findById(sourceId)?.defaultColor
                } else own.appearanceColors[group.id]
                group.id to (color ?: group.defaultColor)
            }
        } else own.appearanceColors
        return own.copy(
            backgroundColor = if (BACKGROUND_COLOR_ID in following) opposite.backgroundColor else own.backgroundColor,
            appearanceColors = colors,
            followingColors = following
        )
    }

    fun getLightColor(context: Context): Int = readProfiles(context).profile(false).backgroundColor

    fun getDarkColor(context: Context): Int = readProfiles(context).profile(true).backgroundColor

    fun getBlurRadius(context: Context): Int = readSnapshot(context).blurRadius

    fun getCornerRadius(context: Context): Int = readSnapshot(context).cornerRadius

    fun getKeyCornerRadius(context: Context): Int = readSnapshot(context).keyCornerRadius

    // Preserve the existing setting offset. The host scales this design-unit value with its keys.
    fun keyCornerRadiusToHostUnits(radius: Int): Float = (radius + HOST_KEY_CORNER_OFFSET).toFloat()

    fun isEdgeHighlightEnabled(context: Context): Boolean = readSnapshot(context).edgeHighlightEnabled

    fun getEdgeHighlightIntensity(context: Context): Int = readSnapshot(context).edgeHighlightIntensity

    fun getCandidateBackgroundAlpha(context: Context): Int =
        readSnapshot(context).candidateBackgroundAlpha

    fun getCandidateBackgroundCorner(context: Context): Float =
        readSnapshot(context).candidateBackgroundCorner

    fun getCandidateBackgroundLeftMarginDp(context: Context): Int =
        readSnapshot(context).candidateBackgroundLeftMarginDp

    fun getCandidatePinyinLeftMarginDp(context: Context): Int =
        readSnapshot(context).candidatePinyinLeftMarginDp

    fun getAppearanceColors(context: Context): Map<String, Int> = readSnapshot(context).appearanceColors

    fun isDisableHotUpdate(context: Context): Boolean = readProfiles(context).disableHotUpdate

    fun prepareForHotReload() = synchronized(settingsLock) {
        hostFileObserver?.stopWatching()
        hostFileObserver = null
        hostFile = null
        hostContext = null
        hostDarkModeProvider = null
        cachedXposedProfiles = null
        snapshotDirty.set(true)
    }

    internal fun setHostDarkModeProvider(provider: (() -> Boolean?)?) {
        hostDarkModeProvider = provider
    }

    fun isHostDarkMode(resources: Resources? = null): Boolean {
        runCatching { hostDarkModeProvider?.invoke() }.getOrNull()?.let { return it }
        val configuration = (resources ?: hostContext?.resources)?.configuration ?: return false
        return configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
    }

    fun ensureHostSnapshot(context: Context) {
        val appContext = context.applicationContext ?: context
        if (appContext.packageName != WETYPE_PACKAGE_NAME) return
        synchronized(settingsLock) {
            hostContext = appContext
            if (hostFile == null) {
                val directory = File(appContext.applicationInfo.dataDir, "shared_prefs")
                directory.mkdirs()
                val file = File(directory, "$PREF_GROUP.xml")
                hostFile = HostPreferencesFile(file)
                hostFileObserver = object : FileObserver(
                    directory, CLOSE_WRITE or MOVED_TO or MOVED_FROM or DELETE
                ) {
                    override fun onEvent(event: Int, path: String?) {
                        if (path == file.name || path == "${file.name}.bak") {
                            snapshotDirty.set(true)
                        }
                    }
                }.also { it.startWatching() }
            }
            // Refresh at input/view entry too, including after a process was frozen.
            snapshotDirty.set(true)
            readProfilesXposed()
        }
    }

    fun save(
        context: Context,
        profiles: Profiles,
        onPersisted: (Boolean) -> Unit = {}
    ): Boolean {
        val normalized = profiles.normalized()
        val appContext = context.applicationContext ?: context
        if (appContext.packageName != WETYPE_PACKAGE_NAME) {
            onPersisted(false)
            return false
        }
        ensureHostSnapshot(appContext)
        val persisted = runCatching {
            synchronized(settingsLock) {
                checkNotNull(hostFile).withLock {
                    val preferences = appContext.getSharedPreferences(PREF_GROUP, Context.MODE_PRIVATE)
                    writeProfiles(preferences, normalized)
                }.also { saved ->
                    if (saved) cachedXposedProfiles = normalized
                    snapshotDirty.set(true)
                }
            }
        }.onFailure { Log.e(TAG, "Failed to save host preferences", it) }.getOrDefault(false)
        onPersisted(persisted)
        return persisted
    }

    fun getCurrentBackgroundColorXposed(context: Context): Int =
        readSnapshotXposed(context.resources).backgroundColor

    fun getBlurRadiusXposed(context: Context): Int = readSnapshotXposed(context.resources).blurRadius

    fun getCornerRadiusXposed(context: Context): Int = readSnapshotXposed(context.resources).cornerRadius

    fun getKeyCornerRadiusXposed(resources: Resources? = null): Int =
        readSnapshotXposed(resources).keyCornerRadius

    fun isEdgeHighlightEnabledXposed(context: Context): Boolean =
        readSnapshotXposed(context.resources).edgeHighlightEnabled

    fun getEdgeHighlightIntensityXposed(context: Context): Int =
        readSnapshotXposed(context.resources).edgeHighlightIntensity

    fun getCandidateBackgroundAlphaXposed(resources: Resources? = null): Int =
        readSnapshotXposed(resources).candidateBackgroundAlpha

    fun getCandidateBackgroundCornerXposed(resources: Resources? = null): Float =
        readSnapshotXposed(resources).candidateBackgroundCorner

    fun getCandidateBackgroundLeftMarginDpXposed(resources: Resources? = null): Int =
        readSnapshotXposed(resources).candidateBackgroundLeftMarginDp

    fun getToolbarIconBgOpacityXposed(resources: Resources? = null): Int =
        readSnapshotXposed(resources).toolbarIconBgOpacity

    /** SVG foreground paths separated by newlines; an empty value selects the built-in logo. */
    fun getCustomIconPathXposed(resources: Resources? = null): String =
        readSnapshotXposed(resources).customIconPath

    fun getIconScaleXposed(resources: Resources? = null): Float =
        readSnapshotXposed(resources).iconScale

    fun getCandidatePinyinLeftMarginDpXposed(resources: Resources? = null): Int =
        readSnapshotXposed(resources).candidatePinyinLeftMarginDp

    fun isDisableHotUpdateXposed(): Boolean = readProfilesXposed().disableHotUpdate

    fun isClipboardCrossDeviceXposed(): Boolean = readSnapshotXposed().clipboardCrossDevice

    fun isClipboardUnlimitedRetentionXposed(): Boolean =
        readSnapshotXposed().clipboardUnlimitedRetention

    fun isClipboardUnlimitedTextLengthXposed(): Boolean =
        readSnapshotXposed().clipboardUnlimitedTextLength

    fun isBackgroundImageEnabledXposed(): Boolean = readSnapshotXposed().backgroundImageEnabled

    fun getBackgroundImagePathXposed(): String = readSnapshotXposed().backgroundImagePath

    fun getBackgroundImageVersionXposed(): Long = readSnapshotXposed().backgroundImageVersion

    fun getBackgroundImageCropXposed(): String = readSnapshotXposed().backgroundImageCrop

    fun getBackgroundImageOpacityXposed(): Int = readSnapshotXposed().backgroundImageOpacity

    fun getBackgroundImageBlurXposed(): Int = readSnapshotXposed().backgroundImageBlur

    fun getBackgroundImageDimXposed(): Int = readSnapshotXposed().backgroundImageDim

    fun getBackgroundImageDarkDimXposed(): Int = readSnapshotXposed().backgroundImageDarkDim

    fun getBackgroundImageScaleModeXposed(): Int = readSnapshotXposed().backgroundImageScaleMode

    fun isFollowSystemFontXposed(): Boolean = readSnapshotXposed().followSystemFont

    fun getFontWeightXposed(): Int = readSnapshotXposed().fontWeight.coerceIn(MIN_FONT_WEIGHT, MAX_FONT_WEIGHT)

    fun isIosKeyShadowEnabledXposed(): Boolean = readSnapshotXposed().iosKeyShadowEnabled

    fun getIosKeyShadowIntensityXposed(): Int =
        readSnapshotXposed().iosKeyShadowIntensity.coerceIn(0, MAX_IOS_KEY_SHADOW_INTENSITY)

    fun isFunctionKeyTintEnabledXposed(resources: Resources? = null): Boolean =
        readSnapshotXposed(resources).functionKeyTintEnabled

    fun getFunctionKeyTintIntensityXposed(resources: Resources? = null): Int =
        readSnapshotXposed(resources).functionKeyTintIntensity.coerceIn(0, MAX_FUNCTION_KEY_TINT_INTENSITY)

    /**
     * 基于字母键底色推导 iOS 风格功能键底色（浅色微冷灰、深色更沉通透），
     * 宿主渲染与设置页预览共用同一套算法。
     */
    fun deriveFunctionKeyColor(
        baseColor: Int,
        isDark: Boolean,
        intensityPercent: Int = DEFAULT_FUNCTION_KEY_TINT_INTENSITY
    ): Int {
        val scale = (intensityPercent.coerceIn(0, MAX_FUNCTION_KEY_TINT_INTENSITY) / 100f)
        if (scale <= 0.001f) return baseColor
        val alpha = Color.alpha(baseColor)
        val r = Color.red(baseColor)
        val g = Color.green(baseColor)
        val b = Color.blue(baseColor)
        return if (isDark) {
            val blend = (0.36f * scale).coerceIn(0f, 0.72f)
            val nr = (r * (1f - blend) + 28f * blend).roundToInt().coerceIn(0, 255)
            val ng = (g * (1f - blend) + 28f * blend).roundToInt().coerceIn(0, 255)
            val nb = (b * (1f - blend) + 32f * blend).roundToInt().coerceIn(0, 255)
            val alphaFactor = (1f - 0.10f * scale).coerceIn(0.75f, 1f)
            val na = (alpha * alphaFactor).roundToInt().coerceIn(0, 255)
            Color.argb(na, nr, ng, nb)
        } else {
            val blend = (0.22f * scale).coerceIn(0f, 0.55f)
            val nr = (r * (1f - blend) + 172f * blend).roundToInt().coerceIn(0, 255)
            val ng = (g * (1f - blend) + 179f * blend).roundToInt().coerceIn(0, 255)
            val nb = (b * (1f - blend) + 190f * blend).roundToInt().coerceIn(0, 255)
            val alphaFactor = (1f - 0.08f * scale).coerceIn(0.78f, 1f)
            val na = (alpha * alphaFactor).roundToInt().coerceIn(0, 255)
            Color.argb(na, nr, ng, nb)
        }
    }

    fun getAppearanceColorXposed(groupId: String, resources: Resources? = null): Int =
        readSnapshotXposed(resources).appearanceColors[groupId]
            ?: WeTypeAppearanceColorGroups.findById(groupId)?.defaultColor
            ?: 0

    fun getAppearanceColorsXposed(resources: Resources? = null): Map<String, Int> =
        readSnapshotXposed(resources).appearanceColors

    fun readProfiles(context: Context): Profiles {
        ensureHostSnapshot(context)
        return readProfilesXposed()
    }

    fun readSnapshot(context: Context): Snapshot =
        readProfiles(context).profile(isHostDarkMode(context.resources))

    internal fun readSnapshotXposed(resources: Resources? = null): Snapshot =
        readProfilesXposed().profile(isHostDarkMode(resources))

    internal fun readProfilesXposed(): Profiles {
        if (!snapshotDirty.get()) cachedXposedProfiles?.let { return it }
        return synchronized(settingsLock) {
            val file = hostFile ?: return@synchronized defaultProfiles()
            if (snapshotDirty.getAndSet(false) || cachedXposedProfiles == null) {
                runCatching { file.read().toProfiles() }
                    .onSuccess { cachedXposedProfiles = it }
                    .onFailure {
                        if (cachedXposedProfiles == null) cachedXposedProfiles = defaultProfiles()
                        Log.e(TAG, "Failed to read host preferences", it)
                    }
            }
            cachedXposedProfiles ?: defaultProfiles()
        }
    }

    private fun writeProfiles(preferences: SharedPreferences, profiles: Profiles): Boolean {
        val editor = preferences.edit()
        for (prefix in listOf(LIGHT_PROFILE_PREFIX, DARK_PROFILE_PREFIX)) {
            // Null overrides must erase any previous profile value without reviving legacy values.
            for ((key, count) in listOf("glass_params" to 42, "glass_bloom" to 16)) {
                editor.remove("$prefix${key}_count")
                repeat(count) { editor.remove("$prefix${key}_$it") }
            }
            editor.remove("${prefix}glass_blur_small")
                .remove("${prefix}glass_blur_large")
                .remove("${prefix}glass_material_type")
            WeTypeAppearanceColorGroups.obsoleteGroupIds.forEach { groupId ->
                editor.remove("$prefix$KEY_APPEARANCE_COLOR_PREFIX$groupId")
            }
        }
        profiles.toPreferenceValues().forEach { (key, value) ->
            when (value) {
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is String -> editor.putString(key, value)
            }
        }
        // A fresh token forces a disk write even if another process changed the file
        // while this process still has the same values in its SharedPreferences cache.
        editor.putString(KEY_WRITE_TOKEN, UUID.randomUUID().toString())
            .remove("host_sync_pending")
            .remove("host_sync_revision")
            .remove("remote_sync_pending")
            .remove("last_imported_revision")
        return editor.commit()
    }

    internal fun Profiles.toPreferenceValues(): Map<String, Any> = buildMap {
        val profiles = this@toPreferenceValues.normalized()
        put(KEY_PROFILES_VERSION, 1)
        put(KEY_DISABLE_HOT_UPDATE, disableHotUpdate)
        fun writeProfile(prefix: String, profile: Snapshot) {
            val snapshot = profile
            fun putValue(key: String, value: Any) { put(prefix + key, value) }
            putValue(BACKGROUND_COLOR_ID, snapshot.backgroundColor)
            putValue(KEY_FOLLOWING_COLORS, snapshot.followingColors.sorted().joinToString(","))
            putValue(KEY_BLUR_RADIUS, snapshot.blurRadius)
            putValue(KEY_CORNER_RADIUS, snapshot.cornerRadius)
            putValue(KEY_KEY_CORNER_RADIUS, snapshot.keyCornerRadius)
            putValue(KEY_EDGE_HIGHLIGHT_ENABLED, snapshot.edgeHighlightEnabled)
            putValue(KEY_EDGE_HIGHLIGHT_INTENSITY, snapshot.edgeHighlightIntensity)
            putValue(KEY_EDGE_HIGHLIGHT_STYLE, snapshot.edgeHighlightStyle)
            putValue(KEY_EDGE_HIGHLIGHT_BORDER_LEVEL, snapshot.edgeHighlightBorderLevel)
            putValue(KEY_IOS_KEY_SHADOW, snapshot.iosKeyShadowEnabled)
            putValue(KEY_IOS_KEY_SHADOW_INTENSITY, snapshot.iosKeyShadowIntensity)
            putValue(KEY_FUNCTION_KEY_TINT, snapshot.functionKeyTintEnabled)
            putValue(KEY_FUNCTION_KEY_TINT_INTENSITY, snapshot.functionKeyTintIntensity)
            putValue(KEY_CANDIDATE_BACKGROUND_ALPHA, snapshot.candidateBackgroundAlpha)
            putValue(KEY_CANDIDATE_BACKGROUND_CORNER, snapshot.candidateBackgroundCorner)
            putValue(KEY_CANDIDATE_BACKGROUND_LEFT_MARGIN_DP, snapshot.candidateBackgroundLeftMarginDp)
            putValue(KEY_CANDIDATE_PINYIN_LEFT_MARGIN_DP, snapshot.candidatePinyinLeftMarginDp)
            putValue(KEY_TOOLBAR_ICON_BG_OPACITY, snapshot.toolbarIconBgOpacity)
            putValue(KEY_CUSTOM_ICON_PATH, snapshot.customIconPath)
            putValue(KEY_ICON_SCALE, snapshot.iconScale)
            putValue(KEY_HYPER_MATERIAL_ENABLED, snapshot.hyperMaterialEnabled)
            snapshot.appearanceColors.forEach { (id, color) ->
                putValue(KEY_APPEARANCE_COLOR_PREFIX + id, color)
            }
            fun writeFloats(key: String, values: List<Float>?) {
                values?.let {
                    putValue("${key}_count", it.size)
                    it.forEachIndexed { index, value -> putValue("${key}_$index", value) }
                }
            }
            writeFloats("glass_params", snapshot.glassOverrides.glass)
            writeFloats("glass_bloom", snapshot.glassOverrides.bloom)
            snapshot.glassOverrides.blurRadii?.let {
                putValue("glass_blur_small", it[0])
                putValue("glass_blur_large", it[1])
            }
            snapshot.glassOverrides.materialType?.let { putValue("glass_material_type", it) }
        }
        writeProfile(LIGHT_PROFILE_PREFIX, profiles.light)
        writeProfile(DARK_PROFILE_PREFIX, profiles.dark)
        // 以下设置不分浅色/深色，按全局键存储；读取时合并进两套方案。
        val global = profiles.light
        put(KEY_CLIPBOARD_CROSS_DEVICE, global.clipboardCrossDevice)
        put(KEY_CLIPBOARD_UNLIMITED_RETENTION, global.clipboardUnlimitedRetention)
        put(KEY_CLIPBOARD_UNLIMITED_TEXT_LENGTH, global.clipboardUnlimitedTextLength)
        put(KEY_BACKGROUND_IMAGE_ENABLED, global.backgroundImageEnabled)
        put(KEY_BACKGROUND_IMAGE_PATH, global.backgroundImagePath)
        put(KEY_BACKGROUND_IMAGE_VERSION, global.backgroundImageVersion)
        put(KEY_BACKGROUND_IMAGE_CROP, global.backgroundImageCrop)
        put(KEY_BACKGROUND_IMAGE_OPACITY, global.backgroundImageOpacity)
        put(KEY_BACKGROUND_IMAGE_BLUR, global.backgroundImageBlur)
        put(KEY_BACKGROUND_IMAGE_DIM, global.backgroundImageDim)
        put(KEY_BACKGROUND_IMAGE_DARK_DIM, global.backgroundImageDarkDim)
        put(KEY_BACKGROUND_IMAGE_SCALE_MODE, global.backgroundImageScaleMode)
        put(KEY_FOLLOW_SYSTEM_FONT, global.followSystemFont)
        put(KEY_FONT_WEIGHT, global.fontWeight)
    }

    internal fun Map<String, Any>.toProfiles(): Profiles {
        val hasProfiles = getInt(KEY_PROFILES_VERSION, 0) >= 1
        fun readProfile(isDark: Boolean): Snapshot {
            if (!hasProfiles) return toSnapshot(isDark, legacy = true)
            val prefix = if (isDark) DARK_PROFILE_PREFIX else LIGHT_PROFILE_PREFIX
            val values = entries.filter { it.key.startsWith(prefix) }
                .associate { it.key.removePrefix(prefix) to it.value } +
                entries.filter { isGlobalSettingKey(it.key) }.associate { it.key to it.value }
            return values.toSnapshot(isDark, legacy = false)
        }
        val profiles = Profiles(
            light = readProfile(false),
            dark = readProfile(true),
            disableHotUpdate = getBoolean(KEY_DISABLE_HOT_UPDATE, DEFAULT_DISABLE_HOT_UPDATE)
        ).normalized()
        fun migrateCandidateColor(isDark: Boolean): Snapshot {
            val profile = if (isDark) profiles.dark else profiles.light
            val prefix = if (!hasProfiles) "" else if (isDark) DARK_PROFILE_PREFIX else LIGHT_PROFILE_PREFIX
            if (this["$prefix$KEY_APPEARANCE_COLOR_PREFIX$CANDIDATE_COLOR_GROUP_ID"] is Int) return profile
            // The old candidate hook used the effective brand color, including cross-mode links.
            val previousColor = profiles.profile(isDark).appearanceColors.getValue("theme_color")
            return profile.copy(
                appearanceColors = profile.appearanceColors + (CANDIDATE_COLOR_GROUP_ID to previousColor),
                followingColors = profile.followingColors - CANDIDATE_COLOR_GROUP_ID
            )
        }
        return profiles.copy(light = migrateCandidateColor(false), dark = migrateCandidateColor(true))
    }

    private fun Map<String, Any>.toSnapshot(isDark: Boolean, legacy: Boolean): Snapshot {
        val legacyKeyOpacity = if (legacy && contains(KEY_KEY_OPACITY) &&
            !getBoolean(KEY_KEY_OPACITY_MIGRATED, false)
        ) {
            getInt(KEY_KEY_OPACITY, 255).coerceIn(0, 255)
        } else null
        val backgroundKey = if (legacy) {
            if (isDark) KEY_DARK_COLOR else KEY_LIGHT_COLOR
        } else BACKGROUND_COLOR_ID
        return Snapshot(
            backgroundColor = getInt(backgroundKey, if (isDark) DEFAULT_DARK_COLOR else DEFAULT_LIGHT_COLOR),
            blurRadius = getInt(KEY_BLUR_RADIUS, DEFAULT_BLUR_RADIUS),
            cornerRadius = getInt(KEY_CORNER_RADIUS, DEFAULT_CORNER_RADIUS),
            keyCornerRadius = getInt(KEY_KEY_CORNER_RADIUS, DEFAULT_KEY_CORNER_RADIUS),
            edgeHighlightEnabled = getBoolean(KEY_EDGE_HIGHLIGHT_ENABLED, DEFAULT_EDGE_HIGHLIGHT_ENABLED),
            edgeHighlightIntensity = getInt(KEY_EDGE_HIGHLIGHT_INTENSITY, DEFAULT_EDGE_HIGHLIGHT_INTENSITY),
            edgeHighlightStyle = getInt(KEY_EDGE_HIGHLIGHT_STYLE, DEFAULT_EDGE_HIGHLIGHT_STYLE),
            edgeHighlightBorderLevel = getInt(KEY_EDGE_HIGHLIGHT_BORDER_LEVEL, DEFAULT_EDGE_HIGHLIGHT_BORDER_LEVEL),
            iosKeyShadowEnabled = getBoolean(KEY_IOS_KEY_SHADOW, DEFAULT_IOS_KEY_SHADOW),
            iosKeyShadowIntensity = getInt(KEY_IOS_KEY_SHADOW_INTENSITY, DEFAULT_IOS_KEY_SHADOW_INTENSITY),
            functionKeyTintEnabled = getBoolean(KEY_FUNCTION_KEY_TINT, DEFAULT_FUNCTION_KEY_TINT),
            functionKeyTintIntensity = getInt(KEY_FUNCTION_KEY_TINT_INTENSITY, DEFAULT_FUNCTION_KEY_TINT_INTENSITY),
            candidateBackgroundAlpha = getInt(KEY_CANDIDATE_BACKGROUND_ALPHA, DEFAULT_CANDIDATE_BACKGROUND_ALPHA),
            candidateBackgroundCorner = getFloat(KEY_CANDIDATE_BACKGROUND_CORNER, DEFAULT_CANDIDATE_BACKGROUND_CORNER),
            candidateBackgroundLeftMarginDp = getInt(KEY_CANDIDATE_BACKGROUND_LEFT_MARGIN_DP, DEFAULT_CANDIDATE_BACKGROUND_LEFT_MARGIN_DP),
            candidatePinyinLeftMarginDp = getInt(KEY_CANDIDATE_PINYIN_LEFT_MARGIN_DP, DEFAULT_CANDIDATE_PINYIN_LEFT_MARGIN_DP),
            toolbarIconBgOpacity = getInt(KEY_TOOLBAR_ICON_BG_OPACITY, DEFAULT_TOOLBAR_ICON_BG_OPACITY),
            customIconPath = getString(KEY_CUSTOM_ICON_PATH, DEFAULT_CUSTOM_ICON_PATH),
            iconScale = getFloat(KEY_ICON_SCALE, DEFAULT_ICON_SCALE),
            appearanceColors = WeTypeAppearanceColorGroups.groups.associate { group ->
                val fallbackColor = if (legacy && group.id == ICON_COLOR_GROUP_ID) {
                    getInt("${KEY_APPEARANCE_COLOR_PREFIX}theme_color", group.defaultColor)
                } else if (legacyKeyOpacity != null) {
                    legacyKeyColorDefaults[group.id] ?: group.defaultColor
                } else group.defaultColor
                val color = getInt("$KEY_APPEARANCE_COLOR_PREFIX${group.id}", fallbackColor)
                group.id to migrateLegacyKeyOpacity(group, color, legacyKeyOpacity)
            },
            hyperMaterialEnabled = getBoolean(KEY_HYPER_MATERIAL_ENABLED, DEFAULT_HYPER_MATERIAL_ENABLED),
            clipboardCrossDevice = getBoolean(
                KEY_CLIPBOARD_CROSS_DEVICE,
                DEFAULT_CLIPBOARD_CROSS_DEVICE
            ),
            clipboardUnlimitedRetention = getBoolean(
                KEY_CLIPBOARD_UNLIMITED_RETENTION,
                DEFAULT_CLIPBOARD_UNLIMITED_RETENTION
            ),
            clipboardUnlimitedTextLength = getBoolean(
                KEY_CLIPBOARD_UNLIMITED_TEXT_LENGTH,
                DEFAULT_CLIPBOARD_UNLIMITED_TEXT_LENGTH
            ),
            backgroundImageEnabled = getBoolean(
                KEY_BACKGROUND_IMAGE_ENABLED,
                DEFAULT_BACKGROUND_IMAGE_ENABLED
            ) && getString(KEY_BACKGROUND_IMAGE_PATH, DEFAULT_BACKGROUND_IMAGE_PATH).isNotEmpty(),
            backgroundImagePath = getString(
                KEY_BACKGROUND_IMAGE_PATH,
                DEFAULT_BACKGROUND_IMAGE_PATH
            ),
            backgroundImageVersion = getLong(KEY_BACKGROUND_IMAGE_VERSION, 0L),
            backgroundImageCrop = WeTypeCrop.format(
                WeTypeCrop.parse(getString(KEY_BACKGROUND_IMAGE_CROP, DEFAULT_BACKGROUND_IMAGE_CROP))
            ),
            backgroundImageOpacity = getInt(
                KEY_BACKGROUND_IMAGE_OPACITY,
                DEFAULT_BACKGROUND_IMAGE_OPACITY
            ).coerceIn(0, 255),
            backgroundImageBlur = getInt(
                KEY_BACKGROUND_IMAGE_BLUR,
                DEFAULT_BACKGROUND_IMAGE_BLUR
            ).coerceIn(0, 500),
            backgroundImageDim = getInt(
                KEY_BACKGROUND_IMAGE_DIM,
                DEFAULT_BACKGROUND_IMAGE_DIM
            ).coerceIn(0, 100),
            backgroundImageDarkDim = getInt(
                KEY_BACKGROUND_IMAGE_DARK_DIM,
                DEFAULT_BACKGROUND_IMAGE_DARK_DIM
            ).coerceIn(0, 100),
            backgroundImageScaleMode = getInt(
                KEY_BACKGROUND_IMAGE_SCALE_MODE,
                DEFAULT_BACKGROUND_IMAGE_SCALE_MODE
            ).coerceIn(0, 1),
            glassOverrides = GlassMaterialOverrides.read(this),
            followingColors = if (legacy) emptySet() else getString(KEY_FOLLOWING_COLORS, "")
                .split(',').toSet(),
            followSystemFont = getBoolean(KEY_FOLLOW_SYSTEM_FONT, DEFAULT_FOLLOW_SYSTEM_FONT),
            fontWeight = getInt(KEY_FONT_WEIGHT, DEFAULT_FONT_WEIGHT).coerceIn(MIN_FONT_WEIGHT, MAX_FONT_WEIGHT)
        ).normalized()
    }

    private fun Profiles.normalized(): Profiles {
        val normalizedLight = light.normalized()
        val normalizedDark = dark.normalized()
        // Corrupt mutual links resolve to the light profile's original color, never recurse.
        val lightFollowing = normalizedLight.followingColors.filterTo(mutableSetOf()) { id ->
            oppositeColorId(id) !in normalizedDark.followingColors
        }
        return copy(
            light = normalizedLight.copy(followingColors = lightFollowing),
            dark = normalizedDark
        )
    }

    private fun Snapshot.normalized(): Snapshot = copy(
        blurRadius = blurRadius.coerceIn(0, 100),
        cornerRadius = cornerRadius.coerceIn(0, MAX_CORNER_RADIUS),
        keyCornerRadius = keyCornerRadius.coerceIn(0, MAX_KEY_CORNER_RADIUS),
        edgeHighlightIntensity = edgeHighlightIntensity.coerceIn(0, 200),
        edgeHighlightStyle = edgeHighlightStyle.coerceIn(EDGE_HIGHLIGHT_STYLE_CLEAR_GLASS, EDGE_HIGHLIGHT_STYLE_LEGACY_SHADOW),
        edgeHighlightBorderLevel = edgeHighlightBorderLevel.coerceIn(EDGE_BORDER_SUBTLE, EDGE_BORDER_CRISP),
        iosKeyShadowIntensity = iosKeyShadowIntensity.coerceIn(0, MAX_IOS_KEY_SHADOW_INTENSITY),
        functionKeyTintIntensity = functionKeyTintIntensity.coerceIn(0, MAX_FUNCTION_KEY_TINT_INTENSITY),
        candidateBackgroundAlpha = candidateBackgroundAlpha.coerceIn(0, 255),
        candidateBackgroundCorner = candidateBackgroundCorner.coerceIn(0f, MAX_CANDIDATE_BACKGROUND_CORNER.toFloat()),
        candidateBackgroundLeftMarginDp = candidateBackgroundLeftMarginDp.coerceIn(0, 64),
        candidatePinyinLeftMarginDp = candidatePinyinLeftMarginDp.coerceIn(0, 64),
        toolbarIconBgOpacity = toolbarIconBgOpacity.coerceIn(0, 255),
        iconScale = iconScale.coerceIn(MIN_ICON_SCALE, MAX_ICON_SCALE),
        appearanceColors = WeTypeAppearanceColorGroups.groups.associate { group ->
            group.id to (appearanceColors[group.id] ?: group.defaultColor)
        },
        followingColors = followingColors.filterTo(mutableSetOf()) { it in colorIds },
        backgroundImageEnabled = backgroundImageEnabled && backgroundImagePath.isNotEmpty(),
        backgroundImageCrop = WeTypeCrop.format(WeTypeCrop.parse(backgroundImageCrop)),
        backgroundImageOpacity = backgroundImageOpacity.coerceIn(0, 255),
        backgroundImageBlur = backgroundImageBlur.coerceIn(0, 500),
        backgroundImageDim = backgroundImageDim.coerceIn(0, 100),
        backgroundImageDarkDim = backgroundImageDarkDim.coerceIn(0, 100),
        backgroundImageScaleMode = backgroundImageScaleMode.coerceIn(0, 1),
        fontWeight = fontWeight.coerceIn(MIN_FONT_WEIGHT, MAX_FONT_WEIGHT)
    )

    private fun migrateLegacyKeyOpacity(
        group: WeTypeAppearanceColorGroup,
        color: Int,
        legacyKeyOpacity: Int?
    ): Int {
        if (!group.isKeyColorGroup || legacyKeyOpacity == null || color ushr 24 != 0xFF) return color
        return (legacyKeyOpacity shl 24) or (color and 0x00FFFFFF)
    }

    private fun Map<String, Any>.getInt(key: String, default: Int): Int = this[key] as? Int ?: default

    /** 不分浅色/深色的全局键，读取时合并进两套外观方案。 */
    private fun isGlobalSettingKey(key: String): Boolean =
        key == KEY_CLIPBOARD_CROSS_DEVICE ||
            key == KEY_CLIPBOARD_UNLIMITED_RETENTION || key == KEY_CLIPBOARD_UNLIMITED_TEXT_LENGTH ||
            key == KEY_BACKGROUND_IMAGE_ENABLED || key == KEY_BACKGROUND_IMAGE_PATH ||
            key == KEY_BACKGROUND_IMAGE_VERSION || key == KEY_BACKGROUND_IMAGE_CROP ||
            key == KEY_BACKGROUND_IMAGE_OPACITY || key == KEY_BACKGROUND_IMAGE_BLUR ||
            key == KEY_BACKGROUND_IMAGE_DIM || key == KEY_BACKGROUND_IMAGE_DARK_DIM ||
            key == KEY_BACKGROUND_IMAGE_SCALE_MODE || key == KEY_FOLLOW_SYSTEM_FONT ||
            key == KEY_FONT_WEIGHT

    private fun Map<String, Any>.getLong(key: String, default: Long): Long =
        (this[key] as? Long) ?: (this[key] as? Int)?.toLong() ?: default

    private fun Map<String, Any>.getFloat(key: String, default: Float): Float = this[key] as? Float ?: default
    private fun Map<String, Any>.getBoolean(key: String, default: Boolean): Boolean = this[key] as? Boolean ?: default
    private fun Map<String, Any>.getString(key: String, default: String): String = this[key] as? String ?: default

    fun defaultSnapshot(isDark: Boolean): Snapshot = Snapshot(
        backgroundColor = if (isDark) DEFAULT_DARK_COLOR else DEFAULT_LIGHT_COLOR,
        blurRadius = DEFAULT_BLUR_RADIUS,
        cornerRadius = DEFAULT_CORNER_RADIUS,
        keyCornerRadius = DEFAULT_KEY_CORNER_RADIUS,
        edgeHighlightEnabled = DEFAULT_EDGE_HIGHLIGHT_ENABLED,
        edgeHighlightIntensity = DEFAULT_EDGE_HIGHLIGHT_INTENSITY,
        edgeHighlightStyle = DEFAULT_EDGE_HIGHLIGHT_STYLE,
        edgeHighlightBorderLevel = DEFAULT_EDGE_HIGHLIGHT_BORDER_LEVEL,
        iosKeyShadowEnabled = DEFAULT_IOS_KEY_SHADOW,
        iosKeyShadowIntensity = DEFAULT_IOS_KEY_SHADOW_INTENSITY,
        functionKeyTintEnabled = DEFAULT_FUNCTION_KEY_TINT,
        functionKeyTintIntensity = DEFAULT_FUNCTION_KEY_TINT_INTENSITY,
        candidateBackgroundAlpha = DEFAULT_CANDIDATE_BACKGROUND_ALPHA,
        candidateBackgroundCorner = DEFAULT_CANDIDATE_BACKGROUND_CORNER,
        candidateBackgroundLeftMarginDp = DEFAULT_CANDIDATE_BACKGROUND_LEFT_MARGIN_DP,
        candidatePinyinLeftMarginDp = DEFAULT_CANDIDATE_PINYIN_LEFT_MARGIN_DP,
        toolbarIconBgOpacity = DEFAULT_TOOLBAR_ICON_BG_OPACITY,
        customIconPath = DEFAULT_CUSTOM_ICON_PATH,
        iconScale = DEFAULT_ICON_SCALE,
        appearanceColors = WeTypeAppearanceColorGroups.defaultColors(),
        hyperMaterialEnabled = DEFAULT_HYPER_MATERIAL_ENABLED,
        clipboardCrossDevice = DEFAULT_CLIPBOARD_CROSS_DEVICE,
        clipboardUnlimitedRetention = DEFAULT_CLIPBOARD_UNLIMITED_RETENTION,
        clipboardUnlimitedTextLength = DEFAULT_CLIPBOARD_UNLIMITED_TEXT_LENGTH,
        backgroundImageEnabled = DEFAULT_BACKGROUND_IMAGE_ENABLED,
        backgroundImagePath = DEFAULT_BACKGROUND_IMAGE_PATH,
        backgroundImageVersion = 0L,
        backgroundImageCrop = DEFAULT_BACKGROUND_IMAGE_CROP,
        backgroundImageOpacity = DEFAULT_BACKGROUND_IMAGE_OPACITY,
        backgroundImageBlur = DEFAULT_BACKGROUND_IMAGE_BLUR,
        backgroundImageDim = DEFAULT_BACKGROUND_IMAGE_DIM,
        backgroundImageDarkDim = DEFAULT_BACKGROUND_IMAGE_DARK_DIM,
        backgroundImageScaleMode = DEFAULT_BACKGROUND_IMAGE_SCALE_MODE,
        followSystemFont = DEFAULT_FOLLOW_SYSTEM_FONT,
        fontWeight = DEFAULT_FONT_WEIGHT
    )

    fun defaultProfiles(): Profiles = Profiles(defaultSnapshot(false), defaultSnapshot(true))
}
