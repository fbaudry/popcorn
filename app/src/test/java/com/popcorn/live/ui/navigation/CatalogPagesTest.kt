package com.popcorn.live.ui.navigation

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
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
import com.popcorn.live.ui.live.LiveScreen
import com.popcorn.live.ui.live.LiveUiState
import com.popcorn.live.ui.theme.PopcornTheme
import java.time.Duration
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
class CatalogPagesTest {
    @Test
    fun preparedLiveGridLeavesHomeInteractiveAndAcceptsTheFirstArrow() {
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
}
