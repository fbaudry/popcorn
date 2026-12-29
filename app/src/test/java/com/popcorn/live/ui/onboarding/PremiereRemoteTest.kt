package com.popcorn.live.ui.onboarding

import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.test.platform.app.InstrumentationRegistry
import com.popcorn.live.ui.theme.PopcornTheme
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35], qualifiers = "w1280dp-h720dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PremiereRemoteTest {
    @Test fun onlyTheForegroundPageAndDialogAcceptRemoteInput() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            ShadowChoreographer.setPaused(true)
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
            val activity = controller.get()
            val ready = mutableStateOf(false)
            val flow = PremiereFlow(Premiere(name = "Lou"))
            var saves = 0
            var exits = 0
            activity.setContent {
                PopcornTheme {
                    // A focusable home is already present while the startup animation is finishing.
                    Box(Modifier.fillMaxSize().focusable())
                    val page = PremierePage(flow.step, flow.route, flow.draft)
                    PremiereScreen(flow, page, ready = ready.value, onSave = { saves++ }, onExit = { exits++ })
                }
            }
            val main = Shadows.shadowOf(Looper.getMainLooper())
            fun advance(ms: Int) {
                repeat(ms / 16) { main.idleFor(Duration.ofMillis(16)) }
                // Attach newly composed rows before dispatching the next key.
                val root = activity.window.decorView
                val bitmap = android.graphics.Bitmap.createBitmap(root.width, root.height, android.graphics.Bitmap.Config.ARGB_8888)
                root.draw(android.graphics.Canvas(bitmap))
                bitmap.recycle()
                repeat(6) { main.idleFor(Duration.ofMillis(16)) }
            }
            controller.windowFocusChanged(true)
            // API 28 needs the decor callback too, as in LiveRemoteTest and CatalogPagesTest.
            activity.window.decorView.dispatchWindowFocusChanged(true)
            advance(460)
            assertTrue("Onboarding window did not gain focus", activity.hasWindowFocus())
            ready.value = true
            advance(470)
            fun press(code: Int) {
                assertTrue("Key not handled on ${flow.step} / ${flow.focus}",
                    activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code)))
                activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
                advance(310)
            }
            val ok = KeyEvent.KEYCODE_DPAD_CENTER
            press(ok)
            assertEquals("profile", flow.step)
            assertEquals("theme:0", flow.focus)
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            assertEquals("theme:1", flow.focus)
            press(ok)
            assertEquals(1, flow.draft.theme)
            press(KeyEvent.KEYCODE_DPAD_UP)
            assertEquals("name", flow.focus)
            press(ok)
            assertEquals("name", flow.modal)
            activity.onBackPressedDispatcher.onBackPressed()
            advance(100)
            assertTrue(flow.modal.isEmpty())
            assertEquals("name", flow.focus)
            activity.onBackPressedDispatcher.onBackPressed()
            advance(310)
            assertEquals("intro", flow.step)
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            press(ok)
            assertEquals("later", flow.modal)
            press(ok)
            advance(500)
            assertEquals(1, saves)
            assertEquals(1, exits)
        } finally {
            ShadowChoreographer.setPaused(false)
            controller.windowFocusChanged(false)
            controller.pause().stop().destroy()
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(450))
        }
    }
}
