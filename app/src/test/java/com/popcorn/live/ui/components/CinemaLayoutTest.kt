package com.popcorn.live.ui.components

import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.media.MovieDetailsScreen
import com.popcorn.live.ui.theme.PopcornTheme
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-land-tvdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CinemaLayoutTest {
    private lateinit var activity: ActivityController<ComponentActivity>
    private lateinit var root: ViewRootForTest

    private fun show(content: @Composable () -> Unit) {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        activity.get().setContent {
            root = LocalView.current as ViewRootForTest
            PopcornTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.3f), content = content)
            }
        }
        activity.windowFocusChanged(true)
        frame()
    }

    @After
    fun close() {
        activity.pause().stop().destroy()
        frame()
    }

    private fun frame() {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
    }

    private fun press(code: Int) {
        activity.get().dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        activity.get().dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        frame()
    }

    private fun visible(label: String): SemanticsNode {
        root.measureAndLayoutForTest()
        val node = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true).single {
            it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true
        }
        val bounds = node.boundsInRoot
        val safe = root.semanticsOwner.rootSemanticsNode.boundsInRoot
        assertTrue("$label $bounds", bounds.width > 0 && bounds.height > 0 &&
            bounds.left >= safe.width * .049f && bounds.right <= safe.width * .951f &&
            bounds.top >= safe.height * .049f && bounds.bottom <= safe.height * .951f)
        return node
    }

    @Test
    fun largeTextKeepsTheKeyboardAndFiveResultsBesideEachOtherWithFixedTargets() {
        show {
            CatalogSearchScreen(
                CatalogSearchKind.Movies, "", "Films", (1..6).toList(), Int::toString,
                { CatalogSearchResult(it.toString(), "Titre $it") }, null, {}, {}, {}, {}, {},
                catalogReadFailed = true,
            )
        }
        val firstKey = visible("A").boundsInRoot
        assertTrue(visible("F").boundsInRoot.right < visible("Titre 1").boundsInRoot.left)
        visible("Vider")
        visible("Titre 5")
        visible("OK    Réessayer")
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(firstKey, visible("A").boundsInRoot)
        assertTrue(visible("A").config[SemanticsProperties.Focused])
    }

    @Test
    fun largeTextKeepsTheActionLineAndFourRelatedFilmsInsideTheSafeArea() {
        val movie = MediaItem(1, MediaKind.Movies, "Le départ", "films", null, "Résumé", "Aventure", null, null, null, 0)
        show {
            MovieDetailsScreen(
                movie, isFavorite = false, onPlay = {}, onFavoriteToggled = {}, onRetry = {}, onBack = {},
                related = (2..7).map { movie.copy(id = it, name = "Suite $it") }, loadFocusDetails = { null },
            )
        }
        val play = visible("Regarder").boundsInRoot
        val details = visible("Détails").boundsInRoot
        assertTrue(visible("Résumé").boundsInRoot.bottom <= play.top)
        assertTrue(details.bottom < visible("Suite 2").boundsInRoot.top)
        val fourth = visible("Suite 5").boundsInRoot
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(play, visible("Regarder").boundsInRoot)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue(visible("Suite 2").config[SemanticsProperties.Focused])
        assertEquals(fourth, visible("Suite 5").boundsInRoot)
        repeat(4) { press(KeyEvent.KEYCODE_DPAD_RIGHT) }
        assertTrue(visible("Suite 6").config[SemanticsProperties.Focused])
        assertEquals(fourth, visible("Suite 6").boundsInRoot)
    }

    @Test
    @Config(qualifiers = "w1280dp-h720dp-land-hdpi")
    fun largeTextKeepsAllSixMovieCommandsReachableInTheSameOrder() {
        val movie = MediaItem(1, MediaKind.Movies, "Le départ", "films", null, null, null, null, null, "mp4", 0)
        val resume = PlaybackProgress(LibraryItemKind.Movies, "1", null, movie.name, null, "mp4", 61_000L, 300_000L, 12L)
        show {
            MovieDetailsScreen(
                movie, isFavorite = true, progress = resume, error = "Erreur de lecture",
                versions = listOf(movie, movie.copy(id = 2)), onPlay = {}, onFavoriteToggled = {},
                onRetry = {}, onBack = {}, loadFocusDetails = { null },
            )
        }
        val commands = listOf("Reprendre", "Depuis le début", "Dans ma liste", "Détails", "Versions", "Réessayer")
        commands.forEachIndexed { index, command ->
            if (index > 0) press(KeyEvent.KEYCODE_DPAD_RIGHT)
            assertTrue(command, visible(command).config[SemanticsProperties.Focused])
        }
    }
}
