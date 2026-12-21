package com.mochitube.player

import android.content.Context
import android.graphics.Color

enum class AppearanceMode(val id: String, val label: String) {
    LIGHT("light", "☀️ Sáng"),
    DARK("dark", "🌙 Tối"),
    AMOLED("amoled", "🖤 AMOLED");

    companion object {
        fun fromId(id: String?): AppearanceMode =
            entries.firstOrNull { it.id == id } ?: DARK
    }
}

data class AppTheme(
    val id: String,
    val name: String,
    val accentHex: String,
    val accentSoftHex: String,
    val lightAccentHex: String,
    val lightAccentSoftHex: String,
    val surfaceHex: String,
    val cardHex: String,
    val lightSurfaceHex: String,
    val lightCardHex: String = "#FFFFFF",
    val onAccentDark: Boolean = false
) {
    val accentColor: Int get() = Color.parseColor(accentHex)
    val accentSoftColor: Int get() = Color.parseColor(accentSoftHex)

    fun accentHex(isLight: Boolean): String = if (isLight) lightAccentHex else accentHex
    fun accentColor(isLight: Boolean): Int = Color.parseColor(if (isLight) lightAccentHex else accentHex)
    fun accentSoftColor(isLight: Boolean): Int = Color.parseColor(if (isLight) lightAccentSoftHex else accentSoftHex)

    fun surfaceHex(mode: AppearanceMode): String = when (mode) {
        AppearanceMode.LIGHT -> lightSurfaceHex
        AppearanceMode.DARK -> surfaceHex
        AppearanceMode.AMOLED -> "#000000"
    }

    fun cardHex(mode: AppearanceMode): String = when (mode) {
        AppearanceMode.LIGHT -> lightCardHex
        AppearanceMode.DARK -> cardHex
        AppearanceMode.AMOLED -> "#111116"
    }

    fun surfaceColor(mode: AppearanceMode): Int = Color.parseColor(surfaceHex(mode))
    fun cardColor(mode: AppearanceMode): Int = Color.parseColor(cardHex(mode))

    fun pillBgColor(isLight: Boolean): Int {
        val c = accentColor(isLight)
        val alpha = if (isLight) 34 else 46
        return Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c))
    }

    fun borderGlowColor(isLight: Boolean): Int {
        val c = accentColor(isLight)
        val alpha = if (isLight) 56 else 72
        return Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c))
    }

    fun onAccentColor(isLight: Boolean): Int =
        if (isLight) Color.WHITE else if (onAccentDark) Color.parseColor("#111114") else Color.WHITE
}

object AppPrefs {
    private const val PREF_NAME = "mochitube_prefs"
    private const val KEY_ADBLOCK = "adblock_enabled"
    private const val KEY_HIDE_SHORTS = "hide_shorts"
    private const val KEY_OLED_BLACK = "oled_black"
    private const val KEY_THEME_ID = "theme_id"
    private const val KEY_APPEARANCE = "appearance_mode"
    private const val KEY_SPONSORBLOCK = "sponsorblock_enabled"
    private const val KEY_PREFER_HD = "prefer_hd_enabled"
    private const val KEY_SHOW_DISLIKE = "show_dislike_enabled"
    private const val KEY_AUTO_LOOP = "auto_loop_enabled"
    private const val KEY_DEFAULT_SPEED = "default_speed"
    private const val KEY_AUDIO_SAVER_BG = "audio_saver_bg"
    private const val KEY_VOLUME_BOOST = "volume_boost_pct"
    private const val KEY_HIDE_ENDSCREEN = "hide_endscreen"
    private const val KEY_SWIPE_FULLSCREEN = "swipe_fullscreen"
    private const val KEY_INCOGNITO = "incognito_enabled"
    private const val KEY_STABLE_VOLUME = "stable_volume_enabled"

    val THEMES: List<AppTheme> = listOf(
        AppTheme(
            id = "mochi_pink",
            name = "Mochi Hồng",
            accentHex = "#FF3B6B",
            accentSoftHex = "#FF7AA2",
            lightAccentHex = "#E11D55",
            lightAccentSoftHex = "#FB7185",
            surfaceHex = "#0E0E12",
            cardHex = "#18181F",
            lightSurfaceHex = "#FFF8FA"
        ),
        AppTheme(
            id = "matcha",
            name = "Matcha",
            accentHex = "#22C55E",
            accentSoftHex = "#6EE7B7",
            lightAccentHex = "#16A34A",
            lightAccentSoftHex = "#4ADE80",
            surfaceHex = "#0C110E",
            cardHex = "#151D18",
            lightSurfaceHex = "#F5FBF7",
            onAccentDark = true
        ),
        AppTheme(
            id = "lavender",
            name = "Oải Hương",
            accentHex = "#A855F7",
            accentSoftHex = "#D8B4FE",
            lightAccentHex = "#8B5CF6",
            lightAccentSoftHex = "#C084FC",
            surfaceHex = "#0F0D14",
            cardHex = "#1A1624",
            lightSurfaceHex = "#FAF7FF"
        ),
        AppTheme(
            id = "ocean",
            name = "Biển Sâu",
            accentHex = "#38BDF8",
            accentSoftHex = "#7DD3FC",
            lightAccentHex = "#0284C7",
            lightAccentSoftHex = "#38BDF8",
            surfaceHex = "#0B1016",
            cardHex = "#141C26",
            lightSurfaceHex = "#F4FAFF",
            onAccentDark = true
        ),
        AppTheme(
            id = "sunset",
            name = "Hoàng Hôn",
            accentHex = "#FB923C",
            accentSoftHex = "#FDBA74",
            lightAccentHex = "#EA580C",
            lightAccentSoftHex = "#FB923C",
            surfaceHex = "#120E0C",
            cardHex = "#1E1714",
            lightSurfaceHex = "#FFF8F3",
            onAccentDark = true
        ),
        AppTheme(
            id = "mono",
            name = "Tối Giản",
            accentHex = "#F4F4F5",
            accentSoftHex = "#A1A1AA",
            lightAccentHex = "#18181B",
            lightAccentSoftHex = "#52525B",
            surfaceHex = "#0D0D0F",
            cardHex = "#18181B",
            lightSurfaceHex = "#F6F6F9",
            onAccentDark = true
        )
    )

    fun getThemeId(context: Context): String =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_THEME_ID, "mochi_pink") ?: "mochi_pink"

    fun setThemeId(context: Context, id: String) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_THEME_ID, id).apply()
    }

    fun getTheme(context: Context): AppTheme {
        val id = getThemeId(context)
        return THEMES.firstOrNull { it.id == id } ?: THEMES.first()
    }

    fun getAppearanceMode(context: Context): AppearanceMode {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_APPEARANCE, null)
        if (saved != null) return AppearanceMode.fromId(saved)
        return if (prefs.getBoolean(KEY_OLED_BLACK, false)) AppearanceMode.AMOLED else AppearanceMode.DARK
    }

    fun setAppearanceMode(context: Context, mode: AppearanceMode) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_APPEARANCE, mode.id)
            .putBoolean(KEY_OLED_BLACK, mode == AppearanceMode.AMOLED)
            .apply()
    }

    fun isAdBlockEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ADBLOCK, true)

    fun setAdBlockEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ADBLOCK, enabled).apply()
    }

    fun isHideShorts(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_HIDE_SHORTS, false)

    fun setHideShorts(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_HIDE_SHORTS, enabled).apply()
    }

    fun isOledBlack(context: Context): Boolean = getAppearanceMode(context) == AppearanceMode.AMOLED

    fun setOledBlack(context: Context, enabled: Boolean) {
        setAppearanceMode(context, if (enabled) AppearanceMode.AMOLED else AppearanceMode.DARK)
    }

    fun isSponsorBlockEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SPONSORBLOCK, true)

    fun setSponsorBlockEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SPONSORBLOCK, enabled).apply()
    }

    fun isPreferHdEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_PREFER_HD, true)

    fun setPreferHdEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_PREFER_HD, enabled).apply()
    }

    fun isShowDislikeEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SHOW_DISLIKE, true)

    fun setShowDislikeEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SHOW_DISLIKE, enabled).apply()
    }

    fun isAutoLoopEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_LOOP, false)

    fun setAutoLoopEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTO_LOOP, enabled).apply()
    }

    fun getDefaultSpeed(context: Context): Float =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_DEFAULT_SPEED, 1.0f).coerceIn(0.5f, 2.0f)

    fun setDefaultSpeed(context: Context, speed: Float) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putFloat(KEY_DEFAULT_SPEED, speed.coerceIn(0.5f, 2.0f)).apply()
    }

    fun isAudioSaverBgEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUDIO_SAVER_BG, true)

    fun setAudioSaverBgEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUDIO_SAVER_BG, enabled).apply()
    }

    fun getVolumeBoostPercent(context: Context): Int =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_VOLUME_BOOST, 100).coerceIn(100, 200)

    fun setVolumeBoostPercent(context: Context, pct: Int) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_VOLUME_BOOST, pct.coerceIn(100, 200)).apply()
    }

    fun isHideEndScreenEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_HIDE_ENDSCREEN, true)

    fun setHideEndScreenEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_HIDE_ENDSCREEN, enabled).apply()
    }

    fun isSwipeFullscreenEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SWIPE_FULLSCREEN, true)

    fun setSwipeFullscreenEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SWIPE_FULLSCREEN, enabled).apply()
    }

    fun isIncognitoEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_INCOGNITO, false)

    fun setIncognitoEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_INCOGNITO, enabled).apply()
    }

    fun isStableVolumeEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_STABLE_VOLUME, false)

    fun setStableVolumeEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_STABLE_VOLUME, enabled).apply()
    }
}
