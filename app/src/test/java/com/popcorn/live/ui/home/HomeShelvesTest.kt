package com.popcorn.live.ui.home

import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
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
class HomeShelvesTest {
    @Test
    fun openingDuringPreparationRestoresTheLastCardAndPreservesRowGeometry() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        fun settle() = looper.idleFor(Duration.ofMillis(510))
        val media = (1..12).map {
            HomeCard.Title(MediaItem(it, MediaKind.Movies, "Titre $it", "1", null, null, null, null, null, null, it))
        }
        val shelves = homeShelves(false, HomeMedia(media), emptyList(), Mood.Any, null).take(2)
        val places = HomePlaces().apply { select(shelves.last(), 8) }
        val visible = mutableStateOf(false)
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
                            HomeShelves(shelves, places, visible.value, travel, {}, { _, card -> opened += card }, rowLimit = 1)
                        }
                    }
                }
            }
            controller.windowFocusChanged(true)
            settle()
            val root = activity.window.decorView.allViews.filterIsInstance<RootForTest>().single()
            fun buttons() = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
                .filter { SemanticsActions.OnClick in it.config }
            fun focused() = buttons().single { it.config[SemanticsProperties.Focused] }.boundsInRoot
            assertEquals(5, buttons().size)
            assertTrue(buttons().none { it.config[SemanticsProperties.Focused] })

            // Enter before the second row has been prepared, with its trailing shortcut selected.
            visible.value = true
            settle()
            val last = focused()
            assertTrue(last.width > 263.04f * 1.5f)
            assertEquals(10, buttons().size)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(shelves.last().cards.last(), opened.single())

            repeat(4) { press(KeyEvent.KEYCODE_DPAD_LEFT) }
            // Robolectric places the newly attached poster on the first draw.
            activity.window.decorView.drawToBitmap().recycle()
            settle()
            val first = focused()
            assertEquals(4, places.position(shelves.last()).left)
            assertEquals(last.center.y, first.center.y, .5f)
            // At 1920 px, Row rounds each card to 395 px and each gap to 26 px.
            // Scrolling still translates by the original unrounded 420.48 px per step.
            assertEquals(1546.62f, last.center.x, .5f)
            assertEquals(283.1f, first.center.x, .5f)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(media[4], opened.last())
        } finally {
            controller.windowFocusChanged(false)
            controller.pause().stop().destroy()
            settle()
        }
    }
}
