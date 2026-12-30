package com.popcorn.live.ui.home

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.unit.dp
import androidx.core.view.allViews
import androidx.test.platform.app.InstrumentationRegistry
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.theme.PopcornTheme
import java.time.Duration
import kotlin.math.abs
import kotlin.math.roundToInt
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
@Config(sdk = [28, 35], qualifiers = "w1920dp-h1080dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeAlignmentTest {
    @get:Rule internal val testImages = HomeTestImages()

    @Test
    fun lastRowKeepsItsBottomEdgeWhenFocused() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        fun settle() = looper.idleFor(Duration.ofMillis(520))
        val channels = (1..4).map { LiveChannel(it, "Station $it", "1", "https://example.test/$it.png", "live", null, it) }
        val media = HomeMedia((1..6).map {
            HomeCard.Title(MediaItem(it, MediaKind.Movies, "Titre $it", "1", "https://example.test/$it.jpg", null, null, null, null, null, it))
        })
        val width = mutableIntStateOf(1280)
        val visit = mutableIntStateOf(4)
        try {
            activity.setContent {
                val pixels = width.intValue
                Box(Modifier.wrapContentSize(Alignment.TopStart).requiredSize(pixels.dp, (pixels * 9 / 16).dp)) {
                    PopcornTheme {
                        key(pixels, visit.intValue) {
                            HomeScreen(
                                startup = null, resumes = emptyList(), featured = null, channels = channels,
                                sourcesByStreamId = emptyMap(), guideFor = { null }, now = 0L,
                                visible = true, media = media, visit = visit.intValue, videoReady = false,
                                onOpenGuide = {}, onSectionSelected = {}, onOpenSettings = {},
                                onPlayChannel = {}, onResume = {}, onDetails = {},
                            )
                        }
                    }
                }
            }
            controller.windowFocusChanged(true)
            settle()
            val root = activity.window.decorView.allViews.filterIsInstance<RootForTest>().single()
            for (pixels in listOf(1280, 1920)) {
                width.intValue = pixels
                val density = pixels / 1280f
                val bottom = ((DeckTop.value * density).roundToInt() + (DeckHeight.value * density).roundToInt()).toFloat()
                // Visits 4, 0, 1 and 2 show one, two, three and four posters respectively.
                for ((count, index) in listOf(4, 0, 1, 2).withIndex()) {
                    visit.intValue = index
                    settle()
                    val items = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
                        .filter { SemanticsActions.OnClick in it.config || SemanticsProperties.Text in it.config }
                    val row = items.filter { SemanticsActions.OnClick in it.config && abs(it.boundsInRoot.bottom - bottom) < .5f }
                    val context = "$pixels px, ${count + 1} posters"
                    assertEquals(context, if (count < 2) 7 else 8, row.size)
                    for (tile in row) {
                        val before = tile.boundsInRoot
                        assertTrue(tile.config[SemanticsActions.RequestFocus].action!!.invoke())
                        settle()
                        val after = tile.boundsInRoot
                        assertTrue("$context $before -> $after", after.height > before.height)
                        assertEquals(context, bottom, after.bottom, .01f)
                        for (other in items) {
                            if (other == tile) continue
                            assertTrue("$context $after overlaps ${other.boundsInRoot}", !other.boundsInRoot.overlaps(after))
                        }
                    }
                }
            }
        } finally {
            controller.windowFocusChanged(false)
            controller.pause().stop().destroy()
            looper.idleFor(Duration.ofMillis(200))
        }
    }
}
