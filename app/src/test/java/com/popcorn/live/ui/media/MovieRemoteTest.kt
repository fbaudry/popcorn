package com.popcorn.live.ui.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.KeyEvent
import android.view.ViewConfiguration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.test.platform.app.InstrumentationRegistry
import com.popcorn.live.catalog.MediaCategory
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.PageNavigation
import com.popcorn.live.catalog.MovieDetails
import com.popcorn.live.catalog.SeriesDetails
import com.popcorn.live.catalog.SeriesEpisode
import com.popcorn.live.ui.components.CatalogSearchAction
import com.popcorn.live.ui.components.CatalogSearchFocusState
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.components.catalogSearchShortcut
import com.popcorn.live.ui.components.CatalogSearchKind
import com.popcorn.live.ui.components.CatalogSearchResult
import com.popcorn.live.ui.components.CatalogSearchScreen
import com.popcorn.live.ui.components.ContextualSearchScope
import com.popcorn.live.ui.components.ContextualSearchTab
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.CatalogMenuItem
import com.popcorn.live.ui.navigation.CatalogMenuItemType
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h720dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MovieRemoteTest {
    private lateinit var controller: ActivityController<ComponentActivity>

    @Before
    fun open() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
    }

    @After
    fun close() {
        controller.pause().stop().destroy()
        // Drain the last Compose frame before Robolectric replaces the main looper.
        frame()
    }

    private fun frame() {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
    }

    private fun drawLazyContent() {
        val root = controller.get().window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        bitmap.recycle()
        frame()
    }

    private fun press(key: Int, wait: Boolean = true) {
        val activity = controller.get()
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        if (wait) frame()
    }

    @Test
    fun gridReturnsToTheSamePosterAfterBrowsingCategoriesAndStopsAtTheLastRealCard() {
        val titles = (1..13).map {
            MediaItem(it, MediaKind.Movies, "Film $it", "a", null, null, null, null, null, "mp4", it)
        }
        val progress = PlaybackProgress(LibraryItemKind.Movies, "2", null, "Film 2", null, "mp4", 61_000L, 300_000L, 12L)
        val entries = listOf(
            CatalogMenuItem(CatalogMenuIds.ALL, "Tous les films", CatalogMenuItemType.All),
            CatalogMenuItem(CatalogMenuIds.FAVORITES, "Ma liste", CatalogMenuItemType.Favorites),
            CatalogMenuItem(CatalogMenuIds.category("a"), "Courts", CatalogMenuItemType.Category, "a"),
        )
        var active by mutableStateOf(CatalogMenuIds.ALL)
        val opened = mutableListOf<Int>()
        val resumed = mutableListOf<PlaybackProgress>()
        controller.get().setContent {
            MediaScreen(
                AppSection.Movies, MediaKind.Movies,
                MediaUiState(
                    menuItems = entries, selectedMenuItemId = active, selectedCategoryId = CatalogMenuIds.categoryId(active),
                    categories = listOf(MediaCategory("a", "Courts", MediaKind.Movies, 0)),
                    visibleItems = if (active == CatalogMenuIds.ALL) titles else listOf(titles.last()),
                    resumeItems = listOf(progress),
                ),
                AppSection.Movies, {}, {}, { active = it }, {}, {}, {}, {},
                onItemSelected = { opened += it.id }, loadFocusDetails = { null }, onFavoriteToggled = {},
                onResumeSelected = { resumed += it }, onBackFromDetails = {}, onEpisodeSelected = { _, _, _ -> },
            )
        }
        controller.windowFocusChanged(true)
        frame()
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(CatalogMenuIds.ALL, active)
        controller.get().onBackPressedDispatcher.onBackPressed()
        frame()
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(5), opened)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        drawLazyContent()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(CatalogMenuIds.category("a"), active)
        assertEquals(listOf(5, 13), opened)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        drawLazyContent()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(5, 13, 5), opened)
        repeat(3) { press(KeyEvent.KEYCODE_DPAD_RIGHT, wait = false) }
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        drawLazyContent()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(5, 13, 5, 13), opened)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        repeat(2) { press(KeyEvent.KEYCODE_DPAD_RIGHT) }
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        drawLazyContent()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(progress), resumed)
        controller.get().onBackPressedDispatcher.onBackPressed()
        frame()
        drawLazyContent()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(13, opened.last())
        assertEquals(5, opened.size)
    }

    @Test
    fun largePagedGridOpensTheNextPageAndReturnsFromDetailsToTheSameCard() {
        var start by mutableStateOf(0)
        var selected by mutableStateOf<MediaItem?>(null)
        val opened = mutableListOf<Int>()
        val prepared = mutableListOf<Int>()
        controller.get().setContent {
            val titles = remember(start) {
                (start until start + 12).map {
                    MediaItem(it, MediaKind.Movies, "Film $it", "a", null, null, null, null, null, "mp4", it)
                }
            }
            MediaScreen(
                AppSection.Movies, MediaKind.Movies,
                MediaUiState(
                    visibleItems = titles, movieNavigation = PageNavigation(start, 78000, start > 0, true, false) { _, direction ->
                        start += direction * 12
                    },
                ),
                AppSection.Movies, {}, {}, {}, {}, {}, {}, {},
                onItemSelected = { selected = it; opened += it.id }, loadFocusDetails = { null },
                onFavoriteToggled = {}, onResumeSelected = {}, onBackFromDetails = { selected = null },
                onEpisodeSelected = { _, _, _ -> }, movieDetailsState = MovieDetailsUiState(movie = selected),
                browseOptionsAvailable = true, onPrepareBrowseOptions = { prepared += start },
            )
        }
        controller.windowFocusChanged(true)
        frame()
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        repeat(3) { press(KeyEvent.KEYCODE_DPAD_DOWN) }
        drawLazyContent()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        frame()
        assertEquals(listOf(13), opened)
        controller.get().onBackPressedDispatcher.onBackPressed()
        frame()
        drawLazyContent()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(13, 13), opened)
        assertTrue(prepared.isEmpty())
    }

    @Test
    fun seriesSortSearchSettingsAndMoviesAreReachableFromTheRibbon() {
        val events = mutableListOf<String>()
        val search = CatalogSearchAction(FocusRequester(), false, {}) { events += "search" }
        var options by mutableStateOf(MediaBrowseOptions())
        val titles = (1..16).map {
            MediaItem(it, MediaKind.Series, "Série $it", "a", null, null, null, null, null, null, it)
        }
        controller.get().setContent {
            CompositionLocalProvider(LocalCatalogSearch provides search) {
                MediaCatalog(
                    MediaKind.Series, MediaUiState(visibleItems = titles, browseOptions = options), false, {},
                    AppSection.Series, { events += it.name }, { events += "settings" }, {}, {}, {}, {}, {},
                    onItemSelected = { item, _ -> events += item.name }, onListItemSelected = { _, _ -> },
                    loadFocusDetails = { null }, onFavoriteToggled = {}, onResumeSelected = {},
                    browseOptionsAvailable = true, onBrowseOptionsChanged = { options = it },
                )
            }
        }
        controller.windowFocusChanged(true)
        frame()
        press(KeyEvent.KEYCODE_DPAD_UP)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(MediaBrowseOrder.Title, options.order)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        repeat(2) { press(KeyEvent.KEYCODE_DPAD_UP) }
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        repeat(3) { press(KeyEvent.KEYCODE_DPAD_RIGHT) }
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf("Série 1", "search", "settings", "Movies"), events)
    }

    @Test
    fun browsingAndMarkingAnEpisodeDoesNotReplaceTheResumeAction() {
        val series = MediaItem(8, MediaKind.Series, "Nord", "a", null, "Histoire", null, null, null, null, 0)
        val previous = SeriesEpisode("1", "Départ", 1, 1, "mp4")
        val current = SeriesEpisode("2", "Arrivée", 2, 1, "mp4")
        val next = SeriesEpisode("3", "Refuge", 2, 2, "mp4")
        val details = SeriesDetails(8, "Nord", null, null, null, null, null, listOf(previous, current, next))
        val resume = PlaybackProgress(LibraryItemKind.Series, "2", "8", "Arrivée", null, "mp4", 61_000L, 300_000L, 12L)
        var season by mutableStateOf(2)
        var watched by mutableStateOf(emptySet<String>())
        val plays = mutableListOf<Pair<String, Boolean>>()
        val changes = mutableListOf<Pair<String, Boolean>>()
        controller.get().setContent {
            SeriesDetailsScreen(
                series, MediaUiState(
                    seriesDetails = details,
                    seriesViewing = seriesViewingState(8, details.episodes, listOf(resume), watched, season),
                ),
                onBack = {}, onEpisodeSelected = { _, episode, restart -> plays += episode.id to restart },
                onSeasonSelected = { season = it },
                onWatchedChanged = { id, seen ->
                    changes += id to seen
                    watched = if (seen) watched + id else watched - id
                },
                onFavoriteToggled = {}, onRetry = {},
            )
        }
        controller.windowFocusChanged(true)
        frame()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf("2" to false, "2" to true), plays)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_RIGHT, wait = false)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("3" to false, plays.last())
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf("3" to true, "3" to false), changes)
        repeat(2) { press(KeyEvent.KEYCODE_DPAD_UP) }
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(1, season)
        press(KeyEvent.KEYCODE_DPAD_UP)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf("2" to false, "2" to true, "3" to false, "2" to false), plays)
    }

    @Test
    fun relatedFilmsOpenTheLastRemoteSelectionAndReturnToThatFilm() {
        val film = MediaItem(1, MediaKind.Movies, "Le départ", "films", null, null, "Aventure", null, null, null, 0)
        val related = (2..11).map { film.copy(id = it, name = "Suite $it") }
        val events = mutableListOf<Int>()
        var showing by mutableStateOf(true)
        controller.get().setContent {
            if (showing) MovieDetailsScreen(
                film, isFavorite = false, onPlay = { events += 1 }, onFavoriteToggled = {}, onRetry = {},
                onBack = {}, related = related, onRelated = { events += it.id },
                returningToRelatedId = events.lastOrNull(), loadFocusDetails = { null },
            )
        }
        controller.windowFocusChanged(true)
        frame()
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        repeat(7) { press(KeyEvent.KEYCODE_DPAD_RIGHT, wait = false) }
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(9), events)
        showing = false
        frame()
        showing = true
        frame()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_UP)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(9, 9, 1), events)
    }

    @Test
    fun searchStartsOnFieldAndLastKeyboardRowSpansPairsOfColumns() {
        val focus = CatalogSearchFocusState()
        var query by mutableStateOf("")
        controller.get().setContent {
            CatalogSearchScreen(
                kind = CatalogSearchKind.Movies, query = query, scopeLabel = "Films",
                results = emptyList<Int>(), resultKey = { it.toString() },
                resultRow = { CatalogSearchResult(it.toString(), "Voyage") }, cardRevision = null,
                onQueryChange = { query = it }, onResultSelected = {}, onKindSelected = {},
                onRetry = {}, onBack = {}, focusState = focus,
                contextualTabs = listOf(ContextualSearchTab(ContextualSearchScope.Everywhere, null)),
                selectedScope = ContextualSearchScope.Everywhere,
            )
        }
        controller.windowFocusChanged(true)
        frame()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("", query)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("A", query)
        repeat(5) { press(KeyEvent.KEYCODE_DPAD_DOWN, wait = false) }
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("A6", query)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("A6 ", query)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("A6", query)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("", query)
    }

    @Test
    fun synopsisKeepsOkOnBackAndReturnsToTheInformationCommandWhenCreditsArrive() {
        val film = MediaItem(
            4, MediaKind.Movies, "Le voyage à travers les montagnes enneigées et les lacs du Nord", "a",
            null, "Premier paragraphe.\n\n" + "Ligne de lecture. ".repeat(120), null, null, null, "mp4", 0,
        )
        var details by mutableStateOf<MovieDetails?>(null)
        val actions = mutableListOf<String>()
        controller.get().setContent {
            MovieDetailsScreen(
                film, isFavorite = false, details = details, onPlay = { actions += "lecture" },
                onFavoriteToggled = { actions += "liste" }, onRetry = {},
                onBack = { actions += "fiche" }, loadFocusDetails = { null },
            )
        }
        controller.windowFocusChanged(true)
        frame()
        repeat(2) { press(KeyEvent.KEYCODE_DPAD_RIGHT) }
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        details = MovieDetails(film, cast = "Alex, Camille, Nathalie, ".repeat(25) + "Sam")
        frame()
        repeat(20) { press(KeyEvent.KEYCODE_DPAD_DOWN, wait = false) }
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        controller.get().onBackPressedDispatcher.onBackPressed()
        frame()
        assertEquals(emptyList<String>(), actions)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf("liste"), actions)
    }

    @Test
    fun latestResumeOpensItsOwnEditionAndLateDetailsDoNotMoveTheRestartAction() {
        val quebec = MediaItem(1, MediaKind.Movies, "Voyage (2023) VFQ", "films", null, null, null, null, null, null, 0)
        val france = quebec.copy(id = 2, name = "Voyage (2023) VFF")
        val resume = PlaybackProgress(LibraryItemKind.Movies, "2", null, france.name, null, null, 2_520_000L, 0L, 12L)
        val versions = listOf(quebec, france)
        var movie by mutableStateOf<MediaItem?>(null)
        var details by mutableStateOf<MovieDetails?>(null)
        var restart: Boolean? = null
        var favorite: Int? = null

        controller.get().setContent {
            val selected = movie
            if (selected == null) {
                MovieVersionMenu(
                    quebec, versions, mapOf("2" to resume), onSelect = { movie = it },
                    onBack = {}, loadFocusDetails = { null },
                )
            } else {
                MovieDetailsScreen(
                    selected, isFavorite = false, progress = resume, details = details, versions = versions,
                    onPlay = { restart = it }, onFavoriteToggled = { favorite = selected.id },
                    onRetry = {}, onBack = {}, loadFocusDetails = { null },
                )
            }
        }
        controller.windowFocusChanged(true)
        frame()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(france, movie)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        details = MovieDetails(france.copy(plot = "Une aventure"), 6_960_000L)
        frame()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(true, restart)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(france.id, favorite)
    }

    @Test
    fun quickDownPressesAndReturnFromDetailsPreserveResultViewportAndKeyboardKey() {
        val focus = CatalogSearchFocusState()
        val results = (1..12).toList()
        var showing by mutableStateOf(true)
        var loading by mutableStateOf(false)
        var query by mutableStateOf("Voyage")
        val opened = mutableListOf<Int>()
        controller.get().setContent {
            if (showing) {
                CatalogSearchScreen(
                    kind = CatalogSearchKind.Movies, query = query, scopeLabel = "En famille",
                    results = results, resultKey = { it.toString() },
                    resultRow = { CatalogSearchResult(it.toString(), "Voyage") }, cardRevision = null,
                    onQueryChange = { query = it }, onResultSelected = { opened += it },
                    onKindSelected = {}, onRetry = {}, onBack = {}, onExpandScope = {},
                    focusState = focus, isLoading = loading,
                )
            }
        }
        controller.windowFocusChanged(true)
        frame()
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        repeat(6) { press(KeyEvent.KEYCODE_DPAD_RIGHT) }
        repeat(6) { press(KeyEvent.KEYCODE_DPAD_DOWN, wait = false) }
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(7), opened)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        val first = focus.firstVisibleIndex
        assertEquals(4, first)
        assertEquals(6, focus.resultIndex)
        showing = false
        frame()
        loading = true
        showing = true
        frame()
        loading = false
        frame()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(7, 7, 7), opened)
        assertEquals(first, focus.firstVisibleIndex)
        assertEquals(6, focus.resultIndex)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("VoyageF", query)
    }

    @Test
    fun shortUpReachesTheFocusedGridAndLongUpOpensSearchWithoutMoving() {
        var moves = 0
        var opened = 0
        controller.get().setContent {
            val item = remember { FocusRequester() }
            val search = remember { FocusRequester() }
            val action = CatalogSearchAction(search, restoreFocus = false, onFocusRestored = {}) { opened++ }
            CompositionLocalProvider(LocalCatalogSearch provides action) {
                Box(Modifier.catalogSearchShortcut()) {
                    Box(
                        Modifier.size(100.dp).focusRequester(item).onPreviewKeyEvent {
                            if (it.key == Key.DirectionUp && it.type == KeyEventType.KeyDown) moves++
                            false
                        }.focusable(),
                    )
                }
            }
            LaunchedEffect(Unit) { item.requestFocus() }
        }
        controller.windowFocusChanged(true)
        frame()
        press(KeyEvent.KEYCODE_DPAD_UP)
        assertEquals(1, moves)
        assertEquals(0, opened)

        val activity = controller.get()
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP))
        assertEquals(1, moves)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ViewConfiguration.getLongPressTimeout().toLong() + 50))
        assertEquals(1, opened)
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_UP))
        assertEquals(1, moves)
        assertEquals(1, opened)

        fun repeatUp(flags: Int, upFlags: Int = 0) {
            val down = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP)
            activity.dispatchKeyEvent(down)
            activity.dispatchKeyEvent(KeyEvent.changeTimeRepeat(down, down.eventTime, 1, flags))
            activity.dispatchKeyEvent(KeyEvent.changeTimeRepeat(down, down.eventTime, 2, flags))
            activity.dispatchKeyEvent(KeyEvent.changeFlags(KeyEvent.changeAction(down, KeyEvent.ACTION_UP), upFlags))
        }
        repeatUp(flags = 0)
        assertEquals(2, moves)
        assertEquals(1, opened)
        repeatUp(flags = 0, upFlags = KeyEvent.FLAG_CANCELED)
        assertEquals(2, moves)
        assertEquals(1, opened)
        repeatUp(flags = KeyEvent.FLAG_LONG_PRESS)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ViewConfiguration.getLongPressTimeout().toLong() + 50))
        assertEquals(2, moves)
        assertEquals(2, opened)
    }

    @Test
    fun scopeCountsCanArriveWhileBrowsingTabsOrResultsWithoutMovingFocus() {
        val focus = CatalogSearchFocusState()
        var section by mutableStateOf(ContextualSearchTab(ContextualSearchScope.Section, null, loading = true))
        var everywhere by mutableStateOf(ContextualSearchTab(ContextualSearchScope.Everywhere, null, loading = true))
        var selected by mutableStateOf(ContextualSearchScope.Filtered)
        val opened = mutableListOf<Int>()
        controller.get().setContent {
            CatalogSearchScreen(
                kind = CatalogSearchKind.Movies, query = "voy", scopeLabel = "Nouveautés",
                results = listOf(1, 2), resultKey = { it.toString() },
                resultRow = { CatalogSearchResult(it.toString(), "Voyage $it") }, cardRevision = null,
                onQueryChange = {}, onResultSelected = { opened += it },
                onKindSelected = {}, onRetry = {}, onBack = {}, focusState = focus,
                contextualTabs = listOf(ContextualSearchTab(ContextualSearchScope.Filtered, 0), section, everywhere),
                selectedScope = selected, onScopeSelected = { selected = it },
            )
        }
        controller.windowFocusChanged(true)
        frame()
        press(KeyEvent.KEYCODE_DPAD_UP)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("Rubrique · …", section.label)
        section = ContextualSearchTab(ContextualSearchScope.Section, 2)
        frame()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(ContextualSearchScope.Section, selected)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        everywhere = ContextualSearchTab(ContextualSearchScope.Everywhere, 11042)
        frame()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(2), opened)
        assertEquals("Partout · 11042", everywhere.label)
        assertEquals("Filtrés · 0", ContextualSearchTab(ContextualSearchScope.Filtered, 0).label)
        assertEquals("Rubrique", ContextualSearchTab(ContextualSearchScope.Section, null).label)
    }

    @Test
    fun partialSearchKeepsResultsAndOffersRetryFromThePoster() {
        var opened: Int? = null
        var retries = 0
        val focus = CatalogSearchFocusState()
        controller.get().setContent {
            CatalogSearchScreen(
                kind = CatalogSearchKind.Live, query = "cin", scopeLabel = "Partout",
                results = listOf(1), resultKey = { it.toString() },
                resultRow = { CatalogSearchResult(it.toString(), "Cinéma") }, cardRevision = null,
                onQueryChange = {}, onResultSelected = { opened = it },
                onKindSelected = {}, onRetry = { retries++ }, onBack = {}, onExpandScope = null,
                focusState = focus, isLoading = false, catalogReadFailed = true,
                contextualTabs = listOf(ContextualSearchTab(ContextualSearchScope.Everywhere, null)),
                selectedScope = ContextualSearchScope.Everywhere,
            )
        }
        controller.windowFocusChanged(true)
        frame()
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(1, opened)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(1, retries)
    }

    @Test
    fun horizontalPreviewCancelsToTheAnchorAndUpReturnsToTheShelf() {
        val titles = (1..16).map { MediaItem(it, MediaKind.Movies, "Titre $it", "", null, null, null, null, null, null, it) }
        var returned = false
        val opened = mutableListOf<Int>()
        var options by mutableStateOf(MediaBrowseOptions())
        val collection = MovieCollection(emptyList(), {}, {}, { returned = true })
        controller.get().setContent {
            CompositionLocalProvider(LocalMovieCollection provides collection) {
                MediaCatalog(
                    MediaKind.Movies, MediaUiState(visibleItems = titles, browseOptions = options), false, {},
                    AppSection.Movies, {}, {}, {}, {}, {}, {}, {},
                    onItemSelected = { item, _ -> opened += item.id }, onListItemSelected = { _, _ -> },
                    loadFocusDetails = { null }, onFavoriteToggled = {}, onResumeSelected = {},
                    browseOptionsAvailable = true, onBrowseOptionsChanged = { options = it },
                )
            }
        }
        controller.windowFocusChanged(true)
        frame()
        repeat(3) { press(KeyEvent.KEYCODE_DPAD_DOWN) }
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(MediaBrowseOrder.Title, options.order)
        controller.get().onBackPressedDispatcher.onBackPressed()
        frame()
        assertEquals(MediaBrowseOrder.Provider, options.order)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(13), opened)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_DPAD_UP)
        assertTrue(returned)
    }

    @Test
    fun mixedCollectionPreviewsEachFormatWithSameNumericIdsAndKeepsTheSearchScope() {
        val movie = MediaItem(1, MediaKind.Movies, "Le film", "", null, null, null, null, "2024", null, 0)
        val series = movie.copy(kind = MediaKind.Series, name = "La série")
        val scopes = mutableListOf<Set<Pair<MediaKind, Int>>?>()
        val opened = mutableListOf<MediaItem>()
        val collection = MovieCollection(
            listOf(movie, series), { opened += it }, {}, {},
            onFilteredItems = { scopes += it },
        )
        controller.get().setContent {
            CompositionLocalProvider(LocalMovieCollection provides collection) {
                MediaCatalog(
                    MediaKind.Movies, MediaUiState(visibleItems = listOf(movie)), false, {},
                    AppSection.Movies, {}, {}, {}, {}, {}, {}, {},
                    onItemSelected = { _, _ -> error("The exact collection handles navigation") },
                    onListItemSelected = { _, _ -> }, loadFocusDetails = { null },
                    onFavoriteToggled = {}, onResumeSelected = {}, browseOptionsAvailable = true,
                )
            }
        }
        controller.windowFocusChanged(true)
        fun awaitScope(count: Int) {
            val until = System.nanoTime() + 2_000_000_000L
            while (scopes.size < count && System.nanoTime() < until) frame()
            assertEquals(count, scopes.size)
            frame()
        }
        awaitScope(1)
        assertNull(scopes.last())
        press(KeyEvent.KEYCODE_DPAD_UP)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitScope(2)
        assertEquals(setOf(movie.collectionKey), scopes.last())
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitScope(3)
        assertEquals(setOf(series.collectionKey), scopes.last())
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(series), opened)
        press(KeyEvent.KEYCODE_DPAD_UP)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitScope(4)
        assertNull(scopes.last())
    }

    @Test
    fun removedLetterDoesNotJumpWhenTheCatalogueRefreshes() {
        val titles = (1..16).map { MediaItem(it, MediaKind.Movies, "Titre $it", "", null, null, null, null, null, null, it) }
        var facets by mutableStateOf(MediaBrowseFacets(letterPositions = mapOf("A" to 0, "B" to 12)))
        var opened: Int? = null
        controller.get().setContent {
            MediaCatalog(
                MediaKind.Movies, MediaUiState(
                    visibleItems = titles, browseOptions = MediaBrowseOptions(order = MediaBrowseOrder.Title),
                    browseFacets = facets,
                ), false, {}, AppSection.Movies, {}, {}, {}, {}, {}, {}, {},
                onItemSelected = { item, _ -> opened = item.id }, onListItemSelected = { _, _ -> },
                loadFocusDetails = { null }, onFavoriteToggled = {}, onResumeSelected = {}, browseOptionsAvailable = true,
            )
        }
        controller.windowFocusChanged(true)
        frame()
        press(KeyEvent.KEYCODE_DPAD_UP)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        facets = MediaBrowseFacets()
        frame()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertNull(opened)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(1, opened)
    }

    @Test
    fun pendingPagedSortDisplaysNewCardsBeforeOkAndBackCancels() {
        val titles = (1..40).map { MediaItem(it, MediaKind.Movies, "Titre $it", "", null, null, null, null, null, null, it) }
        val original = MediaUiState(
            visibleItems = titles, movieNavigation = PageNavigation(0, 78_793, false, true, false) { _, _ -> },
        )
        var catalogue by mutableStateOf(original)
        var requested = MediaBrowseOptions()
        val loaded = mutableListOf<Int>()
        controller.get().setContent {
            CompositionLocalProvider(LocalMediaCardLoader provides { _, id -> loaded += id; null }) {
                MediaCatalog(
                    MediaKind.Movies, catalogue, false, {}, AppSection.Movies, {}, {}, {}, {}, {}, {}, {},
                    onItemSelected = { _, _ -> }, onListItemSelected = { _, _ -> }, loadFocusDetails = { null },
                    onFavoriteToggled = {}, onResumeSelected = {}, browseOptionsAvailable = true,
                    onBrowseOptionsChanged = { requested = it },
                )
            }
        }
        controller.windowFocusChanged(true)
        frame()
        press(KeyEvent.KEYCODE_DPAD_UP)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(MediaBrowseOrder.Title, requested.order)
        assertTrue(loaded.isEmpty())
        catalogue = MediaUiState(visibleItems = titles.reversed(), browseOptions = requested)
        frame()
        assertEquals((29..40).toSet(), loaded.toSet())
        controller.get().onBackPressedDispatcher.onBackPressed()
        frame()
        assertEquals(MediaBrowseOrder.Provider, requested.order)
    }

    @Test
    fun themeKeepsTheGridAtReferenceCoordinatesAndDoesNotReloadPagedCards() {
        val titles = (1..13).map { MediaItem(it, MediaKind.Movies, "Titre $it", "", null, null, null, null, null, null, it) }
        var loaded = 0
        controller.get().setContent {
            com.popcorn.live.ui.theme.PopcornTheme {
                CompositionLocalProvider(LocalMediaCardLoader provides { _, _ -> loaded++; null }) {
                    MediaCatalog(
                        MediaKind.Movies, MediaUiState(
                            visibleItems = titles, movieNavigation = PageNavigation(0, 78_793, false, true, false) { _, _ -> },
                        ), false, {}, AppSection.Movies, {}, {}, {}, {}, {}, {}, {},
                        onItemSelected = { _, _ -> }, onListItemSelected = { _, _ -> }, loadFocusDetails = { null },
                        onFavoriteToggled = {}, onResumeSelected = {},
                    )
                }
            }
        }
        controller.windowFocusChanged(true)
        frame()
        val root = controller.get().window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        val tile = bitmap.getPixel(360, 221)
        val starts = (201..600).filter { bitmap.getPixel(360, it) == tile && bitmap.getPixel(360, it - 1) != tile }
        assertEquals(listOf(212, 356, 499), starts)
        for (start in starts) {
            assertTrue(android.graphics.Color.blue(bitmap.getPixel(360, start + 126)) < 20)
            assertTrue(android.graphics.Color.blue(bitmap.getPixel(360, start + 127)) >= 20)
        }
        assertEquals(tile, bitmap.getPixel(1223, 221))
        assertTrue(tile != bitmap.getPixel(1230, 221))
        bitmap.recycle()
        assertEquals(0, loaded)
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-tvdpi")
    fun tvDensityKeepsTheFourByThreeGridAndFocusInsideThePosterBounds() {
        val titles = (1..13).map { MediaItem(it, MediaKind.Movies, "Film $it", "", null, null, null, null, null, null, it) }
        val opened = mutableListOf<Pair<Int, Rect>>()
        controller.get().setContent {
            com.popcorn.live.ui.theme.PopcornTheme {
                MediaCatalog(
                    MediaKind.Movies, MediaUiState(visibleItems = titles), false, {}, AppSection.Movies,
                    {}, {}, {}, {}, {}, {}, {},
                    onItemSelected = { item, bounds -> opened += item.id to checkNotNull(bounds) },
                    onListItemSelected = { _, _ -> }, loadFocusDetails = { null }, onFavoriteToggled = {}, onResumeSelected = {},
                )
            }
        }
        controller.windowFocusChanged(true)
        frame()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        repeat(3) { press(KeyEvent.KEYCODE_DPAD_RIGHT) }
        repeat(2) { press(KeyEvent.KEYCODE_DPAD_DOWN) }
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(1, 12), opened.map { it.first })
        val first = opened.first().second
        val last = opened.last().second
        val root = controller.get().window.decorView
        val scale = root.width / 1280f
        assertEquals(280.32f * scale, first.width, 1f)
        assertEquals(126.976f * scale, first.height, 1f)
        assertEquals(first.width, last.width, 1f)
        assertEquals(first.height, last.height, 1f)
        assertEquals(3 * 296.704f * scale, last.left - first.left, 1f)
        assertEquals(2 * 143.36f * scale, last.top - first.top, 1f)
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        assertEquals(CinemaFocus.toArgb(), bitmap.getPixel(last.center.x.toInt(), last.top.toInt() + 1))
        assertTrue(CinemaFocus.toArgb() != bitmap.getPixel(first.center.x.toInt(), first.top.toInt() + 1))
        bitmap.recycle()
    }
}
