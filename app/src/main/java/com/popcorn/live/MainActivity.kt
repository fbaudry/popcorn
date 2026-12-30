package com.popcorn.live

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.MediaCatalogRepository
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.config.LivePreviewMode
import com.popcorn.live.ui.config.ConfigScreen
import com.popcorn.live.ui.config.ConfigViewModel
import com.popcorn.live.ui.components.CatalogSearchAction
import com.popcorn.live.ui.components.CatalogSearchKind
import com.popcorn.live.ui.components.CatalogSearchHost
import com.popcorn.live.ui.components.ContextualSearchMatch
import com.popcorn.live.ui.components.ContextualSearchScope
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.navigation.TvNavigation
import com.popcorn.live.ui.home.HomeScreen
import com.popcorn.live.ui.home.HomeShelf
import com.popcorn.live.ui.home.ticketRuntime
import com.popcorn.live.ui.media.LocalMovieCollection
import com.popcorn.live.ui.navigation.shelfCollection
import com.popcorn.live.ui.navigation.mediaKeys
import com.popcorn.live.ui.navigation.predicate
import com.popcorn.live.ui.theme.TvCanvas
import com.popcorn.live.ui.home.HomeMedia
import com.popcorn.live.ui.home.HomeCard
import com.popcorn.live.ui.home.Mood
import com.popcorn.live.ui.media.MediaBrowseOptions
import com.popcorn.live.ui.home.homeMedia
import com.popcorn.live.ui.home.rememberHomePreviewFrame
import com.popcorn.live.user.UserLibraryRepository
import com.popcorn.live.ui.live.ChannelLogoColors
import com.popcorn.live.ui.live.LiveChannelPreview
import com.popcorn.live.ui.live.LivePreviewPlayback
import com.popcorn.live.ui.live.LivePreviewRequest
import com.popcorn.live.ui.live.LiveScreen
import com.popcorn.live.ui.live.LiveGuideAnchor
import com.popcorn.live.ui.live.LiveUiState
import com.popcorn.live.ui.live.LiveViewModel
import com.popcorn.live.ui.live.LocalChannelLogoColors
import com.popcorn.live.ui.live.rememberProgrammeClock
import com.popcorn.live.ui.live.programmeTimeRange
import com.popcorn.live.ui.player.PlayerProgramInfo
import com.popcorn.live.ui.media.LocalMediaCardLoader
import com.popcorn.live.ui.media.MediaScreen
import com.popcorn.live.ui.media.MoviesViewModel
import com.popcorn.live.ui.media.MovieDetailsViewModel
import com.popcorn.live.ui.media.SeriesViewModel
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.CatalogPages
import com.popcorn.live.ui.navigation.CatalogSessionViewModel
import com.popcorn.live.ui.navigation.WarmCatalogOnStartup
import com.popcorn.live.ui.navigation.playbackQueue
import com.popcorn.live.ui.navigation.withLiveSource
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.ui.player.EpisodeControls
import com.popcorn.live.ui.media.episodeDisplayTitle
import com.popcorn.live.ui.media.episodeLabel
import com.popcorn.live.ui.player.LiveRemoteInputState
import com.popcorn.live.ui.player.LiveCatalogueOffer
import com.popcorn.live.ui.player.LiveChannelControls
import com.popcorn.live.ui.player.LiveZapChannel
import com.popcorn.live.ui.player.LocalPremiere
import com.popcorn.live.ui.player.PlaybackViewModel
import com.popcorn.live.ui.player.PlayerScreen
import com.popcorn.live.ui.onboarding.PremiereScreen
import com.popcorn.live.ui.onboarding.PremiereFeedback
import com.popcorn.live.ui.onboarding.HomeRankingHistory
import com.popcorn.live.ui.onboarding.PremiereSession
import com.popcorn.live.ui.onboarding.discoveryLanguage
import com.popcorn.live.ui.onboarding.premiereSport
import com.popcorn.live.ui.home.CategoryVisits
import com.popcorn.live.ui.home.LocalCategoryDirectory
import com.popcorn.live.ui.home.rememberCategoryDirectory
import com.popcorn.live.ui.home.rememberCategoryShelves
import com.popcorn.live.ui.onboarding.PremiereOptions
import com.popcorn.live.ui.onboarding.rememberPersonalMedia
import com.popcorn.live.ui.onboarding.rememberPremierePage
import com.popcorn.live.ui.onboarding.rememberStations
import com.popcorn.live.ui.onboarding.viewerStations
import com.popcorn.live.ui.profile.LocalCatalogProfile
import com.popcorn.live.user.ProfileTheme
import com.popcorn.live.ui.profile.ProfileHost
import com.popcorn.live.ui.settings.SettingsScreen
import com.popcorn.live.ui.settings.UpdateDialog
import com.popcorn.live.ui.startup.CatalogEntry
import com.popcorn.live.ui.startup.StartupTransition
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.PopcornTheme
import com.popcorn.live.update.AppRelease
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val configViewModel by viewModels<ConfigViewModel> {
        val container = (application as PopcornApplication).container
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return ConfigViewModel(
                    configRepository = container.xtreamConnectionConfigRepository,
                    saveConfig = container::saveXtreamConnectionConfig,
                    discoverKing365 = container.discoverKing365,
                ) as T
            }
        }
    }

    private val catalogSession by viewModels<CatalogSessionViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PopcornTheme {
                val container = (application as PopcornApplication).container
                val services by container.services.collectAsStateWithLifecycle()
                val configState by configViewModel.uiState.collectAsStateWithLifecycle()
                val previewMode by container.livePreviewPreferences.mode.collectAsStateWithLifecycle()
                var availableUpdate by remember { mutableStateOf<AppRelease?>(null) }
                var updateHandled by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    try {
                        availableUpdate = container.updates.check(manual = false)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // Only an explicit check in Settings should surface network errors.
                    }
                }
                val coldStartAccount = remember { services?.accountKey }
                LaunchedEffect(Unit) {
                    withContext(Dispatchers.IO) {
                        // Upgrades can still contain the retired integration's token and metadata.
                        getSharedPreferences("popcorn_tmdb", MODE_PRIVATE).edit().clear().apply()
                        getSharedPreferences("popcorn_tmdb_cache", MODE_PRIVATE).edit().clear().apply()
                    }
                }
                val activeServices = services
                if (activeServices != null) {
                    key(activeServices.accountKey) {
                        var showSettings by rememberSaveable { mutableStateOf(false) }
                        var startupFinished by rememberSaveable { mutableStateOf(false) }
                        val sync = activeServices.initialSync
                        var attempt by remember(sync) { mutableIntStateOf(0) }
                        LaunchedEffect(sync, attempt) { sync.prepare() }
                        ProfileHost(
                            services = activeServices,
                            session = catalogSession,
                            settingsOpen = showSettings,
                        ) { catalog, profilePickerOpen ->
                            if (!startupFinished && profilePickerOpen) return@ProfileHost
                            val profiles = checkNotNull(LocalCatalogProfile.current)
                            val premiere = catalog.premiere
                            LaunchedEffect(catalog) {
                                if (premiere.selection == null) {
                                    showSettings = false
                                    premiere.open(profiles.profile)
                                }
                            }
                            val onboarding = premiere.flow != null || premiere.selection == null
                            CatalogEntry(
                                sync = sync,
                                coldStart = coldStartAccount == activeServices.accountKey,
                                finished = startupFinished,
                                onRetry = { attempt++ },
                                onFinished = { startupFinished = true },
                            ) { startup ->
                                WarmCatalogOnStartup(catalog)
                                val liveState by catalog.live.uiState.collectAsStateWithLifecycle()
                                PopcornAppContent(
                                    startup = startup,
                                    navigation = catalog.navigation,
                                    premiere = premiere,
                                    liveViewModel = catalog.live,
                                    liveState = liveState,
                                    moviesViewModelProvider = { catalog.movies },
                                    movieDetailsViewModelProvider = { catalog.movieDetails },
                                    seriesViewModelProvider = { catalog.series },
                                    playbackViewModel = catalog.playback,
                                    mediaCatalogRepository = catalog.services.mediaCatalogRepository,
                                    library = catalog.library,
                                    modalOpen = showSettings || onboarding || (availableUpdate != null && !updateHandled),
                                    onOpenSettings = { showSettings = true },
                                    homeUpdate = {
                                        if (!onboarding && !showSettings && !updateHandled) {
                                            availableUpdate?.let { release ->
                                                UpdateDialog(container.updates, release) { updateHandled = true }
                                            }
                                        }
                                    },
                                    previewMode = previewMode,
                                    profilePickerOpen = profilePickerOpen || onboarding,
                                )
                            }
                            if (showSettings && !profilePickerOpen && !onboarding) {
                                val popcornCategories by catalog.popcornCategories.collectAsStateWithLifecycle()
                                SettingsScreen(
                                    onManageProfiles = profiles.open,
                                    onPremiere = {
                                        showSettings = false
                                        premiere.open(profiles.profile, review = true)
                                    },
                                    profileName = profiles.profile?.name,
                                    popcornCategories = popcornCategories,
                                    onCategoriesChanged = catalog::setPopcornCategories,
                                    updates = container.updates,
                                    onUpdateOpened = { updateHandled = true },
                                    onSignOut = {
                                        withContext(NonCancellable) {
                                            configViewModel.clearDraft()
                                            container.disconnectXtream()
                                            catalogSession.activate(activeServices, null)
                                        }
                                    },
                                    onBack = { showSettings = false },
                                )
                            }
                        }
                    }
                }

                val configForm: @Composable () -> Unit = {
                    ConfigScreen(
                        state = configState,
                        onChooseSubscription = configViewModel::chooseSubscription,
                        onBaseUrlChanged = configViewModel::onBaseUrlChanged,
                        onUsernameChanged = configViewModel::onUsernameChanged,
                        onPasswordChanged = configViewModel::onPasswordChanged,
                        onSave = configViewModel::save,
                        onCancel = configViewModel::cancelEdit,
                    )
                }
                if (activeServices == null) {
                    configForm()
                } else if (configState.isEditing) {
                    Dialog(
                        onDismissRequest = configViewModel::cancelEdit,
                        properties = DialogProperties(
                            dismissOnClickOutside = false,
                            usePlatformDefaultWidth = false,
                        ),
                        content = configForm,
                    )
                }
            }
        }
    }
}

@Composable
private fun PopcornAppContent(
    navigation: TvNavigation,
    startup: StartupTransition?,
    premiere: PremiereSession,
    liveViewModel: LiveViewModel,
    liveState: LiveUiState,
    moviesViewModelProvider: () -> MoviesViewModel,
    movieDetailsViewModelProvider: () -> MovieDetailsViewModel,
    seriesViewModelProvider: () -> SeriesViewModel,
    playbackViewModel: PlaybackViewModel,
    mediaCatalogRepository: MediaCatalogRepository,
    library: UserLibraryRepository,
    modalOpen: Boolean,
    onOpenSettings: () -> Unit,
    homeUpdate: @Composable () -> Unit,
    previewMode: LivePreviewMode,
    profilePickerOpen: Boolean,
) {
    var selectedSection by navigation::selectedSection
    val catalogStates = rememberSaveableStateHolder()
    var guideAnchor by remember { mutableStateOf<LiveGuideAnchor?>(null) }
    var homeGuideOpen by rememberSaveable { mutableStateOf(false) }
    var detailsFromHome by navigation::detailsFromHome
    var homeVisit by rememberSaveable { mutableIntStateOf(0) }
    var recent by remember { mutableStateOf(emptyList<Int>()) }
    LaunchedEffect(liveState.lastLiveChannel) {
        liveState.lastLiveChannel?.streamId?.let { id ->
            recent = (listOf(id) + recent.filterNot { it == id }).take(8)
        }
    }
    val viewer = premiere.selection
    val country = viewer?.prefs?.firstOrNull()?.let { PremiereOptions.prefChoices.first().getOrNull(it) }
    LaunchedEffect(liveViewModel, country) { liveViewModel.setViewerCountry(country) }
    var pinsFirst by remember(premiere) { mutableStateOf(false) }
    var opinion by remember(premiere) { mutableStateOf<MediaItem?>(null) }
    val candidates = rememberStations(liveState, viewer).orEmpty()
    val homeChannels = remember(
        liveState.allChannels, liveState.channelsById, liveState.sourcesByStreamId, liveState.lastLiveChannel,
        liveState.nationalChannels, recent, viewer?.channels, candidates, pinsFirst,
    ) {
        viewerStations(liveState, recent, viewer, candidates, pinsFirst)
    }
    // Casting uses the active draft. Moving focus or voting must not re-read the catalogue.
    val language = (premiere.flow?.draft ?: viewer)?.discoveryLanguage ?: 0
    val homeContent = remember(mediaCatalogRepository, library, language) {
        homeMedia(mediaCatalogRepository, library, language)
    }
    val sample by homeContent.collectAsStateWithLifecycle(initialValue = HomeMedia())
    val directory = rememberCategoryDirectory(mediaCatalogRepository)
    val categories = directory.names
    val homeHistory = remember(premiere, homeVisit, viewer?.learning) { HomeRankingHistory(premiere) }
    val rankingViewer = homeHistory.viewer
    val categoryRows = rememberCategoryShelves(mediaCatalogRepository, directory, rankingViewer)
    val categoryVisits = remember(mediaCatalogRepository, premiere) { CategoryVisits() }
    val (homeMedia, homeMoods) = rememberPersonalMedia(sample, rankingViewer, categories)
    val homeWindow = remember { mutableStateOf<Rect?>(null) }
    val programmeGuides by liveViewModel.programmeGuides.collectAsStateWithLifecycle()
    val sportsPosters by liveViewModel.sportsPosters.collectAsStateWithLifecycle()
    val playback by playbackViewModel.selectedPlayback.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(playbackViewModel) {
        playbackViewModel.resumeSaveFailures.collect {
            Toast.makeText(context, "Sauvegarde impossible. La reprise peut rester à sa position précédente.", Toast.LENGTH_LONG).show()
        }
    }
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    var previewRequest by remember { mutableStateOf<LivePreviewRequest?>(null) }
    var readyPreview by remember { mutableStateOf<LivePreviewPlayback?>(null) }
    var catalogueOpenedFromLive by navigation::catalogueOpenedFromLive
    var liveOriginSection by rememberSaveable { mutableStateOf(AppSection.Live) }
    var liveQueue by remember { mutableStateOf<List<LiveChannel>>(emptyList()) }
    var searchFromLivePlayer by navigation::searchFromLivePlayer
    var shelfSnapshot by navigation::shelfSnapshot
    var mixedDetails by navigation::mixedDetails
    var shelfTitle by navigation::shelfTitle
    var shelfMood by navigation::shelfMood
    var shelfMenu by navigation::shelfMenu
    var filteredKeys by navigation::filteredKeys
    val displayedSection = if (navigation.search.inDetails) navigation.search.section ?: selectedSection else mixedDetails ?: selectedSection
    val searchTrigger = remember { FocusRequester() }
    var restoreSearchTrigger by remember { mutableStateOf(false) }
    val searchVisible = navigation.search.section != null && !navigation.search.inDetails && playback == null
    LaunchedEffect(profilePickerOpen, searchVisible) {
        if (profilePickerOpen || searchVisible) previewRequest = null
    }
    fun beginSearch(
        shortcut: Boolean,
        origin: AppSection = selectedSection,
        scopedMenu: String? = null,
        scopedLabel: String? = null,
        source: HomeShelf? = null,
    ) {
        val fromItem = when (displayedSection) {
            AppSection.Movies -> movieDetailsViewModelProvider().uiState.value.movie
            AppSection.Series -> seriesViewModelProvider().uiState.value.selectedSeries
            else -> null
        }
        navigation.openSearch(fromItem)
        val collection = source ?: shelfSnapshot?.takeIf {
            shelfTitle != null && scopedMenu == null && (origin == AppSection.Movies || origin == AppSection.Series)
        }
        navigation.search.keys = collection?.mediaKeys()
        navigation.search.filteredKeys = filteredKeys.takeIf { source == null && navigation.search.keys != null }
        navigation.search.mediaKindScope = source == null && scopedMenu != null && origin in listOf(AppSection.Movies, AppSection.Series)
        navigation.search.focus.reset()
        navigation.search.query = ""
        navigation.search.inDetails = false
        navigation.search.mood = Mood.Any
        navigation.search.origin = origin
        navigation.search.section = origin
        navigation.search.shortcut = shortcut
        navigation.search.menu = CatalogMenuIds.ALL
        navigation.search.language = null
        navigation.search.label = ""
        navigation.search.filtered = false
        when (origin) {
            AppSection.Home -> {
                navigation.search.menu = scopedMenu ?: CatalogMenuIds.ALL
                navigation.search.label = scopedLabel.orEmpty()
            }
            AppSection.Live -> {
                navigation.search.menu = scopedMenu ?: liveState.selectedMenuItemId
                val label = scopedLabel ?: liveState.menuItems.firstOrNull { it.id == navigation.search.menu }?.title.orEmpty()
                navigation.search.label = label.ifBlank { "Direct" }
                navigation.search.filtered = navigation.search.menu != CatalogMenuIds.ALL
            }
            AppSection.Movies, AppSection.Series -> {
                val viewModel = if (origin == AppSection.Movies) moviesViewModelProvider() else seriesViewModelProvider()
                val state = viewModel.uiState.value
                navigation.search.menu = scopedMenu ?: if (viewModel.isBrowsingResume) CatalogMenuIds.RESUME else state.selectedMenuItemId
                navigation.search.language = state.selectedLanguage.takeIf { scopedMenu == null }
                navigation.search.label = scopedLabel ?: if (navigation.search.menu == CatalogMenuIds.RESUME) "À reprendre" else {
                    val kind = if (origin == AppSection.Movies) MediaKind.Movies else MediaKind.Series
                    directory.find(kind, CatalogMenuIds.categoryId(navigation.search.menu))?.label
                        ?: state.menuItems.firstOrNull { it.id == navigation.search.menu }?.title.orEmpty()
                }
                navigation.search.filtered = if (scopedMenu != null) false else {
                    navigation.search.language != null || (navigation.search.menu != CatalogMenuIds.RESUME && state.browseFilteredIds != null)
                }
            }
        }
        if (navigation.search.keys != null) {
            navigation.search.origin = AppSection.Home
            navigation.search.menu = CatalogMenuIds.ALL
            navigation.search.label = collection?.title.orEmpty()
            navigation.search.language = null
            navigation.search.filtered = navigation.search.filteredKeys != null
        }
        navigation.search.scope = when {
            origin == AppSection.Home && scopedLabel == null && navigation.search.keys == null -> ContextualSearchScope.Everywhere
            navigation.search.filtered -> ContextualSearchScope.Filtered
            else -> ContextualSearchScope.Section
        }
    }
    val openSearch = CatalogSearchAction(
        focus = searchTrigger,
        restoreFocus = restoreSearchTrigger && !searchVisible && playback == null,
        onFocusRestored = { restoreSearchTrigger = false },
        openScoped = { kind, menu, label ->
            val origin = when (kind) {
                CatalogSearchKind.Live -> AppSection.Live
                CatalogSearchKind.Movies -> AppSection.Movies
                CatalogSearchKind.Series -> AppSection.Series
            }
            beginSearch(shortcut = true, origin = origin, scopedMenu = menu, scopedLabel = label)
        },
        openWithShortcut = { beginSearch(shortcut = true) },
    ) { beginSearch(shortcut = false) }
    val closeSearch: () -> Unit = {
        val restore = !navigation.search.shortcut
        val from = navigation.closeSearch()
        if (from != null) {
            if (from.kind == MediaKind.Movies) {
                val model = movieDetailsViewModelProvider()
                if (model.uiState.value.movie?.id != from.id) model.selectMovie(from)
            } else {
                val model = seriesViewModelProvider()
                if (model.uiState.value.selectedSeries?.id != from.id) model.onSeriesSelected(from)
            }
        } else if (searchFromLivePlayer) {
            searchFromLivePlayer = false
            playbackViewModel.restoreLivePlayback()
        } else {
            restoreSearchTrigger = restore
        }
    }

    fun startLive(channel: LiveChannel, global: Boolean = false) {
        pinsFirst = false
        liveOriginSection = selectedSection
        liveQueue = liveState.playbackQueue(channel, global)
        playbackViewModel.selectLiveChannel(channel)
    }

    val onSectionSelected: (AppSection) -> Unit = selectTab@{ section ->
        if (section == selectedSection) return@selectTab
        val previousSection = selectedSection
        if (section == AppSection.Home && !detailsFromHome && shelfTitle == null) homeVisit++
        mixedDetails = null
        if (section == AppSection.Home || section == AppSection.Live) {
            shelfTitle = null
            filteredKeys = null
            shelfMood = Mood.Any
            shelfMenu = CatalogMenuIds.ALL
        }
        if (section != AppSection.Live) homeGuideOpen = false
        detailsFromHome = false
        previewRequest = null
        selectedSection = section
        catalogueOpenedFromLive = false
        playbackViewModel.clearParkedLivePlayback()
        playbackViewModel.closePlayback()
        if (previousSection == AppSection.Series && section != AppSection.Series) {
            seriesViewModelProvider().clearSeriesSelection()
        }
        if (previousSection == AppSection.Movies && section != AppSection.Movies) {
            movieDetailsViewModelProvider().clearSelection()
        }
    }

    fun updateShelfFilters(options: MediaBrowseOptions) {
        if (shelfMood != Mood.Any && options.shelfGenres.isEmpty()) {
            shelfMood = Mood.Any
            shelfTitle = null
        }
    }

    fun openShelfSection(destination: AppSection) {
        if (destination == selectedSection) return
        if (destination == AppSection.Movies || destination == AppSection.Series) {
            val model = if (destination == AppSection.Movies) moviesViewModelProvider() else seriesViewModelProvider()
            model.setBrowseOptions(MediaBrowseOptions(shelfGenres = shelfMood.genreAliases))
            model.selectLanguage(null)
            model.onSearchChanged("")
            val sameCategory = shelfSnapshot?.section == destination && CatalogMenuIds.categoryId(shelfMenu) != null
            model.onMenuItemSelected(if (sameCategory || shelfMenu == CatalogMenuIds.FAVORITES) shelfMenu else CatalogMenuIds.ALL)
        }
        onSectionSelected(destination)
    }

    // Registered before guide and detail callbacks so Back closes the innermost surface first.
    BackHandler(
        enabled = selectedSection != AppSection.Home && playback == null &&
            navigation.search.section == null && !profilePickerOpen && !catalogueOpenedFromLive,
    ) { onSectionSelected(AppSection.Home) }

    val returnAfterDetails: () -> Unit = {
        if (mixedDetails != null) {
            mixedDetails = null
        } else if (detailsFromHome) {
            onSectionSelected(AppSection.Home)
        } else if (catalogueOpenedFromLive) {
            catalogueOpenedFromLive = false
            selectedSection = liveOriginSection
            playbackViewModel.restoreLivePlayback()
        }
    }

    val selectedPlayback = playback
    val liveRemoteInput = remember(selectedPlayback != null) { LiveRemoteInputState() }
    val fullscreenPreview = readyPreview?.takeIf {
        selectedPlayback != null && it.fullscreenKey == selectedPlayback.content.key
    }
    // The muted Home background and Live previews share one native player and one decoder.
    val backgroundId = homeChannels.firstOrNull()?.streamId
    val atHome = displayedSection == AppSection.Home
    val inCollection = shelfTitle != null && !navigation.search.inDetails &&
        (displayedSection == AppSection.Movies || displayedSection == AppSection.Series)
    // The rails and dashboard share the Home route. Only the dashboard exposes the video
    // window. Leave an existing surface attached until the slide has finished, but never
    // start a decoder behind the rails when returning from a movie collection.
    val frame = rememberHomePreviewFrame(
        homeWindow, backgroundId, readyPreview?.request?.streamId, atHome, inCollection,
    )
    val homePreview = if (
        frame != null && startup == null && !searchVisible && !profilePickerOpen &&
        !modalOpen && previewMode != LivePreviewMode.Off && backgroundId != null &&
        lifecycleState.isAtLeast(Lifecycle.State.RESUMED) && readyPreview?.fullscreenKey == null
    ) {
        LivePreviewRequest(backgroundId, "", frame, frame)
    } else null
    val activePreview = if (selectedPlayback != null) {
        fullscreenPreview?.request
    } else {
        // The click marks the player before Compose observes the new playback selection.
        readyPreview?.takeIf {
            it.fullscreenKey != null && it.fullscreenKey == playbackViewModel.selectedPlayback.value?.content?.key
        }?.request ?: homePreview ?: previewRequest.takeIf {
            selectedSection == AppSection.Live && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
        }
    }
    val mediaCardLoader = remember(mediaCatalogRepository) { mediaCatalogRepository::item }
    CompositionLocalProvider(
        LocalCategoryDirectory provides directory,
        LocalPremiere provides viewer,
        LocalCatalogSearch provides openSearch,
        LocalChannelLogoColors provides remember(liveViewModel) { ChannelLogoColors() },
        LocalMediaCardLoader provides mediaCardLoader,
    ) {
    val catalogInput = if (startup != null) Modifier.clearAndSetSemantics { } else Modifier
    // Keep the real mosaic laid out while the opaque wizard owns the screen.
    // Resume drawing on the first frame of the closing fade.
    Box(Modifier.fillMaxSize().drawWithContent {
        if (premiere.flow?.leaving != false) drawContent()
    }.background(Color.Black).then(catalogInput)) {
        // Keep the video surface mounted at the same position in the composition on OK.
        if (activePreview != null) {
            key(activePreview.streamId, homePreview != null || fullscreenPreview != null && atHome) {
                LiveChannelPreview(
                    request = activePreview,
                    urls = playbackViewModel.liveUrlsFor(activePreview.streamId),
                    mode = when {
                        fullscreenPreview != null -> fullscreenPreview.mode
                        homePreview != null -> LivePreviewMode.Muted
                        readyPreview?.fullscreenKey != null -> readyPreview?.mode ?: previewMode
                        else -> previewMode
                    },
                    fullscreen = fullscreenPreview != null,
                    remoteInput = liveRemoteInput,
                    onReadyChanged = { preview, isReady ->
                        if (isReady) readyPreview = preview
                        else if (readyPreview === preview) readyPreview = null
                    },
                    onFullscreenReached = {},
                    modifier = Modifier.zIndex(when {
                        fullscreenPreview != null -> 0f
                        homePreview != null -> -2f
                        else -> 1f
                    }),
                )
            }
        }

        if (selectedPlayback != null) {
            // Snapshot at launch, before last-played can change Favorites or the search results.
            val playQueue = liveQueue.ifEmpty { listOfNotNull(selectedPlayback.liveChannel) }
            val liveChannelControls = selectedPlayback.liveChannelId?.let { streamId ->
                val guide = programmeGuides[streamId]
                val now = rememberProgrammeClock(guide)
                LaunchedEffect(streamId, now / 60_000) { liveViewModel.loadProgrammes(streamId) }
                val currentProgramme = remember(guide, now) { guide?.now(now) }
                val match = if (currentProgramme != null &&
                    selectedPlayback.suppressedCatalogueProgrammeStart != currentProgramme.startAtMillis
                ) {
                    val matchFlow = remember(playbackViewModel, currentProgramme.title) {
                        playbackViewModel.programmeMatch(currentProgramme.title)
                    }
                    key(streamId, currentProgramme.startAtMillis, currentProgramme.title) {
                        matchFlow.collectAsStateWithLifecycle(initialValue = null).value
                    }
                } else {
                    null
                }
                val offer = if (match != null && currentProgramme != null) {
                    LiveCatalogueOffer(match, currentProgramme) {
                        val latestProgramme = liveViewModel.programmeGuides.value[streamId]?.now(System.currentTimeMillis())
                        if (
                            latestProgramme != null &&
                            latestProgramme.startAtMillis == currentProgramme.startAtMillis &&
                            latestProgramme.title == currentProgramme.title &&
                            playbackViewModel.selectedPlayback.value?.content?.key == selectedPlayback.content.key &&
                            playbackViewModel.parkLivePlayback(currentProgramme.startAtMillis)
                        ) {
                            catalogueOpenedFromLive = true
                            when (match.kind) {
                                MediaKind.Movies -> {
                                    selectedSection = AppSection.Movies
                                    val synopsis = match.plot?.takeIf(String::isNotBlank)
                                        ?: latestProgramme.description?.takeIf(String::isNotBlank)
                                    movieDetailsViewModelProvider().selectMovie(match.copy(plot = synopsis))
                                }
                                MediaKind.Series -> {
                                    selectedSection = AppSection.Series
                                    seriesViewModelProvider().onSeriesSelected(match)
                                }
                            }
                            playbackViewModel.closePlayback()
                        }
                    }
                } else {
                    null
                }
                val favorites = remember(liveState.favoriteChannelIds, liveState.allChannels, liveState.sourcesByStreamId) {
                    if (liveState.favoriteChannelIds.isEmpty()) emptyList() else {
                        liveState.allChannels.filter { liveState.favoriteSourceId(it.streamId) != null }
                    }
                }
                LiveChannelControls(
                    favorites = remember(favorites, programmeGuides, now) {
                        favorites.map { channel ->
                            LiveZapChannel(channel.streamId, channel.name, channel.streamIcon,
                                programmeGuides[channel.streamId]?.now(now)?.title)
                        }
                    },
                    onFavoriteSelected = { id ->
                        favorites.firstOrNull { it.streamId == id }?.let { startLive(it, global = true) }
                    },
                    canChangeChannel = playQueue.size > 1,
                    onPreviousChannel = { playbackViewModel.switchLiveChannel(-1, playQueue) },
                    onNextChannel = { playbackViewModel.switchLiveChannel(1, playQueue) },
                    currentProgram = currentProgramme?.let {
                        PlayerProgramInfo(it.title, programmeTimeRange(it), it.progressAt(now), it.backdropUrl)
                    },
                    nextProgram = guide?.next(now)?.let { PlayerProgramInfo(it.title, programmeTimeRange(it)) },
                    isLoadingPrograms = guide?.isLoading == true,
                    catalogueOffer = offer,
                    sources = liveState.sourcesByStreamId[streamId].orEmpty(),
                    onSourceSelected = { source ->
                        liveQueue = playQueue.withLiveSource(streamId, source)
                        val selected = liveQueue.firstOrNull { it.streamId == source.streamId } ?: source
                        playbackViewModel.selectLiveChannel(selected)
                    },
                    zapChannels = playQueue.map { channel ->
                        LiveZapChannel(
                            channel.streamId,
                            channel.name,
                            channel.streamIcon,
                            programmeGuides[channel.streamId]?.now(now)?.title,
                        )
                    },
                    currentStreamId = streamId,
                    isFavorite = liveState.favoriteSourceId(streamId) != null,
                    onFavoriteToggled = selectedPlayback.liveChannel?.let { channel ->
                        { liveViewModel.toggleFavorite(channel) }
                    },
                    onSearch = {
                        if (playbackViewModel.selectedPlayback.value?.content?.key == selectedPlayback.content.key &&
                            playbackViewModel.parkLivePlayback()
                        ) {
                            val menu = if (selectedSection == AppSection.Live) liveState.selectedMenuItemId else CatalogMenuIds.ALL
                            searchFromLivePlayer = true
                            beginSearch(shortcut = true, origin = AppSection.Live, scopedMenu = menu)
                            playbackViewModel.closePlayback()
                        }
                    },
                    onZapChannel = { id ->
                        playQueue.firstOrNull { it.streamId == id }?.let(playbackViewModel::selectLiveChannel)
                    },
                    onLoadProgrammeWindow = liveViewModel::loadProgrammeWindow,
                )
            }
            LaunchedEffect(selectedPlayback.content.key) {
                selectedPlayback.seriesQueue?.let { queue ->
                    queue.episodes.firstOrNull { it.id == queue.currentEpisodeId }?.let {
                        seriesViewModelProvider().onEpisodePlaying(it)
                    }
                }
            }
            key(selectedPlayback.content.key) {
                PlayerScreen(
                    content = selectedPlayback.content,
                    urls = selectedPlayback.urls,
                    playingPreview = fullscreenPreview?.player,
                    onBack = {
                        if (selectedSection == AppSection.Home && navigation.search.section == null) homeVisit++
                        playbackViewModel.closePlayback()
                    },
                    liveRemoteInputState = liveRemoteInput,
                    liveChannelControls = liveChannelControls,
                    startPositionMillis = selectedPlayback.startPositionMillis,
                    onPlaybackProgress = { position, duration ->
                        playbackViewModel.recordPlaybackProgress(selectedPlayback, position, duration)
                    },
                    onFinalPlaybackProgress = { position, duration ->
                        playbackViewModel.recordPlaybackProgress(selectedPlayback, position, duration, terminal = true)
                    },
                    onFirstFrameRendered = { playbackViewModel.onFirstFrameRendered(selectedPlayback.content.key) },
                    onPlaybackEnded = { position, duration ->
                        val ended = playbackViewModel.onPlaybackEnded(selectedPlayback, position, duration)
                        val target = selectedPlayback.progressTarget
                        if (ended && target?.kind == LibraryItemKind.Movies && displayedSection == AppSection.Movies) {
                            target.itemId.toIntOrNull()?.let {
                                movieDetailsViewModelProvider().onMovieEnded(it)
                                moviesViewModelProvider().onMovieEnded(it)
                            }
                        }
                        ended
                    },
                    episodeControls = selectedPlayback.seriesQueue?.let { queue ->
                        val seriesTitle = catalogDisplayTitle(queue.series.name)
                        EpisodeControls(
                            seriesTitle = seriesTitle,
                            nextEpisodeTitle = queue.nextEpisode?.let { episodeDisplayTitle(seriesTitle, it) },
                            nextEpisodeLabel = queue.nextEpisode?.let { episodeLabel(it) },
                            onNextEpisode = { playbackViewModel.playNextEpisode(selectedPlayback.content.key) },
                            onReturnToSeries = {
                                val series = seriesViewModelProvider()
                                if (series.openSeries.value?.id != queue.series.id) {
                                    selectedSection = AppSection.Series
                                    series.onSeriesSelected(queue.series)
                                }
                                playbackViewModel.closePlayback()
                            },
                        )
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = selectedPlayback == null && !searchVisible,
            enter = EnterTransition.None,
            exit = if (fullscreenPreview == null) ExitTransition.None else fadeOut(tween(PopcornMotion.PLAYER_OPEN_MILLIS, easing = PopcornMotion.Easing)),
            modifier = Modifier.zIndex(-1f).onPreviewKeyEvent {
                selectedPlayback != null && it.nativeKeyEvent.keyCode != android.view.KeyEvent.KEYCODE_BACK
            },
        ) {
            CatalogPages(
                displayedSection,
                catalogStates,
                homeGuideOpen = homeGuideOpen,
                fromShelf = shelfTitle != null && !navigation.search.inDetails && mixedDetails == null,
                shelfOrigin = shelfSnapshot?.origin,
                prepareLive = startup?.preparingNavigation == true && liveState.visibleChannels.isNotEmpty(),
            ) { page, active ->
                val collection = if (page == AppSection.Movies || page == AppSection.Series) {
                    shelfCollection(
                        shelfSnapshot?.takeIf { !navigation.search.inDetails && !detailsFromHome && (shelfTitle != null || !active) },
                        library, { moviesViewModelProvider().completedMovies },
                        select = { item ->
                            premiere.visited(item)
                            val destination = if (item.kind == MediaKind.Movies) AppSection.Movies else AppSection.Series
                            if (destination != selectedSection) mixedDetails = destination
                            if (destination == AppSection.Movies) movieDetailsViewModelProvider().selectMovie(item)
                            else seriesViewModelProvider().onSeriesSelected(item)
                        },
                        toggleFavorite = { item ->
                            if (item.kind == MediaKind.Movies) moviesViewModelProvider().toggleFavorite(item)
                            else seriesViewModelProvider().toggleFavorite(item)
                        },
                        close = { onSectionSelected(AppSection.Home) },
                        filtered = { if (active) filteredKeys = it },
                    )
                } else null
                CompositionLocalProvider(LocalMovieCollection provides collection) {
                    when (page) {
                        AppSection.Home -> {
                            val ready = active && (startup == null || !liveState.isInitialCatalogLoading)
                            if (ready) LaunchedEffect(liveViewModel) { liveViewModel.refreshSportsWhileVisible() }
                            val resumes by playbackViewModel.homeResumes.collectAsStateWithLifecycle(initialValue = null)
                            val streamIds = homeChannels.map { it.streamId }
                            if (ready) LaunchedEffect(streamIds) { liveViewModel.loadProgrammeWindow(streamIds) }
                            HomeScreen(
                                startup = startup,
                                resumes = resumes,
                                media = homeMedia,
                                moods = homeMoods,
                                premiereOpen = premiere.flow != null,
                                mysteryEnabled = viewer?.mysteryEnabled ?: false,
                                onOpinion = if (viewer == null) null else { item -> opinion = item },
                                loadTicketRuntime = mediaCatalogRepository::ticketRuntime,
                                visit = homeVisit,
                                onRotate = homeHistory::rotate,
                                categories = categoryRows,
                                categoryVisits = categoryVisits,
                                videoReady = homePreview != null && readyPreview?.request == homePreview,
                                featured = remember(sportsPosters, viewer) { premiereSport(sportsPosters, viewer) },
                                channels = homeChannels,
                                sourcesByStreamId = liveState.sourcesByStreamId,
                                guideFor = { programmeGuides[it] },
                                now = rememberProgrammeClock(null),
                                visible = ready && selectedPlayback == null && !modalOpen && !profilePickerOpen && !searchVisible,
                                onPreviewBounds = { homeWindow.value = it },
                                onShelfSearch = { shelf ->
                                    beginSearch(true, shelf.section, shelf.menu, shelf.title, shelf)
                                    navigation.search.mood = shelf.mood
                                },
                                onBrowseShelf = { shelf, destination ->
                                    filteredKeys = null
                                    shelfSnapshot = shelf
                                    shelfTitle = shelf.title.takeIf {
                                        CatalogMenuIds.categoryId(shelf.menu) != null ||
                                            shelf.cards.any { it is HomeCard.Title || it is HomeCard.Resume }
                                    }
                                    shelfMood = shelf.mood
                                    shelfMenu = shelf.menu
                                    openShelfSection(destination)
                                },
                                onOpenGuide = {
                                    homeGuideOpen = true
                                    onSectionSelected(AppSection.Live)
                                },
                                onDetails = { item ->
                                    premiere.visited(item)
                                    shelfSnapshot = null
                                    if (item.kind == MediaKind.Movies) {
                                        onSectionSelected(AppSection.Movies)
                                        movieDetailsViewModelProvider().selectMovie(item)
                                    } else {
                                        onSectionSelected(AppSection.Series)
                                        seriesViewModelProvider().onSeriesSelected(item)
                                    }
                                    detailsFromHome = true
                                },
                                onSectionSelected = onSectionSelected,
                                onOpenSettings = onOpenSettings,
                                onPlayChannel = { channel ->
                                    startLive(channel, global = true)
                                    if (homePreview?.streamId == channel.streamId) {
                                        playbackViewModel.selectedPlayback.value?.let { readyPreview?.promote(it) }
                                    }
                                },
                                onResume = playbackViewModel::selectResume,
                            )
                            if (active && startup == null && !profilePickerOpen && !searchVisible && selectedPlayback == null) {
                                homeUpdate()
                            }
                        }
                        AppSection.Live -> {
                            if (active) LaunchedEffect(liveViewModel) { liveViewModel.refreshSportsWhileVisible() }
                            LiveScreen(
                                state = liveState,
                                sportsPosters = sportsPosters,
                                visible = active && selectedPlayback == null,
                                selectedSection = page,
                                onSectionSelected = onSectionSelected,
                                onOpenSettings = onOpenSettings,
                                onMenuItemSelected = liveViewModel::onMenuItemSelected,
                                onSearchChanged = liveViewModel::onSearchChanged,
                                onSearchEverywhere = liveViewModel::searchEverywhere,
                                onRefresh = { liveViewModel.refresh() },
                                onChannelSelected = { channel ->
                                    startLive(channel)
                                    if (previewRequest?.streamId == channel.streamId) {
                                        playbackViewModel.selectedPlayback.value?.let { readyPreview?.promote(it) }
                                    }
                                },
                                onPreviewRequestChanged = { previewRequest = it },
                                previewMode = previewMode,
                                onFavoriteToggled = liveViewModel::toggleFavorite,
                                // Retain a snapshot during the return animation. The hidden guide
                                // should not rebuild its rows for every channel loaded by Home.
                                programmeGuides = if (active) programmeGuides else remember(liveViewModel) {
                                    liveViewModel.programmeGuides.value
                                },
                                onLoadProgrammeWindow = liveViewModel::loadProgrammeWindow,
                                homeGuideOpen = homeGuideOpen,
                                guideAnchor = guideAnchor,
                                onAnchorConsumed = { guideAnchor = null },
                                onGuideSearch = { menu, label ->
                                    // The guide restores either the search button or its programme cell.
                                    beginSearch(shortcut = false, origin = AppSection.Live, scopedMenu = menu, scopedLabel = label)
                                },
                            )
                        }

                        AppSection.Movies -> {
                            val moviesViewModel = remember { moviesViewModelProvider() }
                            if (active) LaunchedEffect(moviesViewModel) { moviesViewModel.refresh(silent = true) }
                            val movieDetailsViewModel = remember { movieDetailsViewModelProvider() }
                            val moviesState by moviesViewModel.uiState.collectAsStateWithLifecycle()
                            val movieDetailsState by movieDetailsViewModel.uiState.collectAsStateWithLifecycle()
                            MediaScreen(
                                section = AppSection.Movies,
                                kind = MediaKind.Movies,
                                state = moviesState,
                                selectedSection = page,
                                onSectionSelected = ::openShelfSection,
                                onOpenSettings = onOpenSettings,
                                onMenuItemSelected = moviesViewModel::onMenuItemSelected,
                                onSearchChanged = moviesViewModel::onSearchChanged,
                                onSearchEverywhere = moviesViewModel::searchEverywhere,
                                onLanguageSelected = moviesViewModel::selectLanguage,
                                onPrepareBrowseOptions = moviesViewModel::prepareBrowseOptions,
                                onFinishBrowseOptions = moviesViewModel::finishBrowseOptions,
                                sourceShelfTitle = if (CatalogMenuIds.categoryId(shelfMenu) != null) null
                                    else if (active) shelfTitle else shelfSnapshot?.title,
                                startInResume = (if (active) shelfMenu else shelfSnapshot?.menu) == CatalogMenuIds.RESUME,
                                onBrowseOptionsChanged = { options ->
                                    updateShelfFilters(options)
                                    moviesViewModel.setBrowseOptions(options)
                                },
                                onBrowseResumeRailChanged = moviesViewModel::setBrowseResumeRail,
                                browseOptionsAvailable = true,
                                onRefresh = { moviesViewModel.refresh() },
                                loadFocusDetails = moviesViewModel::loadFocusDetails,
                                onItemSelected = { premiere.visited(it); movieDetailsViewModel.selectMovie(it) },
                                movieDetailsState = movieDetailsState,
                                onMoviePlay = { movie, fromBeginning ->
                                    playbackViewModel.selectMovie(
                                        movie = movie,
                                        progress = moviesState.progressByItemId[movie.id.toString()].takeUnless { fromBeginning },
                                        backdropUrl = movieDetailsState.details?.takeIf { it.movie.id == movie.id }?.backdropUrl,
                                    )
                                },
                                onFavoriteToggled = moviesViewModel::toggleFavorite,
                                onResumeSelected = playbackViewModel::selectResume,
                                onBackFromDetails = {
                                    if (!movieDetailsViewModel.returnFromRelated()) {
                                        movieDetailsViewModel.clearSelection()
                                        if (navigation.search.inDetails) navigation.search.inDetails = false
                                        else returnAfterDetails()
                                    }
                                },
                                onRetryMovieDetails = movieDetailsViewModel::retry,
                                onEpisodeSelected = { _, _, _ -> },
                            )
                        }

                        AppSection.Series -> {
                            val seriesViewModel = remember { seriesViewModelProvider() }
                            val seriesState by seriesViewModel.uiState.collectAsStateWithLifecycle()
                            val openSeries by seriesViewModel.openSeries.collectAsStateWithLifecycle()
                            MediaScreen(
                                section = AppSection.Series,
                                kind = MediaKind.Series,
                                state = seriesState,
                                openSeries = openSeries,
                                selectedSection = page,
                                onSectionSelected = ::openShelfSection,
                                onOpenSettings = onOpenSettings,
                                onMenuItemSelected = seriesViewModel::onMenuItemSelected,
                                onSearchChanged = seriesViewModel::onSearchChanged,
                                onSearchEverywhere = seriesViewModel::searchEverywhere,
                                onLanguageSelected = seriesViewModel::selectLanguage,
                                onPrepareBrowseOptions = seriesViewModel::prepareBrowseOptions,
                                onFinishBrowseOptions = seriesViewModel::finishBrowseOptions,
                                sourceShelfTitle = if (CatalogMenuIds.categoryId(shelfMenu) != null) null
                                    else if (active) shelfTitle else shelfSnapshot?.title,
                                startInResume = (if (active) shelfMenu else shelfSnapshot?.menu) == CatalogMenuIds.RESUME,
                                onBrowseOptionsChanged = { options ->
                                    updateShelfFilters(options)
                                    seriesViewModel.setBrowseOptions(options)
                                },
                                onBrowseResumeRailChanged = seriesViewModel::setBrowseResumeRail,
                                browseOptionsAvailable = true,
                                onRefresh = { seriesViewModel.refresh() },
                                loadFocusDetails = seriesViewModel::loadFocusDetails,
                                onItemSelected = { premiere.visited(it); seriesViewModel.onSeriesSelected(it) },
                                onFavoriteToggled = seriesViewModel::toggleFavorite,
                                onResumeSelected = playbackViewModel::selectResume,
                                onBackFromDetails = {
                                    seriesViewModel.clearSeriesSelection()
                                    if (navigation.search.inDetails) navigation.search.inDetails = false
                                    else returnAfterDetails()
                                },
                                onSeasonSelected = seriesViewModel::onSeasonSelected,
                                onWatchedChanged = seriesViewModel::setEpisodeWatched,
                                onRetryDetails = seriesViewModel::retrySeriesDetails,
                                onEpisodeSelected = { series, episode, fromBeginning ->
                                    playbackViewModel.selectEpisode(
                                        series = series,
                                        episode = episode,
                                        progress = seriesState.seriesViewing.progressByEpisodeId[episode.id].takeUnless { fromBeginning },
                                        episodes = seriesState.seriesViewing.episodes,
                                        backdropUrl = seriesState.seriesDetails?.takeIf { it.seriesId == series.id }?.backdropUrl,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
        if (searchVisible) {
            val movies = remember { moviesViewModelProvider() }
            val series = remember { seriesViewModelProvider() }
            TvCanvas {
                CatalogSearchHost(
                    originKind = when (navigation.search.origin) {
                        AppSection.Home -> null
                        AppSection.Live -> CatalogSearchKind.Live
                        AppSection.Movies -> CatalogSearchKind.Movies
                        AppSection.Series -> CatalogSearchKind.Series
                    },
                    mediaShelf = navigation.search.origin == AppSection.Home && navigation.search.label.isNotEmpty(),
                    shelfMatches = remember(navigation.search.mood, navigation.search.keys) {
                        navigation.search.keys?.predicate() ?: navigation.search.mood.takeUnless { it == Mood.Any }?.let { it::matches }
                    },
                    filteredShelfMatches = remember(navigation.search.filteredKeys) { navigation.search.filteredKeys?.predicate() },
                    mediaKindScope = navigation.search.mediaKindScope,
                    originMenu = navigation.search.menu,
                    originLabel = navigation.search.label,
                    originLanguage = navigation.search.language,
                    filtered = navigation.search.filtered,
                    query = navigation.search.query,
                    scope = navigation.search.scope,
                    focusState = navigation.search.focus,
                    liveViewModel = liveViewModel,
                    liveState = liveState,
                    movies = movies,
                    series = series,
                    guides = programmeGuides,
                    onQueryChange = { navigation.search.query = it },
                    onScopeSelected = { navigation.search.scope = it },
                    onItemSelected = { entry ->
                        when (entry) {
                            is ContextualSearchMatch.Live -> {
                                if (searchFromLivePlayer) {
                                    searchFromLivePlayer = false
                                    playbackViewModel.clearParkedLivePlayback()
                                }
                                val start = entry.programme?.startAtMillis
                                if (start != null && start > System.currentTimeMillis()) {
                                    navigation.clearSearch()
                                    guideAnchor = LiveGuideAnchor(entry.channel.streamId, start)
                                    homeGuideOpen = true
                                    liveViewModel.onSearchChanged("")
                                    onSectionSelected(AppSection.Live)
                                } else {
                                    startLive(entry.channel, global = navigation.search.scope != ContextualSearchScope.Filtered)
                                }
                            }
                            is ContextualSearchMatch.Media -> {
                                premiere.visited(entry.item)
                                if (entry.item.kind == MediaKind.Movies) {
                                    navigation.search.section = AppSection.Movies
                                    movieDetailsViewModelProvider().apply {
                                        clearSelection()
                                        selectMovie(entry.item)
                                    }
                                } else {
                                    navigation.search.section = AppSection.Series
                                    series.onSeriesSelected(entry.item)
                                }
                                navigation.search.inDetails = true
                            }
                        }
                    },
                    onBack = closeSearch,
                )
            }
        }
    }
    opinion?.let { item ->
        if (viewer != null) PremiereFeedback(item, viewer, sample, categories, premiere::save) { opinion = null }
    }
    premiere.flow?.let { flow ->
        val profile = checkNotNull(LocalCatalogProfile.current)
        val page = rememberPremierePage(flow, liveState, sample, categories)
        PremiereScreen(flow, page, ready = startup == null, onSave = { result ->
            if (!flow.reviewing || result.channels != viewer?.channels) pinsFirst = true
            profile.update(result.name, ProfileTheme.entries[result.theme])
            premiere.save(result)
        }, onExit = premiere::finish)
    }
    }
}
