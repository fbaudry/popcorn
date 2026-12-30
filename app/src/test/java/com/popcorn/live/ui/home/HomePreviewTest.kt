package com.popcorn.live.ui.home

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.ui.theme.PopcornTheme
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35], qualifiers = "w960dp-h540dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomePreviewTest {
    @Test
    fun hiddenPreviewDoesNotInvalidateCatalogDuringTravelOrRestartBehindRows() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        fun advance(ms: Int) = repeat(ms / 16) { looper.idleFor(Duration.ofMillis(16)) }
        val bounds = Rect(10f, 20f, 300f, 210f)
        val window = mutableStateOf<Rect?>(bounds)
        val ready = mutableStateOf<Int?>(1)
        val frames = mutableListOf<Rect?>()
        val holds = mutableListOf<CompletableDeferred<Unit>>()
        // The Compose delay clock is independent of Robolectric's main looper.
        val hold: suspend () -> Unit = { CompletableDeferred<Unit>().also(holds::add).await() }
        try {
            controller.get().setContent {
                val frame = rememberHomePreviewFrame(window, 1, ready.value, atHome = true, inCollection = false, awaitRelease = hold)
                SideEffect { frames.add(frame) }
            }
            advance(180)
            assertEquals(bounds, frames.last())
            val before = frames.size
            window.value = null
            advance(600)
            assertEquals(before, frames.size)
            // A quick return cancels the pending release without touching the parent.
            window.value = bounds
            advance(100)
            holds.single().complete(Unit)
            advance(100)
            assertEquals(before, frames.size)
            window.value = null
            advance(540)
            assertEquals(before, frames.size)
            assertEquals(2, holds.size)
            holds.last().complete(Unit)
            advance(100)
            assertNull(frames.last())

            window.value = bounds
            ready.value = 2
            advance(150)
            assertEquals(bounds, frames.last())
            window.value = null
            advance(100)
            assertNull(frames.last())
        } finally {
            controller.pause().stop().destroy()
            advance(100)
        }
    }

    @Test
    fun readyVideoStaysMaskedUntilTheTileReturnsEvenAfterAQuickReversal() = checkReturn(animated = true)

    @Test
    fun disabledAnimationsRevealTheReadyVideoWithoutWaiting() = checkReturn(animated = false)

    private fun checkReturn(animated: Boolean) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.setInTouchMode(false)
        Settings.Global.putFloat(
            instrumentation.targetContext.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE,
            if (animated) 1f else 0f,
        )
        var reduced = false
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        fun advance(ms: Int) = repeat(ms / 16) { looper.idleFor(Duration.ofMillis(16)) }
        fun press(key: Int) {
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        }
        var window: Rect? = null
        try {
            activity.setContent {
                PopcornTheme {
                    reduced = reducedHomeMotion()
                    // A solid colour stands in for the retained video behind the mosaic.
                    Box(Modifier.fillMaxSize().background(Color.Magenta)) {
                        HomeScreen(
                            startup = null, resumes = emptyList(), featured = null,
                            channels = listOf(LiveChannel(1, "Station", "1", null, "live", null, 1)),
                            sourcesByStreamId = emptyMap(), guideFor = { null }, now = 0L,
                            visible = true, media = HomeMedia(), visit = 0, videoReady = true,
                            onOpenGuide = {}, onSectionSelected = {}, onOpenSettings = {},
                            onPlayChannel = {}, onResume = {}, onDetails = {}, onPreviewBounds = { window = it },
                        )
                    }
                }
            }
            controller.windowFocusChanged(true)
            advance(400)
            assertEquals(!animated, reduced)
            val bounds = requireNotNull(window)
            val root = activity.findViewById<android.view.View>(android.R.id.content)
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            fun assertVideo(visible: Boolean) {
                root.draw(Canvas(bitmap))
                val pixel = Color(bitmap.getPixel(bounds.center.x.toInt(), bounds.center.y.toInt()))
                assertEquals("centre $pixel", visible, pixel.red > .5f && pixel.blue > .5f && pixel.green < .2f)
            }
            assertVideo(true)
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            advance(400)
            // Advance one vsync at a time so Robolectric cannot finish the slide before the first sample.
            ShadowChoreographer.setPaused(true)
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
            for (outward in listOf(656, 240)) {
                press(KeyEvent.KEYCODE_DPAD_DOWN)
                advance(outward)
                assertVideo(false)
                assertNull("outward=$outward", window)
                activity.onBackPressedDispatcher.onBackPressed()
                advance(64)
                assertVideo(!animated)
                assertEquals(bounds, window)
                if (animated) {
                    advance(96)
                    assertVideo(false)
                }
                advance(768)
                assertVideo(true)
            }
            bitmap.recycle()
        } finally {
            ShadowChoreographer.setPaused(false)
            controller.pause().stop().destroy()
            advance(400)
        }
    }
}
