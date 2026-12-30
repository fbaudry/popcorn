package com.popcorn.live.ui.onboarding

import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.platform.ComposeView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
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
    private val ok = KeyEvent.KEYCODE_DPAD_CENTER
    private val down = KeyEvent.KEYCODE_DPAD_DOWN
    private val left = KeyEvent.KEYCODE_DPAD_LEFT
    private val right = KeyEvent.KEYCODE_DPAD_RIGHT

    @Test fun onlyTheForegroundPageAndDialogAcceptRemoteInput() {
        val flow = PremiereFlow(Premiere(name = "Lou"))
        var saves = 0
        var exits = 0
        withRemote(flow, onSave = { saves++ }, onExit = { exits++ }) { press, back ->
            press(ok)
            assertEquals("profile", flow.step)
            assertEquals("theme:0", flow.focus)
            press(right)
            assertEquals("theme:1", flow.focus)
            press(ok)
            assertEquals(1, flow.draft.theme)
            press(KeyEvent.KEYCODE_DPAD_UP)
            assertEquals("name", flow.focus)
            press(ok)
            assertEquals("name", flow.modal)
            back()
            assertTrue(flow.modal.isEmpty())
            assertEquals("name", flow.focus)
            back()
            assertEquals("intro", flow.step)
            press(right)
            press(ok)
            assertEquals("later", flow.modal)
            press(ok)
        }
        assertEquals(1, saves)
        assertEquals(1, exits)
    }

    @Test fun newViewerCanChooseMysteryAndSwitchBackToPostersFromTheTicket() {
        val session = PremiereSession(null) {}
        session.open(null)
        val flow = checkNotNull(session.flow)
        repeat(flow.route.indexOf("pace")) { flow.action("next", emptyList()) { error("Unexpected exit") } }
        val initial = flow.draft
        withRemote(flow) { press, back ->
            repeat(3) { press(down) }
            press(ok)
            assertEquals("display", flow.step)
            assertEquals("posters", flow.focus)
            press(right)
            assertEquals("mystery", flow.focus)
            assertEquals(false, flow.draft.mysteryEnabled)
            press(ok)
            assertEquals(initial.copy(mysteryEnabled = true), flow.draft)
            press(down)
            press(ok)
            assertEquals("ticket", flow.step)
            back()
            assertEquals("display", flow.step)
            assertEquals("mystery", flow.focus)
            press(left)
            press(down)
            press(left)
            assertEquals("skip", flow.focus)
            press(ok)
            assertEquals("ticket", flow.step)
            assertTrue(flow.draft.mysteryEnabled)
            press(left)
            press(ok)
            assertEquals("review", flow.modal)
            repeat(3) { press(down) }
            press(right)
            assertEquals("edit:display", flow.focus)
            press(ok)
            assertEquals("mystery", flow.focus)
            press(left)
            press(ok)
            press(down)
            press(ok)
            assertEquals("ticket", flow.step)
            assertEquals(initial, flow.draft)
        }
    }

    @Test fun longestUniverseMenuLetsExistingViewersChoosePostersAndSave() {
        var stored = """{"name":"Lou","completed":true,"interests":["Cinéma","Sport"]}"""
        val session = PremiereSession(stored) { stored = it }
        session.open(null, review = true)
        val flow = checkNotNull(session.flow)
        withRemote(flow, onSave = session::save) { press, _ ->
            repeat(4) { press(down) }
            assertEquals("edit:display", flow.focus)
            press(ok)
            assertEquals("mystery", flow.focus)
            press(left)
            press(ok)
            press(down)
            press(ok)
            assertEquals("universe", flow.modal)
            assertEquals("edit:display", flow.focus)
            repeat(2) { press(down) }
            assertEquals("direct", flow.focus)
            press(ok)
        }
        assertEquals(false, decodePremiere(stored)?.mysteryEnabled)
    }

    private fun withRemote(
        flow: PremiereFlow,
        onSave: (Premiere) -> Unit = {},
        onExit: () -> Unit = {},
        interact: (press: (Int) -> Unit, back: () -> Unit) -> Unit,
    ) {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        // The frame clock belongs to this scene, independent of other Robolectric windows.
        val frames = BroadcastFrameClock()
        val scope = CoroutineScope(Dispatchers.Main.immediate + frames)
        val recomposer = Recomposer(scope.coroutineContext)
        try {
            ShadowChoreographer.setPaused(true)
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
            val activity = controller.get()
            val ready = mutableStateOf(false)
            val home = FocusRequester()
            var focusOnHome = false
            scope.launch { recomposer.runRecomposeAndApplyChanges() }
            val host = ComposeView(activity)
            host.setParentCompositionContext(recomposer)
            activity.setContentView(host)
            host.setContent {
                PopcornTheme {
                    // A focusable home is already present while the startup animation is finishing.
                    Box(Modifier.fillMaxSize().focusRequester(home).onFocusChanged { focusOnHome = it.isFocused }.focusable())
                    val page = PremierePage(flow.step, flow.route, flow.draft, flow.editing)
                    PremiereScreen(flow, page, ready = ready.value, onSave = onSave, onExit = onExit)
                }
            }
            val main = Shadows.shadowOf(Looper.getMainLooper())
            var frame = 0L
            fun advance(ms: Int) {
                repeat(ms / 16) {
                    Snapshot.sendApplyNotifications()
                    frame += 16_000_000L
                    frames.sendFrame(frame)
                    main.idleFor(Duration.ofMillis(16))
                }
                // Attach newly composed rows before dispatching the next key.
                val root = activity.window.decorView
                val bitmap = android.graphics.Bitmap.createBitmap(root.width, root.height, android.graphics.Bitmap.Config.ARGB_8888)
                root.draw(android.graphics.Canvas(bitmap))
                bitmap.recycle()
                repeat(6) { main.idleFor(Duration.ofMillis(16)) }
            }
            // Attach AndroidComposeView before dispatching the decor callback. On API 28 the
            // Activity can have focus before its content is attached to the window.
            advance(160)
            controller.windowFocusChanged(true)
            activity.window.decorView.dispatchWindowFocusChanged(true)
            advance(300)
            assertTrue("Onboarding window did not gain focus", activity.hasWindowFocus())
            assertTrue("Home should be focusable on TV", home.requestFocus())
            advance(100)
            assertTrue("The background home must own focus during startup", focusOnHome)
            ready.value = true
            advance(470)
            assertTrue("The wizard must take focus from home", !focusOnHome)
            fun press(code: Int) {
                assertTrue("Key not handled on ${flow.step} / ${flow.focus}, window=${activity.hasWindowFocus()}, home=$focusOnHome",
                    activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code)))
                activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
                advance(310)
            }
            interact(::press) {
                activity.onBackPressedDispatcher.onBackPressed()
                advance(310)
            }
            advance(500)
        } finally {
            recomposer.cancel()
            scope.cancel()
            ShadowChoreographer.setPaused(false)
            controller.windowFocusChanged(false)
            controller.pause().stop().destroy()
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(450))
        }
    }
}
