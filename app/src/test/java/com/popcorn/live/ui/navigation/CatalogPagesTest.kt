package com.popcorn.live.ui.navigation

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.test.platform.app.InstrumentationRegistry
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.config.LivePreviewMode
import com.popcorn.live.ui.home.HomeMedia
import com.popcorn.live.ui.home.HomeScreen
import com.popcorn.live.ui.home.HomeTestImages
import com.popcorn.live.ui.home.HomeTravel
import com.popcorn.live.ui.live.LiveScreen
import com.popcorn.live.ui.live.LiveUiState
import com.popcorn.live.ui.theme.PopcornTheme
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h720dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CatalogPagesTest {
    @get:Rule internal val testImages = HomeTestImages()

    @Test
    fun preparedLivePageLeavesHomeInteractiveAndGridAcceptsTheFirstArrow() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        val tab = FocusRequester()
        val state = LiveUiState(visibleChannels = (1..12).map { id ->
            LiveChannel(id, "Chaîne $id", "1", null, "live", null, id)
        })
        var selected by mutableStateOf(AppSection.Home)
        var preparing by mutableStateOf(true)
        val opened = mutableListOf<Int>()
        val previews = mutableListOf<Int>()
        val windows = mutableListOf<List<Int>>()
        fun press(key: Int) {
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
            looper.idleFor(Duration.ofMillis(200))
        }
        try {
            activity.setContent {
                PopcornTheme {
                    CatalogPages(selected, rememberSaveableStateHolder(), prepareLive = preparing) { page, active ->
                        if (page == AppSection.Home) {
                            TvTab("TV", false, { selected = AppSection.Live }, Modifier.focusRequester(tab))
                            LaunchedEffect(active) { if (active) tab.requestFocus() }
                        } else if (page == AppSection.Live) {
                            LiveScreen(
                                state, emptyList(), visible = active, selectedSection = page,
                                onSectionSelected = {}, onOpenSettings = {}, onMenuItemSelected = {},
                                onSearchChanged = {}, onSearchEverywhere = {}, onRefresh = {},
                                onChannelSelected = { opened += it.streamId },
                                onPreviewRequestChanged = { if (it != null) previews += it.streamId },
                                previewMode = LivePreviewMode.Muted, onFavoriteToggled = {},
                                onLoadProgrammeWindow = { windows += it },
                            )
                        }
                    }
                }
            }
            controller.windowFocusChanged(true)
            looper.idleFor(Duration.ofMillis(200))
            preparing = false
            looper.idleFor(Duration.ofMillis(200))
            assertEquals(emptyList<List<Int>>(), windows)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(AppSection.Live, selected)
            // In Robolectric the new page is attached on its first draw.
            val root = activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            bitmap.recycle()
            looper.idleFor(Duration.ofMillis(200))
            assertEquals(1, windows.first().first())
            assertEquals(emptyList<Int>(), previews)
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(listOf(2), opened)
        } finally {
            controller.windowFocusChanged(false)
            controller.pause().stop().destroy()
            looper.idleFor(Duration.ofMillis(200))
        }
    }

    @Test
    @Config(sdk = [28, 35], qualifiers = "w1280dp-h720dp-land-mdpi")
    fun homeGuideSharesOneReversibleSlideAndUpFromCategoriesRestoresTheOrigin() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        val channels = (1..4).map { LiveChannel(it, "Station $it", "1", "https://example.test/$it.png", "live", null, it) }
        val state = LiveUiState(allChannels = channels, visibleChannels = channels)
        var selected by mutableStateOf(AppSection.Home)
        var preparing by mutableStateOf(true)
        val windows = mutableListOf<List<Int>>()
        val played = mutableListOf<Int>()
        val searches = mutableListOf<String>()
        // A platform traversal can deliver every frame in one Robolectric idle pass.
        // Observe the actual overlap at commit time, independently of wall-clock speed.
        val overlaps = mutableListOf<Pair<AppSection, HomeTravel>>()
        fun frame(ms: Long = 120) {
            looper.idleFor(Duration.ofMillis(ms))
            val root = activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            bitmap.recycle()
            looper.idleFor(Duration.ofMillis(35))
        }
        fun press(key: Int, held: Boolean = false) {
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            if (held) looper.idleFor(Duration.ofMillis(650))
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
            frame()
        }
        try {
            activity.setContent {
                PopcornTheme {
                    val guide = selected == AppSection.Live
                    CatalogPages(selected, rememberSaveableStateHolder(), prepareLive = preparing, homeGuideOpen = guide) { section, active ->
                        val travel = LocalCatalogPage.current.guideTravel
                        if (travel != null) SideEffect { overlaps += section to travel }
                        if (section == AppSection.Home) {
                            HomeScreen(
                                startup = null, resumes = emptyList(), featured = null, channels = channels,
                                sourcesByStreamId = emptyMap(), guideFor = { null }, now = 0L,
                                visible = active, media = HomeMedia(), visit = 0, videoReady = false,
                                onOpenGuide = { selected = AppSection.Live }, onSectionSelected = { selected = it },
                                onOpenSettings = {}, onPlayChannel = { played += it.streamId },
                                onResume = {}, onDetails = {},
                            )
                        } else {
                            LiveScreen(
                                state, emptyList(), visible = active, selectedSection = section,
                                onSectionSelected = { selected = it }, onOpenSettings = {},
                                onMenuItemSelected = {}, onSearchChanged = {}, onSearchEverywhere = {}, onRefresh = {},
                                onChannelSelected = { played += -it.streamId },
                                onPreviewRequestChanged = {}, previewMode = LivePreviewMode.Off,
                                onFavoriteToggled = {}, homeGuideOpen = guide,
                                onLoadProgrammeWindow = { windows += it },
                                onGuideSearch = { id, _ -> searches += id },
                            )
                        }
                    }
                }
            }
            controller.windowFocusChanged(true)
            activity.window.decorView.dispatchWindowFocusChanged(true)
            frame(500)
            preparing = false
            frame()
            assertEquals("warming the guide must not load programmes", emptyList<List<Int>>(), windows)
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            assertEquals(AppSection.Live, selected)
            frame(650)
            assertEquals(1, windows.first().first())
            fun verifyBothLayers() {
                assertEquals(setOf(AppSection.Home, AppSection.Live), overlaps.map { it.first }.toSet())
                val first = overlaps.first().second
                overlaps.forEach { assertSame(first, it.second) }
                overlaps.clear()
            }
            verifyBothLayers()
            press(KeyEvent.KEYCODE_DPAD_UP)
            assertEquals("first up reaches filters", AppSection.Live, selected)
            press(KeyEvent.KEYCODE_DPAD_UP, held = true)
            assertEquals(1, searches.size)
            assertEquals("held up must not close the guide", AppSection.Live, selected)
            press(KeyEvent.KEYCODE_DPAD_UP)
            assertEquals("second short up goes home", AppSection.Home, selected)
            frame(650)
            verifyBothLayers()
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals("same station after return", listOf(2), played)
            // Reverse mid-slide and check the same clock is used for the trip back.
            ShadowChoreographer.setPaused(true)
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
            fun advance(frames: Int) = repeat(frames) { looper.idleFor(Duration.ofMillis(16)) }
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN))
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN))
            advance(14)
            assertEquals(AppSection.Live, selected)
            val entering = overlaps.first().second
            verifyBothLayers()
            assertEquals(false, entering.decksAligned)
            activity.onBackPressedDispatcher.onBackPressed()
            advance(4)
            assertEquals(AppSection.Home, selected)
            assertSame(entering, overlaps.first().second)
            verifyBothLayers()
            assertEquals(false, entering.decksAligned)
            advance(16)
            assertEquals("reverse only the distance already covered", true, entering.decksAligned)
            assertEquals(1, searches.size)
        } finally {
            ShadowChoreographer.setPaused(false)
            controller.windowFocusChanged(false)
            controller.pause().stop().destroy()
            looper.idleFor(Duration.ofMillis(200))
        }
    }
}
