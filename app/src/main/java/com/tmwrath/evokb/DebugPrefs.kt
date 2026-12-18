package com.tmwrath.evokb

import android.content.Context

object DebugPrefs {
    private const val PREFS_NAME = "driftkey_prefs"
    private const val KEY_DEBUG = "debug_mode"
    private const val KEY_CALIBRATION_OVERLAY = "debug_calibration_overlay"
    private const val KEY_SHOW_TOUCHES = "debug_show_touches"
    private const val KEY_INTERACTION_LOG = "debug_interaction_log"

    fun isDebugMode(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_DEBUG, false)

    fun setDebugMode(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_DEBUG, enabled).apply()
    }

    fun isCalibrationOverlayEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_CALIBRATION_OVERLAY, true)

    fun setCalibrationOverlayEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_CALIBRATION_OVERLAY, enabled).apply()
    }

    fun areTouchesShown(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SHOW_TOUCHES, false)

    fun setShowTouches(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SHOW_TOUCHES, enabled).apply()
    }

    fun isInteractionLogEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_INTERACTION_LOG, false)

    fun setInteractionLogEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_INTERACTION_LOG, enabled).apply()
    }
}
