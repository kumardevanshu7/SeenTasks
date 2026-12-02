package com.arigatolabs.seen1hr.data

import android.content.Context

data class TimerSettingsState(
    val selectedToneId: String = "zen_bowl",
    val customToneUri: String? = null,
    val customToneTitle: String? = null,
    val lockScreenEnabled: Boolean = true,
    val overlayEnabled: Boolean = true,
    val vibrateEnabled: Boolean = true,
)

class TimerSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): TimerSettingsState = TimerSettingsState(
        selectedToneId = prefs.getString(KEY_TONE_ID, "zen_bowl") ?: "zen_bowl",
        customToneUri = prefs.getString(KEY_CUSTOM_URI, null)?.takeIf { it.isNotBlank() },
        customToneTitle = prefs.getString(KEY_CUSTOM_TITLE, null)?.takeIf { it.isNotBlank() },
        lockScreenEnabled = prefs.getBoolean(KEY_LOCK_SCREEN, true),
        overlayEnabled = prefs.getBoolean(KEY_OVERLAY, true),
        vibrateEnabled = prefs.getBoolean(KEY_VIBRATE, true),
    )

    fun save(state: TimerSettingsState) {
        prefs.edit()
            .putString(KEY_TONE_ID, state.selectedToneId)
            .putString(KEY_CUSTOM_URI, state.customToneUri)
            .putString(KEY_CUSTOM_TITLE, state.customToneTitle)
            .putBoolean(KEY_LOCK_SCREEN, state.lockScreenEnabled)
            .putBoolean(KEY_OVERLAY, state.overlayEnabled)
            .putBoolean(KEY_VIBRATE, state.vibrateEnabled)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "seen_1hr_prefs"
        private const val KEY_TONE_ID = "settings_tone_id"
        private const val KEY_CUSTOM_URI = "settings_custom_tone_uri"
        private const val KEY_CUSTOM_TITLE = "settings_custom_tone_title"
        private const val KEY_LOCK_SCREEN = "settings_lock_screen_enabled"
        private const val KEY_OVERLAY = "settings_overlay_enabled"
        private const val KEY_VIBRATE = "settings_vibrate_enabled"
    }
}
