package com.popcorn.live.ui.home

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.popcorn.live.ui.theme.PopcornMotion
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
@Config(sdk = [28], qualifiers = "w1280dp-h720dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeAppearanceTest {
    @Test
    fun focusKeepsTheButtonAndItsNeighbourFixed() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        fun settle() = looper.idleFor(Duration.ofMillis(240))
        val first = FocusRequester()
        val second = FocusRequester()
        lateinit var target: LayoutCoordinates
        lateinit var neighbour: LayoutCoordinates
        lateinit var label: LayoutCoordinates
        var reduced = false
        lateinit var artScale: State<Float>
        try {
            controller.get().setContent {
                PopcornTheme {
                    reduced = reducedHomeMotion()
                    Row {
                        HomeButton(
                            Modifier.size(200.dp, 120.dp).focusRequester(first).onGloballyPositioned { target = it },
                            onClick = {},
                        ) { scale ->
                            artScale = scale
                            Copy("Rechercher", 17, Modifier.onGloballyPositioned { label = it })
                            Box(Modifier.fillMaxSize().graphicsLayer { scaleX = scale.value; scaleY = scaleX })
                        }
                        HomeButton(
                            Modifier.size(200.dp, 120.dp).focusRequester(second).onGloballyPositioned { neighbour = it },
                            onClick = {},
                        ) {}
                    }
                }
            }
            controller.windowFocusChanged(true)
            settle()
            assertTrue(second.requestFocus())
            settle()
            val before = target.boundsInWindow()
            val other = neighbour.boundsInWindow()
            val text = label.boundsInWindow()
            assertEquals(1f, artScale.value, 0f)
            assertTrue(first.requestFocus())
            settle()
            assertEquals(before, target.boundsInWindow())
            assertEquals(other, neighbour.boundsInWindow())
            assertEquals(text, label.boundsInWindow())
            assertEquals(if (reduced) 1f else PopcornMotion.ARTWORK_FOCUS_SCALE, artScale.value, .001f)
            assertTrue(second.requestFocus())
            settle()
            assertEquals(1f, artScale.value, 0f)
        } finally {
            controller.pause().stop().destroy()
            settle()
        }
    }
}
