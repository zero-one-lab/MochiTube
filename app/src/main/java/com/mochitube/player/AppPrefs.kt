package com.mochitube.player

import android.content.Context
import android.graphics.Color

data class AppTheme(
    val id: String,
    val name: String,
    val accentHex: String,
    val accentSoftHex: String,
    val surfaceHex: String,
    val cardHex: String,
    val onAccentDark: Boolean = false
) {
    val accentColor: Int get() = Color.parseColor(accentHex)
    val accentSoftColor: Int get() = Color.parseColor(accentSoftHex)
    val surfaceColor: Int get() = Color.parseColor(surfaceHex)
    val cardColor: Int get() = Color.parseColor(cardHex)
    val pillBgColor: Int get() = Color.argb(46, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
    val borderGlowColor: Int get() = Color.argb(72, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
    val onAccentColor: Int get() = if (onAccentDark) Color.parseColor("#111114") else Color.WHITE
}

object AppPrefs {
    private const val PREF_NAME = "mochitube_prefs"
    private const val KEY_ADBLOCK = "adblock_enabled"
    private const val KEY_HIDE_SHORTS = "hide_shorts"
    private const val KEY_OLED_BLACK = "oled_black"
    private const val KEY_THEME_ID = "theme_id"

    val THEMES: List<AppTheme> = listOf(
        AppTheme(
            id = "mochi_pink",
            name = "Mochi Hồng",
            accentHex = "#FF3B6B",
            accentSoftHex = "#FF7AA2",
            surfaceHex = "#0E0E12",
            cardHex = "#18181F"
        ),
        AppTheme(
            id = "matcha",
            name = "Matcha",
            accentHex = "#22C55E",
            accentSoftHex = "#6EE7B7",
            surfaceHex = "#0C110E",
            cardHex = "#151D18",
            onAccentDark = true
        ),
        AppTheme(
            id = "lavender",
            name = "Oải Hương",
            accentHex = "#A855F7",
            accentSoftHex = "#D8B4FE",
            surfaceHex = "#0F0D14",
            cardHex = "#1A1624"
        ),
        AppTheme(
            id = "ocean",
            name = "Biển Sâu",
            accentHex = "#38BDF8",
            accentSoftHex = "#7DD3FC",
            surfaceHex = "#0B1016",
            cardHex = "#141C26",
            onAccentDark = true
        ),
        AppTheme(
            id = "sunset",
            name = "Hoàng Hôn",
            accentHex = "#FB923C",
            accentSoftHex = "#FDBA74",
            surfaceHex = "#120E0C",
            cardHex = "#1E1714",
            onAccentDark = true
        ),
        AppTheme(
            id = "mono",
            name = "Tối Giản",
            accentHex = "#F4F4F5",
            accentSoftHex = "#A1A1AA",
            surfaceHex = "#0D0D0F",
            cardHex = "#18181B",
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

    fun isOledBlack(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_OLED_BLACK, false)

    fun setOledBlack(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_OLED_BLACK, enabled).apply()
    }
}
