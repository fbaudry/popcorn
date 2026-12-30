package com.popcorn.live.ui.home

import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.unit.Density
import androidx.core.view.allViews
import androidx.core.view.drawToBitmap
import androidx.test.platform.app.InstrumentationRegistry
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35], qualifiers = "w1920dp-h1080dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShelfFocusTest {
    @Test
    fun onlyTheSelectedRowMayReceiveFocusAsTheHorizontalWindowMoves() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        fun settle() = looper.idleFor(Duration.ofMillis(510))
        val media = (1..12).map {
            HomeCard.Title(MediaItem(it, MediaKind.Movies, "Titre $it", "1", null, null, null, null, null, null, it))
        }
        val shelves = homeShelves(false, HomeMedia(media), emptyList(), Mood.Any, null).take(2)
        val places = HomePlaces()
        val travel = HomeTravel(mutableFloatStateOf(1f))
        val opened = mutableListOf<HomeCard>()
        fun press(code: Int) {
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
            settle()
        }
        try {
            activity.setContent {
                PopcornTheme {
                    CompositionLocalProvider(LocalDensity provides Density(1.5f)) {
                        Box {
                            HomeShelves(shelves, places, true, travel, {}, { _, card -> opened += card })
                        }
                    }
                }
            }
            controller.windowFocusChanged(true)
            settle()
            val root = activity.window.decorView.allViews.filterIsInstance<RootForTest>().single()
            fun buttons() = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
                .filter { SemanticsActions.OnClick in it.config }
            fun focusedRow() = buttons().single {
                SemanticsProperties.Focused in it.config && it.config[SemanticsProperties.Focused]
            }.boundsInRoot.center.y
            val top = focusedRow()
            repeat(6) { press(KeyEvent.KEYCODE_DPAD_RIGHT) }
            activity.window.decorView.drawToBitmap().recycle()
            settle()
            // Simulate native focus restoration when an outgoing card is detached.
            val below = buttons().first { it.boundsInRoot.center.y > top + 100f }
            if (SemanticsActions.RequestFocus in below.config) {
                below.config[SemanticsActions.RequestFocus].action?.invoke()
            }
            settle()
            assertEquals(0, places.row(shelves))
            assertEquals(top, focusedRow(), .5f)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(media[6], opened.single())

            press(KeyEvent.KEYCODE_DPAD_DOWN)
            assertTrue(focusedRow() > top + 100f)
            press(KeyEvent.KEYCODE_DPAD_UP)
            assertEquals(top, focusedRow(), .5f)
            repeat(6) { press(KeyEvent.KEYCODE_DPAD_LEFT) }
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(media.first(), opened.last())
        } finally {
            controller.windowFocusChanged(false)
            controller.pause().stop().destroy()
            settle()
        }
    }
}
