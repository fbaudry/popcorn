package com.popcorn.live.ui.home

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.KeyEvent
import android.view.KeyEvent.KEYCODE_DPAD_CENTER
import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_DPAD_UP
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.core.view.allViews
import androidx.test.platform.app.InstrumentationRegistry
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgramme
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.components.CatalogSearchAction
import com.popcorn.live.ui.components.LocalCatalogSearch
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
@Config(sdk = [28, 35], qualifiers = "w960dp-h540dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeRemoteTest {
    @Test
    fun remoteRevealsTicketOpensGuideBrowsesRailsAndReturnsToDirect() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        val channels = (1..4).map { LiveChannel(it, "Station $it", "1", null, "live", null, it) }
        val movies = (1..12).map {
            HomeCard.Title(MediaItem(it, MediaKind.Movies, "Titre $it", "1", null, null, "Comédie", null, null, null, it))
        }
        val events = mutableListOf<String>()
        val premiere = mutableStateOf(false)
        val guide = mutableStateOf<LiveProgrammeGuide?>(null)
        val lookups = mutableListOf<Int>()
        val search = CatalogSearchAction(FocusRequester(), false, {}) { events += "search" }
        fun settle() = looper.idleFor(Duration.ofMillis(380))
        // Robolectric attaches newly measured rows on the first draw after each transition.
        fun draw() {
            val root = activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            bitmap.recycle()
            settle()
        }
        fun holdUp() {
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KEYCODE_DPAD_UP))
            looper.idleFor(Duration.ofMillis(750))
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KEYCODE_DPAD_UP))
            settle()
        }
        fun press(vararg codes: Int) {
            for (code in codes) {
                activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
                activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
                settle()
            }
        }
        try {
            activity.setContent {
                PopcornTheme {
                    CompositionLocalProvider(LocalCatalogSearch provides search) {
                        HomeScreen(
                            startup = null, resumes = emptyList(), featured = null, channels = channels,
                            sourcesByStreamId = emptyMap(), guideFor = { guide.value?.takeIf { programme -> programme.streamId == it } }, now = 0L,
                            visible = !premiere.value, premiereOpen = premiere.value, media = HomeMedia(movies), visit = 0, videoReady = false,
                            onOpenGuide = { events += "guide" }, onSectionSelected = { events += it.name },
                            onOpenSettings = { events += "settings" }, onPlayChannel = { events += "live${it.streamId}" },
                            onResume = {}, onDetails = { events += "film${it.id}" },
                            onOpinion = { events += "opinion${it.id}" },
                            onShelfSearch = { events += "shelf/${it.title}" },
                            loadTicketRuntime = { item -> lookups += item.id; 89 * MINUTE_MS },
                        )
                    }
                }
            }
            controller.windowFocusChanged(true)
            settle()
            assertEquals(emptyList<Int>(), lookups)
            // The first programme can arrive after focus has landed on the live tile.
            guide.value = LiveProgrammeGuide(1, listOf(LiveProgramme("1", "Émission en cours", null, 0, 60_000)))
            settle()
            val root = activity.window.decorView.allViews.filterIsInstance<RootForTest>().single()
            assertTrue(root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true).any { node ->
                SemanticsProperties.Text in node.config &&
                    node.config[SemanticsProperties.Text].any { it.text == "Émission en cours" }
            })
            // Closing the wizard must land on the live tile even when a heading held focus.
            press(KEYCODE_DPAD_UP, KEYCODE_DPAD_LEFT)
            premiere.value = true
            settle()
            premiere.value = false
            settle()
            press(KEYCODE_DPAD_CENTER, KEYCODE_DPAD_LEFT)
            assertEquals(emptyList<Int>(), lookups)
            press(KEYCODE_DPAD_CENTER)
            assertEquals(listOf(1), lookups)
            assertEquals(listOf("live1"), events)
            val down = android.os.SystemClock.uptimeMillis()
            activity.dispatchKeyEvent(KeyEvent(down, down, KeyEvent.ACTION_DOWN, KEYCODE_DPAD_CENTER, 0))
            activity.dispatchKeyEvent(KeyEvent(down, down + 5, KeyEvent.ACTION_DOWN, KEYCODE_DPAD_CENTER,
                1, 0, -1, 0, KeyEvent.FLAG_LONG_PRESS))
            activity.dispatchKeyEvent(KeyEvent(down, down + 10, KeyEvent.ACTION_UP, KEYCODE_DPAD_CENTER, 0))
            settle()
            assertEquals(listOf("live1", "opinion1"), events)
            events.removeAt(events.lastIndex)
            press(KEYCODE_DPAD_CENTER, KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_DOWN, KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_CENTER)
            assertEquals(listOf("live1", "film1", "live2"), events)
            press(KEYCODE_DPAD_DOWN, KEYCODE_DPAD_UP, KEYCODE_DPAD_UP, KEYCODE_DPAD_UP, KEYCODE_DPAD_CENTER)
            assertEquals(listOf("guide", "search"), events.takeLast(2))
            press(KEYCODE_DPAD_DOWN, KEYCODE_DPAD_RIGHT)
            holdUp()
            assertEquals(2, events.count { it == "search" })
            press(KEYCODE_DPAD_CENTER)
            draw()
            holdUp()
            assertEquals("shelf/À l’affiche", events.last())
            press(KEYCODE_DPAD_DOWN)
            draw()
            holdUp()
            assertEquals("shelf/Films à découvrir", events.last())
            assertEquals(2, events.count { it.startsWith("shelf/") })
            press(KEYCODE_DPAD_CENTER)
            assertEquals("film1", events.last())
            repeat(8) { press(KEYCODE_DPAD_RIGHT) }
            press(KEYCODE_DPAD_CENTER)
            assertEquals("Movies", events.last())
            activity.onBackPressedDispatcher.onBackPressed()
            settle()
            draw()
            press(KEYCODE_DPAD_DOWN, KEYCODE_DPAD_CENTER)
            assertEquals("film5", events.last())
            // The previous shelf and its trailing tile are restored, independently from the first shelf.
            press(KEYCODE_DPAD_UP, KEYCODE_DPAD_CENTER)
            draw()
            holdUp()
            assertEquals("shelf/Films à découvrir", events.last())
            press(KEYCODE_DPAD_CENTER)
            assertEquals("Movies", events.last())
            press(KEYCODE_DPAD_UP, KEYCODE_DPAD_CENTER)
            assertEquals("film1", events.last())
            activity.onBackPressedDispatcher.onBackPressed()
            settle()
            activity.onBackPressedDispatcher.onBackPressed()
            settle()
            assertEquals("live1", events.last())
            // The inline mood picker stays in the left column. Back restores its launcher.
            press(KEYCODE_DPAD_LEFT, KEYCODE_DPAD_LEFT, KEYCODE_DPAD_DOWN, KEYCODE_DPAD_DOWN)
            press(KEYCODE_DPAD_CENTER)
            settle()
            activity.onBackPressedDispatcher.onBackPressed()
            settle()
            press(KEYCODE_DPAD_CENTER, KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_CENTER)
            draw()
            press(KEYCODE_DPAD_CENTER, KEYCODE_DPAD_CENTER)
            assertEquals("film1", events.last())
            assertEquals(listOf(1), lookups)
            press(KEYCODE_DPAD_DOWN, KEYCODE_DPAD_DOWN)
            draw()
            holdUp()
            assertEquals("shelf/Rire maintenant", events.last())
            press(KEYCODE_DPAD_DOWN, KEYCODE_DPAD_CENTER, KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_CENTER)
            activity.onBackPressedDispatcher.onBackPressed()
            settle()
            press(KEYCODE_DPAD_CENTER, KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_CENTER)
            draw()
            press(KEYCODE_DPAD_CENTER)
            assertEquals("film1", events.last())
            press(KEYCODE_DPAD_DOWN)
            holdUp()
            assertEquals("shelf/Des films en 90 min maxi", events.last())
        } finally {
            controller.windowFocusChanged(false)
            controller.pause().stop().destroy()
            settle()
        }
    }
}
