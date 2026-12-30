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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.core.view.allViews
import androidx.core.view.drawToBitmap
import androidx.test.platform.app.InstrumentationRegistry
import coil3.ColorImage
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgramme
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.components.CatalogSearchAction
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.theme.PopcornTheme
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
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
    @get:Rule internal val testImages = HomeTestImages()

    @Test
    fun galleryKeepsTheWholePosterNamedAndTheDownCueBesideTheFocusedTitle() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        val requests = mutableListOf<String>()
        testImages.artwork = { url ->
            if (url != null) requests.add(url)
            ColorImage(0xFF225588.toInt(), 200, 300)
        }
        val movies = (1..10).map {
            HomeCard.Title(MediaItem(it, MediaKind.Movies, "Le voyage $it " + "dans la montagne ".repeat(5).trim(),
                "1", "https://example.test/$it.jpg", null, "Aventure", null, "2026", null, it))
        }
        val opened = mutableListOf<String>()
        fun settle() = looper.idleFor(Duration.ofMillis(610))
        fun press(key: Int) {
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
            settle()
        }
        try {
            activity.setContent {
                PopcornTheme {
                    HomeScreen(
                        startup = null, resumes = emptyList(), featured = null, channels = emptyList(),
                        sourcesByStreamId = emptyMap(), guideFor = { null }, now = 0L,
                        visible = true, media = HomeMedia(movies), visit = 2, videoReady = false,
                        onOpenGuide = {}, onSectionSelected = {}, onOpenSettings = {},
                        onPlayChannel = {}, onResume = {}, onDetails = { opened += it.name },
                    )
                }
            }
            controller.windowFocusChanged(true)
            settle()
            val root = activity.window.decorView.allViews.filterIsInstance<RootForTest>().single()
            val caption = "Film · Aventure · 2026"
            fun checkSelection() {
                val focus = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true).single {
                    SemanticsProperties.Focused in it.config && it.config[SemanticsProperties.Focused]
                }
                assertTrue(SemanticsProperties.Text !in focus.config)
                val description = focus.config[SemanticsProperties.ContentDescription].single()
                assertTrue(description.endsWith(", $caption"))
                val title = description.removeSuffix(", $caption")
                // The newly mounted preview is placed on first draw in Robolectric.
                activity.window.decorView.drawToBitmap().recycle()
                settle()
                val labels = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false).filter {
                    SemanticsProperties.Text in it.config && it.boundsInRoot.center.y in 405f..440f
                }.associate { it.config[SemanticsProperties.Text].first().text to it.boundsInRoot }
                val cue = labels.entries.single { it.key.startsWith("↓  Explorer") }.value
                assertTrue(labels.getValue(title).right < labels.getValue(caption).left)
                assertTrue(labels.getValue(caption).right < cue.left && cue.right <= 960f)
                press(KEYCODE_DPAD_CENTER)
                assertEquals(title, opened.last())
            }
            press(KEYCODE_DPAD_RIGHT)
            checkSelection()
            // Let the background shelf preparation finish before counting focus-only requests.
            settle()
            val before = requests.toList()
            assertTrue(before.isNotEmpty())
            for (key in listOf(KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_DOWN, KEYCODE_DPAD_LEFT)) {
                press(key)
                checkSelection()
            }
            assertEquals(4, opened.distinct().size)
            assertEquals(before, requests)
        } finally {
            controller.windowFocusChanged(false)
            controller.pause().stop().destroy()
            settle()
        }
    }

    @Test
    fun lateImageFailuresPreserveDirectFocusMysteryAndUnfilteredShelves() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        val logo = CompletableDeferred<Boolean>()
        val ticket = CompletableDeferred<Boolean>()
        val poster = CompletableDeferred<Boolean>()
        val previous = CompletableDeferred<Boolean>()
        testImages.fail = { url ->
            when (url.substringAfterLast('/')) {
                "station.png" -> logo.await()
                "2.jpg" -> ticket.await()
                "4.jpg" -> poster.await()
                "5.jpg" -> previous.await()
                else -> false
            }
        }
        val channels = listOf(
            LiveChannel(1, "Direct", "1", null, "live", null, 1),
            LiveChannel(2, "Autre", "1", "https://example.test/station.png", "live", null, 2),
        )
        val movies = (1..7).map {
            val image = if (it == 1) null else "https://example.test/$it.jpg"
            HomeCard.Title(MediaItem(it, MediaKind.Movies, "Titre $it", "1", image, null, null, null, null, null, it))
        }
        val media = mutableStateOf(HomeMedia(movies.take(4)))
        val events = mutableListOf<String>()
        var bounds: Rect? = null
        fun settle() = looper.idleFor(Duration.ofMillis(610))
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
                    HomeScreen(
                        startup = null, resumes = emptyList(), featured = null, channels = channels,
                        sourcesByStreamId = emptyMap(), guideFor = { null }, now = 0L,
                        visible = true, media = media.value, visit = 0, videoReady = true,
                        onOpenGuide = { events += "guide" }, onSectionSelected = {}, onOpenSettings = {},
                        onPlayChannel = { events += "live${it.streamId}" }, onResume = {},
                        onDetails = { events += "film${it.id}" }, onPreviewBounds = { bounds = it },
                    )
                }
            }
            controller.windowFocusChanged(true)
            settle()
            val initial = checkNotNull(bounds)
            press(KEYCODE_DPAD_DOWN, KEYCODE_DPAD_CENTER)
            assertEquals(listOf("live2"), events)
            logo.complete(true)
            settle()
            assertTrue(checkNotNull(bounds).bottom > initial.bottom)
            press(KEYCODE_DPAD_CENTER, KEYCODE_DPAD_DOWN)
            assertEquals(listOf("live2", "live1", "guide"), events)
            press(KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_DOWN)
            poster.complete(true)
            settle()
            press(KEYCODE_DPAD_CENTER)
            assertEquals("film3", events.last())
            press(KEYCODE_DPAD_LEFT, KEYCODE_DPAD_LEFT, KEYCODE_DPAD_CENTER)
            ticket.complete(true)
            settle()
            // A replacement mystery stays hidden until the viewer explicitly reveals it.
            press(KEYCODE_DPAD_CENTER)
            assertEquals(4, events.size)
            press(KEYCODE_DPAD_CENTER)
            assertEquals(listOf("film3", "film3"), events.takeLast(2))
            press(KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_CENTER)
            assertEquals(6, events.size)
            assertEquals("film3", events.last())
            press(KEYCODE_DPAD_DOWN)
            val root = activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            bitmap.recycle()
            settle()
            press(KEYCODE_DPAD_CENTER, KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_CENTER)
            assertEquals(listOf("film1", "film2"), events.takeLast(2))
            activity.onBackPressedDispatcher.onBackPressed()
            settle()
            press(KEYCODE_DPAD_LEFT, KEYCODE_DPAD_CENTER)
            assertEquals("live1", events.last())

            // Losing an earlier poster must not replace a different, already revealed ticket.
            media.value = HomeMedia(movies.drop(4))
            settle()
            press(KEYCODE_DPAD_LEFT, KEYCODE_DPAD_DOWN, KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_CENTER)
            press(KEYCODE_DPAD_CENTER)
            previous.complete(true)
            settle()
            press(KEYCODE_DPAD_CENTER)
            assertEquals("film6", events.last())
        } finally {
            controller.windowFocusChanged(false)
            controller.pause().stop().destroy()
            settle()
        }
    }

    @Test
    fun remoteRevealsTicketOpensGuideBrowsesRailsAndReturnsToDirect() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        val channels = (1..4).map { LiveChannel(it, "Station $it", "1", "https://example.test/$it.png", "live", null, it) }
        val movies = (1..12).map {
            HomeCard.Title(MediaItem(it, MediaKind.Movies, "Titre $it", "1", "https://example.test/$it.jpg", null, "Comédie", null, null, null, it))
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

    @Test
    fun posterModeOpensDetailsAndDiscoveryShelvesWithoutRevealingATicket() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        val mystery = mutableStateOf(false)
        val movies = (1..12).map {
            HomeCard.Title(MediaItem(it, MediaKind.Movies, "Titre $it", "1", "https://example.test/$it.jpg",
                null, "Comédie", null, null, null, it))
        }
        val media = mutableStateOf(HomeMedia(movies))
        val opened = mutableListOf<Int>()
        val searches = mutableListOf<HomeShelf>()
        val search = CatalogSearchAction(FocusRequester(), false, {}) {}
        fun settle() = looper.idleFor(Duration.ofMillis(520))
        fun press(key: Int, hold: Boolean = false) {
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            if (hold) looper.idleFor(Duration.ofMillis(800))
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
            settle()
        }
        try {
            activity.setContent {
                PopcornTheme {
                    CompositionLocalProvider(LocalCatalogSearch provides search) {
                        HomeScreen(
                            startup = null, resumes = emptyList(), featured = null, channels = emptyList(),
                            sourcesByStreamId = emptyMap(), guideFor = { null }, now = 0L,
                            visible = true, media = media.value, visit = 0, videoReady = false,
                            mysteryEnabled = mystery.value, onOpenGuide = {}, onSectionSelected = {},
                            onOpenSettings = {}, onPlayChannel = {}, onResume = {},
                            onDetails = { opened += it.id }, onShelfSearch = { searches += it },
                            loadTicketRuntime = { check(mystery.value); 90 * MINUTE_MS },
                        )
                    }
                }
            }
            controller.windowFocusChanged(true)
            settle()
            press(KEYCODE_DPAD_LEFT)
            press(KEYCODE_DPAD_CENTER)
            assertTrue(opened.single() in 3..12) // 1 and 2 are already visible in Cinema.
            repeat(2) { press(KEYCODE_DPAD_DOWN) }
            press(KEYCODE_DPAD_UP, hold = true)
            assertTrue(searches.single().discover)
            activity.onBackPressedDispatcher.onBackPressed()
            settle()
            press(KEYCODE_DPAD_CENTER)
            assertEquals(2, opened.size)

            // Switching preferences must replace the poster focus with an actual ticket.
            mystery.value = true
            settle()
            press(KEYCODE_DPAD_CENTER)
            assertEquals(2, opened.size)
            press(KEYCODE_DPAD_CENTER)
            assertEquals(1, opened.last())

            // An empty discovery column stays reachable without inventing a title.
            mystery.value = false
            media.value = HomeMedia()
            settle()
            press(KEYCODE_DPAD_CENTER)
            press(KEYCODE_DPAD_UP, hold = true)
            assertEquals(2, searches.size)
            assertTrue(searches.last().discover)
        } finally {
            controller.windowFocusChanged(false)
            controller.pause().stop().destroy()
            settle()
        }
    }
}
