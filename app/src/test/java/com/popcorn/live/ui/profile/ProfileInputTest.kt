package com.popcorn.live.ui.profile

import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.test.platform.app.InstrumentationRegistry
import com.popcorn.live.user.AccountProfiles
import com.popcorn.live.user.LibraryOwner
import com.popcorn.live.user.ProfileTheme
import com.popcorn.live.user.ViewerProfile
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h720dp-land-mdpi")
class ProfileInputTest {
    @Test
    fun pickerKeepsHistorySelectableWithoutMakingItAnEditableProfile() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            val activity = controller.get()
            val account = mutableStateOf(AccountProfiles(emptyList(), null, hasLegacyHistory = true))
            var dismissals = 0
            activity.setContent {
                key(account.value) {
                    ProfileSelector(account.value, onSelect = { account.value = it }, onDismiss = { dismissals++ })
                }
            }
            val main = Shadows.shadowOf(Looper.getMainLooper())
            controller.windowFocusChanged(true)
            main.idleFor(Duration.ofMillis(350))

            fun press(code: Int) {
                activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
                activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
                main.idleFor(Duration.ofMillis(350))
            }
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(1, dismissals)
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            activity.onBackPressedDispatcher.onBackPressed()
            main.idleFor(Duration.ofMillis(350))
            assertEquals(1, dismissals)
            activity.onBackPressedDispatcher.onBackPressed()
            assertEquals(2, dismissals)

            val lou = ViewerProfile("lou", "Lou", ProfileTheme.NEON)
            account.value = account.value.copy(profiles = listOf(lou))
            main.idleFor(Duration.ofMillis(350))
            press(KeyEvent.KEYCODE_DPAD_LEFT)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(lou, account.value.selected)
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(LibraryOwner.Legacy, account.value.owner)
            assertEquals(listOf(lou), account.value.profiles)

            val viewers = listOf("Lou", "Camille", "Sacha", "Noé", "Alix", "Sam").map {
                ViewerProfile(it, it, ProfileTheme.NEON)
            }
            account.value = AccountProfiles(viewers, "Noé", hasLegacyHistory = true)
            main.idleFor(Duration.ofMillis(350))
            // The fourth viewer must still reach Edit with a seventh card in the picker.
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(ViewerProfile("Noé", "Noé", ProfileTheme.ART_DECO), account.value.selected)
            assertEquals(6, account.value.profiles.size)
            assertEquals(true, account.value.hasLegacyHistory)
        } finally {
            controller.pause().stop().destroy()
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
        }
    }

    @Test
    fun keysSentInOneFramePreserveLettersAndDeletionsUntilEnter() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            val activity = controller.get()
            val name = mutableStateOf("")
            var submitted: String? = null
            activity.setContent {
                Column {
                    ProfileKeyboard(name, 'A', ProfileTheme.ART_DECO, onPreview = {}, onContinue = { submitted = name.value })
                }
            }
            controller.windowFocusChanged(true)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))

            fun press(key: Int) {
                activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
                activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
            }
            press(KeyEvent.KEYCODE_L)
            press(KeyEvent.KEYCODE_O)
            press(KeyEvent.KEYCODE_I)
            press(KeyEvent.KEYCODE_DEL)
            press(KeyEvent.KEYCODE_U)
            press(KeyEvent.KEYCODE_ENTER)
            assertEquals("Lou", submitted)
        } finally {
            controller.pause().stop().destroy()
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
        }
    }
}
