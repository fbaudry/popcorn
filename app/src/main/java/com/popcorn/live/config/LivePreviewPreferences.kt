package com.popcorn.live.config

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LivePreviewMode(internal val preferenceValue: String) {
    WithSound("with_sound"),
    Muted("muted"),
    Off("off"),
}

class LivePreviewPreferences(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val selectedMode = MutableStateFlow(
        preferences.getString(KEY_MODE, null).let { savedMode ->
            LivePreviewMode.entries.firstOrNull { it.preferenceValue == savedMode } ?: LivePreviewMode.WithSound
        },
    )

    val mode: StateFlow<LivePreviewMode> = selectedMode.asStateFlow()

    fun setMode(mode: LivePreviewMode) {
        preferences.edit().putString(KEY_MODE, mode.preferenceValue).apply()
        selectedMode.value = mode
    }

    private companion object {
        const val PREFERENCES_NAME = "popcorn_playback"
        const val KEY_MODE = "live_preview_mode"
    }
}
