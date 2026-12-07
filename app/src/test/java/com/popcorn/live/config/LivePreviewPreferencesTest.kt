package com.popcorn.live.config

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class LivePreviewPreferencesTest {
    @Test
    fun keepsSoundByDefaultAndRestoresTheChosenMode() {
        val context = RuntimeEnvironment.getApplication()
        val preferences = LivePreviewPreferences(context)
        assertEquals(LivePreviewMode.WithSound, preferences.mode.value)

        preferences.setMode(LivePreviewMode.Muted)
        assertEquals(LivePreviewMode.Muted, preferences.mode.value)
        assertEquals(LivePreviewMode.Muted, LivePreviewPreferences(context).mode.value)

        preferences.setMode(LivePreviewMode.Off)
        assertEquals(LivePreviewMode.Off, preferences.mode.value)
        assertEquals(LivePreviewMode.Off, LivePreviewPreferences(context).mode.value)
    }
}
