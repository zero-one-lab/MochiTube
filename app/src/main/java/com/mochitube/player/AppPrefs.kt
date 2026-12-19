package com.mochitube.player

import android.content.Context

object AppPrefs {
    private const val PREF_NAME = "mochitube_prefs"
    private const val KEY_ADBLOCK = "adblock_enabled"
    private const val KEY_HIDE_SHORTS = "hide_shorts"
    private const val KEY_OLED_BLACK = "oled_black"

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
