package com.popcorn.live.ui.onboarding

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.provider.Settings
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.test.platform.app.InstrumentationRegistry
import com.popcorn.live.ui.theme.PopcornTheme
import com.popcorn.live.ui.theme.TvCanvas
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
import org.robolectric.shadows.ShadowChoreographer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w960dp-h540dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PremiereMotionTest {
    @Test
    fun onlyTheLastPageExitsAndCatalogueUpdatesKeepTheReelClock() = runScene(reduced = false)

    @Test
    fun reducedMotionImmediatelyReplacesThePageAndHoldsTheName() = runScene(reduced = true)

    private fun runScene(reduced: Boolean) {
        val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
        val originalScale = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, if (reduced) 0f else 1f)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        fun advance(ms: Int) = repeat(ms / 16) { looper.idleFor(Duration.ofMillis(16)) }
        val route = listOf("profile", "pace", "ticket", "reveal")
        val draft = Premiere(name = "Nom de test très long", theme = 3)
        val page = mutableStateOf(PremierePage("profile", route, draft))
        val visible = mutableMapOf<String, PremierePage>()
        var finished = 0
        try {
            ShadowChoreographer.setPaused(true)
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
            activity.setContent {
                PopcornTheme {
                    TvCanvas {
                        PremiereTransition(page.value) { frame ->
                            DisposableEffect(frame.step) { onDispose { visible.remove(frame.step) } }
                            SideEffect { visible[frame.step] = frame }
                            if (frame.step == "reveal") PremiereReel(frame) { finished++ }
                            else Spacer(Modifier.fillMaxSize().premiereEnter(2))
                        }
                    }
                }
            }
            controller.windowFocusChanged(true)
            advance(400)
            page.value = page.value.copy(step = "pace")
            advance(64)
            page.value = page.value.copy(step = "ticket", draft = draft.copy(theme = 4))
            advance(64)
            assertEquals(if (reduced) setOf("ticket") else setOf("pace", "ticket"), visible.keys)
            if (!reduced) assertEquals(draft, visible["pace"]?.draft)
            advance(350)
            assertEquals(setOf("ticket"), visible.keys)

            page.value = page.value.copy(step = "reveal")
            advance(1000)
            page.value = page.value.copy(canShuffle = true)
            val root = activity.findViewById<View>(android.R.id.content)
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            if (!reduced) {
                advance(2000)
                root.draw(Canvas(bitmap))
                // The third pair is already crossing the left edge, far outside its original bounds.
                val poster = (root.height / 3..root.height / 2 step 4).any { y ->
                    (root.width / 10..root.width / 5 step 4).any { x ->
                        android.graphics.Color.red(bitmap.getPixel(x, y)) > 100
                    }
                }
                assertTrue("The moving poster must not be clipped", poster)
                advance(3000)
            }
            root.draw(Canvas(bitmap))
            val bright = (root.height / 3..root.height * 2 / 3 step 4).any { y ->
                (root.width / 4..root.width * 3 / 4 step 4).any { x ->
                    android.graphics.Color.red(bitmap.getPixel(x, y)) > 200
                }
            }
            assertTrue("The name should be visible", bright)
            bitmap.recycle()
            advance(if (reduced) 600 else 1800)
            assertEquals(0, finished)
            advance(400)
            assertEquals(1, finished)
        } finally {
            ShadowChoreographer.setPaused(false)
            controller.windowFocusChanged(false)
            controller.pause().stop().destroy()
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, originalScale)
            advance(400)
        }
    }
}
