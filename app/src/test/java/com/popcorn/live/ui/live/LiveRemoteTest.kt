package com.popcorn.live.ui.live

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.LiveCategory
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.config.LivePreviewMode
import com.popcorn.live.test.fakeUserLibraryRepository
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.theme.PopcornTheme
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h720dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiveRemoteTest {
    @Test
    fun emptyCatalogRetryReturnsToFilterAndLateFailureLeavesTheTabFocused() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        fun frame() = looper.idleFor(Duration.ofMillis(200))
        fun press(key: Int) {
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
            frame()
        }
        var state by mutableStateOf(LiveUiState())
        val sections = mutableListOf<AppSection>()
        var requests = 0
        try {
            activity.setContent {
                PopcornTheme {
                    LiveScreen(
                        state, emptyList(), visible = true, selectedSection = AppSection.Live,
                        onSectionSelected = { sections += it }, onOpenSettings = {},
                        onSearchChanged = {}, onSearchEverywhere = {}, onMenuItemSelected = {},
                        onRefresh = {
                            requests++
                            state = state.copy(isRefreshing = true)
                        },
                        onChannelSelected = {}, onPreviewRequestChanged = {},
                        previewMode = LivePreviewMode.Off, onFavoriteToggled = {},
                    )
                }
            }
            controller.windowFocusChanged(true)
            frame()
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(0, requests)
            state = LiveUiState(metadata = CatalogMetadata(lastSuccessfulRefreshAt = 123))
            frame()
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            press(KeyEvent.KEYCODE_DPAD_LEFT)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(0, requests)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(1, requests)
            press(KeyEvent.KEYCODE_DPAD_UP)
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            state = LiveUiState(blockingError = "offline")
            frame()
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(listOf(AppSection.Movies), sections)
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(2, requests)
        } finally {
            controller.pause().stop().destroy()
            frame()
        }
    }

    @Test
    fun guideKeepsShortUpForFiltersAndOpensScopedSearchOnLongUp() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        val channels = (1..3).map { id -> LiveChannel(id, "Chaîne $id", "1", null, "live", null, id) }
        var state by mutableStateOf(LiveUiState(visibleChannels = channels, allChannels = channels))
        var openGuide by mutableStateOf(true)
        val searches = mutableListOf<String>()
        val sections = mutableListOf<AppSection>()
        val favorites = mutableListOf<Int>()
        val played = mutableListOf<Int>()
        fun press(key: Int, held: Boolean = false) {
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            if (held) looper.idleFor(Duration.ofMillis(650))
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
            looper.idleFor(Duration.ofMillis(200))
        }
        try {
            activity.setContent {
                PopcornTheme {
                    LiveScreen(
                        state, emptyList(), visible = true, selectedSection = AppSection.Live,
                        onSectionSelected = { sections += it }, onOpenSettings = {},
                        onSearchChanged = {}, onSearchEverywhere = {},
                        onMenuItemSelected = { id ->
                            state = state.copy(selectedMenuItemId = id,
                                visibleChannels = if (id == CatalogMenuIds.FAVORITES) emptyList() else channels)
                        },
                        onRefresh = {}, onChannelSelected = { played += it.streamId },
                        onPreviewRequestChanged = {}, previewMode = LivePreviewMode.Off,
                        onFavoriteToggled = { favorites += it.streamId },
                        openGuideRequested = openGuide, onGuideRequestConsumed = { openGuide = false },
                        onGuideSearch = { id, _ -> searches += id },
                    )
                }
            }
            controller.windowFocusChanged(true)
            activity.window.decorView.dispatchWindowFocusChanged(true)
            looper.idleFor(Duration.ofMillis(500))
            val root = activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            bitmap.recycle()
            looper.idleFor(Duration.ofMillis(200))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals("initial guide focus", listOf(1), played)
            played.clear()
            press(KeyEvent.KEYCODE_DPAD_CENTER, held = true)
            assertEquals("held OK must not play the channel", emptyList<Int>(), played)
            assertEquals(listOf(1), favorites)
            press(KeyEvent.KEYCODE_DPAD_LEFT)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals("left + OK toggles the station without tuning", listOf(1, 1), favorites)
            assertEquals(emptyList<Int>(), played)
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            press(KeyEvent.KEYCODE_DPAD_UP)
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            assertEquals(CatalogMenuIds.FAVORITES, state.selectedMenuItemId)
            assertEquals(emptyList<String>(), searches)
            press(KeyEvent.KEYCODE_DPAD_UP, held = true)
            assertEquals(listOf(CatalogMenuIds.FAVORITES), searches)
            searches.clear()
            // Older remotes can report a long press before the local timeout elapses.
            val down = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP)
            activity.dispatchKeyEvent(down)
            activity.dispatchKeyEvent(KeyEvent.changeTimeRepeat(down, down.eventTime, 1, KeyEvent.FLAG_LONG_PRESS))
            activity.dispatchKeyEvent(KeyEvent.changeTimeRepeat(down, down.eventTime, 2, KeyEvent.FLAG_LONG_PRESS))
            activity.dispatchKeyEvent(KeyEvent.changeAction(down, KeyEvent.ACTION_UP))
            looper.idleFor(Duration.ofMillis(650))
            assertEquals(listOf(CatalogMenuIds.FAVORITES), searches)
            press(KeyEvent.KEYCODE_DPAD_LEFT)
            assertEquals(CatalogMenuIds.ALL, state.selectedMenuItemId)
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(listOf(1), played)
            activity.onBackPressedDispatcher.onBackPressed()
            assertEquals(listOf(AppSection.Home), sections)
        } finally {
            controller.pause().stop().destroy()
            looper.idleFor(Duration.ofMillis(200))
        }
    }

    @Test
    fun longSidebarReturnsToTheActiveCategoryAndRestoresTheSelectedCardAfterPlayback() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        fun frame() = looper.idleFor(Duration.ofMillis(200))
        fun press(key: Int) {
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
            frame()
        }

        // Robolectric attaches the newly filtered grid on its first draw.
        fun drawGrid() {
            val root = activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            bitmap.recycle()
            frame()
        }

        val categories = (1..12).map { id -> LiveCategory("$id", "Bouquet $id", id) }
        val channels = (1..24).map { id ->
            LiveChannel(id, "Chaîne $id", ((id + 1) / 2).toString(), null, "live", null, id)
        }
        val viewModel = LiveViewModel(
            repository = repositoryWith(categories, channels),
            userLibraryRepository = fakeUserLibraryRepository(),
            dispatcher = Dispatchers.Main.immediate,
        )
        var playing by mutableStateOf(false)
        val opened = mutableListOf<Int>()
        try {
            frame()
            activity.setContent {
                val pages = rememberSaveableStateHolder()
                if (playing) {
                    BackHandler { playing = false }
                } else pages.SaveableStateProvider(AppSection.Live.name) {
                    PopcornTheme {
                        LiveScreen(
                            state = viewModel.uiState.collectAsState().value,
                            sportsPosters = emptyList(), visible = true, selectedSection = AppSection.Live,
                            onSectionSelected = {}, onOpenSettings = {}, onSearchChanged = {}, onSearchEverywhere = {},
                            onRefresh = {}, onPreviewRequestChanged = {}, previewMode = LivePreviewMode.Off,
                            onFavoriteToggled = viewModel::toggleFavorite,
                            onMenuItemSelected = viewModel::onMenuItemSelected,
                            onChannelSelected = {
                                opened += it.streamId
                                playing = true
                            },
                        )
                    }
                }
            }
            controller.windowFocusChanged(true)
            frame()
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(listOf(1), opened)
            activity.onBackPressedDispatcher.onBackPressed()
            frame()
            press(KeyEvent.KEYCODE_DPAD_LEFT)
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            assertEquals(CatalogMenuIds.FAVORITES, viewModel.uiState.value.selectedMenuItemId)
            for (category in categories) {
                press(KeyEvent.KEYCODE_DPAD_DOWN)
                assertEquals(category.id, viewModel.uiState.value.selectedCategoryId)
            }
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            drawGrid()
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(listOf(1, 24), opened)
            activity.onBackPressedDispatcher.onBackPressed()
            frame()
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(listOf(1, 24, 24), opened)
            activity.onBackPressedDispatcher.onBackPressed()
            frame()
            press(KeyEvent.KEYCODE_DPAD_LEFT)
            press(KeyEvent.KEYCODE_DPAD_LEFT)
            press(KeyEvent.KEYCODE_DPAD_UP)
            assertEquals(CatalogMenuIds.category("11"), viewModel.uiState.value.selectedMenuItemId)
            drawGrid()
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(21, opened.last())
            activity.onBackPressedDispatcher.onBackPressed()
            frame()
            press(KeyEvent.KEYCODE_DPAD_LEFT)
            repeat(11) { press(KeyEvent.KEYCODE_DPAD_UP) }
            assertEquals(CatalogMenuIds.FAVORITES, viewModel.uiState.value.selectedMenuItemId)
            press(KeyEvent.KEYCODE_DPAD_UP)
            assertEquals(CatalogMenuIds.ALL, viewModel.uiState.value.selectedMenuItemId)
        } finally {
            viewModel.viewModelScope.cancel()
            controller.pause().stop().destroy()
            frame()
        }
    }
}
