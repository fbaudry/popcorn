package com.popcorn.live.ui.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.unit.dp
import androidx.core.view.allViews
import coil3.asImage
import com.popcorn.live.ui.home.HomeTestImages
import com.popcorn.live.ui.theme.PopcornTheme
import java.time.Duration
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
@Config(sdk = [28, 35], qualifiers = "w1280dp-h720dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MediaTileTest {
    @get:Rule internal val images = HomeTestImages()

    @Test
    fun portraitPanoramaAndFailureReuseTheSameSlotWithoutAnotherRequestOnFocus() {
        val poster = "https://example.test/portrait"
        val wide = "https://example.test/panorama"
        val broken = "https://example.test/unavailable"
        val loads = mutableListOf<String>()
        val errors = mutableListOf<String>()
        images.fail = { loads.add(it); it == broken }
        images.artwork = { url ->
            val w = if (url == wide) 320 else 120
            Bitmap.createBitmap(w, 180, Bitmap.Config.ARGB_8888).asImage()
        }
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        fun settle() {
            looper.idleFor(Duration.ofMillis(250))
            val view = activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            bitmap.recycle()
            looper.idleFor(Duration.ofMillis(100))
        }
        val current = mutableStateOf<String?>(poster)
        val drift = mutableFloatStateOf(1f)
        val selected = mutableStateOf(false)
        var density = 1f
        try {
            activity.setContent {
                PopcornTheme {
                    density = LocalDensity.current.density
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.requiredSize(280.dp, 127.dp)) {
                            MediaTile(current.value, "Le phare", "Thriller · 2025", TileFormat.Gallery, drift,
                                agreement = if (selected.value) "Votre film" else null,
                                onFailure = { errors.add(it) })
                        }
                    }
                }
            }
            controller.windowFocusChanged(true)
            settle()
            val root = activity.window.decorView.allViews.filterIsInstance<RootForTest>().single()
            fun bounds(text: String) = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false).single {
                SemanticsProperties.Text in it.config && it.config[SemanticsProperties.Text].any { line -> line.text == text }
            }.boundsInRoot
            val left = bounds("Le phare").left
            assertEquals(99f * density, left, 1f)
            selected.value = true
            drift.floatValue = 1.023f
            settle()
            assertEquals(left, bounds("Le phare").left, .5f)
            assertEquals(left + 6 * density, bounds("Votre film").left, 1f)
            assertTrue(bounds("Votre film").bottom <= bounds("Le phare").top)
            assertEquals(listOf(poster), loads)
            current.value = wide
            selected.value = false
            settle()
            assertEquals(14f * density, bounds("Le phare").left, 1f)
            assertTrue(bounds("Thriller · 2025").right < 185f * density)
            current.value = broken
            settle()
            assertEquals(listOf(broken), errors)
            assertEquals(14f * density, bounds("Le phare").left, 1f)
            current.value = null
            settle()
            assertEquals(listOf(poster, wide, broken), loads)
        } finally {
            controller.windowFocusChanged(false)
            controller.pause().stop().destroy()
            // Drain the pending Compose teardown before Robolectric swaps the main looper.
            looper.idleFor(Duration.ofMillis(200))
        }
    }

    @Test
    fun postersLeaveRoomForTextEvenForSquareSources() {
        assertEquals(85, posterWidth(280, 127, 500f / 750))
        assertEquals(85, posterWidth(280, 127, 185f / 278))
        assertEquals(91, posterWidth(263, 137, 2f / 3))
        assertEquals(112, posterWidth(280, 127, 1f))
    }
}
