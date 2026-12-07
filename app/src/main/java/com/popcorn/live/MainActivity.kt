package com.popcorn.live

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.unit.dp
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
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.config.LivePreviewMode
import com.popcorn.live.ui.config.ConfigScreen
import com.popcorn.live.ui.config.ConfigViewModel
import com.popcorn.live.ui.components.CatalogSearchAction
import com.popcorn.live.ui.components.CatalogSearchKind
import com.popcorn.live.ui.components.CatalogSearchResult
import com.popcorn.live.ui.components.CatalogSearchRoute
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.components.rememberCatalogSearchFocusState
import com.popcorn.live.ui.home.HomeScreen
import com.popcorn.live.ui.live.LIVE_PREVIEW_EXPANSION_MILLIS
import com.popcorn.live.ui.live.LiveChannelPreview
import com.popcorn.live.ui.live.LivePreviewPlayback
import com.popcorn.live.ui.live.LivePreviewRequest
import com.popcorn.live.ui.live.LiveScreen
import com.popcorn.live.ui.live.LiveUiState
import com.popcorn.live.ui.live.LiveViewModel
import com.popcorn.live.ui.live.rememberProgrammeClock
import com.popcorn.live.ui.live.programmeTimeRange
import com.popcorn.live.ui.player.PlayerProgramInfo
import com.popcorn.live.ui.media.LocalMediaCardLoader
import com.popcorn.live.ui.media.MediaScreen
import com.popcorn.live.ui.media.MoviesViewModel
import com.popcorn.live.ui.media.MovieDetailsViewModel
import com.popcorn.live.ui.media.SeriesViewModel
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.CatalogSessionViewModel
import com.popcorn.live.ui.navigation.WarmCatalogOnStartup
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.player.EpisodeControls
import com.popcorn.live.ui.media.episodeLabel
import com.popcorn.live.ui.player.LiveRemoteInputState
import com.popcorn.live.ui.player.LiveCatalogueOffer
import com.popcorn.live.ui.player.LiveChannelControls
import com.popcorn.live.ui.player.LiveZapChannel
import com.popcorn.live.ui.player.PlaybackViewModel
import com.popcorn.live.ui.player.PlayerScreen
import com.popcorn.live.ui.profile.ProfileHost
import com.popcorn.live.ui.settings.SettingsScreen
import com.popcorn.live.ui.startup.StartupSplash
import com.popcorn.live.ui.theme.PopcornTheme
import kotlinx.coroutines.Dispatchers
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
                var showSettings by rememberSaveable { mutableStateOf(false) }
                var startupFinished by rememberSaveable { mutableStateOf(services == null) }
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
                        ProfileHost(
                            services = activeServices,
                            preferences = container.profilePreferences,
                            session = catalogSession,
                        ) { catalog, profilePickerOpen ->
                            WarmCatalogOnStartup(catalog)
                            val liveState by catalog.live.uiState.collectAsStateWithLifecycle()
                            val showStartupSplash = !startupFinished
                            Box(
                                Modifier.fillMaxSize().onPreviewKeyEvent {
                                    showStartupSplash && it.nativeKeyEvent.keyCode != android.view.KeyEvent.KEYCODE_BACK
                                },
                            ) {
                                if (!showStartupSplash || !liveState.isInitialCatalogLoading) {
                                    PopcornAppContent(
                                        liveViewModel = catalog.live,
                                        liveState = liveState,
                                        moviesViewModelProvider = { catalog.movies },
                                        movieDetailsViewModelProvider = { catalog.movieDetails },
                                        seriesViewModelProvider = { catalog.series },
                                        playbackViewModel = catalog.playback,
                                        mediaCatalogRepository = catalog.services.mediaCatalogRepository,
                                        onOpenSettings = { showSettings = true },
                                        previewMode = previewMode,
                                        profilePickerOpen = profilePickerOpen,
                                    )
                                }
                                if (showStartupSplash) {
                                    StartupSplash(
                                        catalogReady = !liveState.isInitialCatalogLoading,
                                        onFinished = { startupFinished = true },
                                    )
                                }
                            }
                        }
                    }
                }

                if (activeServices != null && showSettings) {
                    Dialog(
                        onDismissRequest = { showSettings = false },
                        properties = DialogProperties(
                            dismissOnClickOutside = false,
                            usePlatformDefaultWidth = false,
                        ),
                    ) {
                        SettingsScreen(
                            previewMode = previewMode,
                            onPreviewModeSelected = container.livePreviewPreferences::setMode,
                            onEditConnection = configViewModel::edit,
                            onBack = { showSettings = false },
                        )
                    }
                }

                val configForm: @Composable () -> Unit = {
                    ConfigScreen(
                        state = configState,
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
    liveViewModel: LiveViewModel,
    liveState: LiveUiState,
    moviesViewModelProvider: () -> MoviesViewModel,
    movieDetailsViewModelProvider: () -> MovieDetailsViewModel,
    seriesViewModelProvider: () -> SeriesViewModel,
    playbackViewModel: PlaybackViewModel,
    mediaCatalogRepository: MediaCatalogRepository,
    onOpenSettings: () -> Unit,
    previewMode: LivePreviewMode,
    profilePickerOpen: Boolean,
) {
    var selectedSection by rememberSaveable { mutableStateOf(AppSection.Home) }
    val catalogStates = rememberSaveableStateHolder()
    val programmeGuides by liveViewModel.programmeGuides.collectAsStateWithLifecycle()
    val sportsPosters by liveViewModel.sportsPosters.collectAsStateWithLifecycle()
    val playback by playbackViewModel.selectedPlayback.collectAsStateWithLifecycle()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    var previewRequest by remember { mutableStateOf<LivePreviewRequest?>(null) }
    var readyPreview by remember { mutableStateOf<LivePreviewPlayback?>(null) }
    var catalogueOpenedFromLive by rememberSaveable { mutableStateOf(false) }
    var liveOriginSection by rememberSaveable { mutableStateOf(AppSection.Live) }
    var liveQueue by remember { mutableStateOf<List<LiveChannel>>(emptyList()) }
    var searchSection by rememberSaveable { mutableStateOf<AppSection?>(null) }
    var searchInDetails by rememberSaveable { mutableStateOf(false) }
    var searchMenu by rememberSaveable { mutableStateOf(CatalogMenuIds.ALL) }
    var searchLanguage by rememberSaveable { mutableStateOf<String?>(null) }
    var searchScopeLabel by rememberSaveable { mutableStateOf("") }
    var liveQuery by rememberSaveable { mutableStateOf("") }
    var moviesQuery by rememberSaveable { mutableStateOf("") }
    var seriesQuery by rememberSaveable { mutableStateOf("") }
    val searchFocus = rememberCatalogSearchFocusState()
    val searchTrigger = remember { FocusRequester() }
    var restoreSearchTrigger by remember { mutableStateOf(false) }
    val searchVisible = searchSection != null && !searchInDetails && playback == null
    LaunchedEffect(profilePickerOpen, searchVisible) {
        if (profilePickerOpen || searchVisible) previewRequest = null
    }
    val openSearch = CatalogSearchAction(
        focus = searchTrigger,
        restoreFocus = restoreSearchTrigger && !searchVisible && playback == null,
        onFocusRestored = { restoreSearchTrigger = false },
    ) {
        searchFocus.reset()
        searchInDetails = false
        when (selectedSection) {
            AppSection.Home, AppSection.Live -> {
                searchMenu = liveState.selectedMenuItemId
                searchLanguage = null
                searchScopeLabel = liveState.menuItems.firstOrNull { it.id == searchMenu }?.title ?: "Toutes les chaînes"
                searchSection = AppSection.Live
            }
            AppSection.Movies, AppSection.Series -> {
                val state = if (selectedSection == AppSection.Movies) moviesViewModelProvider().uiState.value
                    else seriesViewModelProvider().uiState.value
                searchMenu = state.selectedMenuItemId
                searchLanguage = state.selectedLanguage
                searchScopeLabel = state.menuItems.firstOrNull { it.id == searchMenu }?.title.orEmpty()
                searchSection = selectedSection
            }
        }
    }
    val closeSearch: () -> Unit = {
        searchSection = null
        searchInDetails = false
        restoreSearchTrigger = true
    }

    fun startLive(channel: LiveChannel, candidates: List<LiveChannel> = liveState.visibleChannels) {
        liveOriginSection = selectedSection
        val queue = candidates.map { candidate ->
            val variant = liveState.variantsByChannelId[candidate.streamId]
                ?.firstOrNull { it.channel.streamId == channel.streamId }
            variant?.channel?.copy(name = candidate.name) ?: candidate
        }
        liveQueue = if (queue.any { it.streamId == channel.streamId }) queue else listOf(channel) + queue
        playbackViewModel.selectLiveChannel(channel)
    }

    var tabMotionDirection by remember { mutableStateOf(0) }
    val tabMotion = remember(selectedSection) { Animatable(if (tabMotionDirection == 0) 1f else 0f) }
    LaunchedEffect(tabMotion) { tabMotion.animateTo(1f, tween(durationMillis = 210)) }
    val tabBodyModifier = Modifier.graphicsLayer {
        val remaining = 1f - tabMotion.value
        alpha = 1f - 0.22f * remaining
        translationX = tabMotionDirection * 18.dp.toPx() * remaining
    }

    val onSectionSelected: (AppSection) -> Unit = selectTab@{ section ->
        if (section == selectedSection) return@selectTab
        val previousSection = selectedSection
        tabMotionDirection = if (section.ordinal > previousSection.ordinal) 1 else -1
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

    val returnToLiveAfterDetails: () -> Unit = {
        if (catalogueOpenedFromLive) {
            catalogueOpenedFromLive = false
            tabMotionDirection = 0
            selectedSection = liveOriginSection
            playbackViewModel.restoreLivePlayback()
        }
    }

    val selectedPlayback = playback
    val fullscreenPreview = readyPreview?.takeIf {
        selectedPlayback != null && it.fullscreenKey == selectedPlayback.content.key
    }
    val activePreview = if (selectedPlayback != null) {
        fullscreenPreview?.request
    } else {
        // The click marks the player before Compose observes the new playback selection.
        readyPreview?.takeIf {
            it.fullscreenKey != null && it.fullscreenKey == playbackViewModel.selectedPlayback.value?.content?.key
        }?.request ?: previewRequest.takeIf {
            selectedSection == AppSection.Live && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
        }
    }
    val mediaCardLoader = remember(mediaCatalogRepository) { mediaCatalogRepository::item }
    CompositionLocalProvider(
        LocalCatalogSearch provides openSearch,
        LocalMediaCardLoader provides mediaCardLoader,
    ) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // Keep the video surface mounted at the same position in the composition on OK.
        if (activePreview != null) {
            key(activePreview.streamId) {
                LiveChannelPreview(
                    request = activePreview,
                    urls = playbackViewModel.liveUrlsFor(activePreview.streamId),
                    mode = fullscreenPreview?.mode ?: previewMode,
                    fullscreen = fullscreenPreview != null,
                    onReadyChanged = { preview, isReady ->
                        if (isReady) readyPreview = preview
                        else if (readyPreview === preview) readyPreview = null
                    },
                    onFullscreenReached = {},
                    modifier = Modifier.zIndex(if (fullscreenPreview == null) 1f else 0f),
                )
            }
        }

        if (selectedPlayback != null) {
            // Snapshot at launch, before last-played can change Favorites or the search results.
            val playQueue = liveQueue.ifEmpty { listOfNotNull(selectedPlayback.liveChannel) }
            val liveRemoteInput = remember { LiveRemoteInputState() }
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
                            tabMotionDirection = 0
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
                LiveChannelControls(
                    canChangeChannel = playQueue.size > 1,
                    onPreviousChannel = { playbackViewModel.switchLiveChannel(-1, playQueue) },
                    onNextChannel = { playbackViewModel.switchLiveChannel(1, playQueue) },
                    currentProgram = currentProgramme?.let {
                        PlayerProgramInfo(it.title, programmeTimeRange(it), it.progressAt(now))
                    },
                    nextProgram = guide?.next(now)?.let { PlayerProgramInfo(it.title, programmeTimeRange(it)) },
                    isLoadingPrograms = guide?.isLoading == true,
                    catalogueOffer = offer,
                    zapChannels = playQueue.map { channel ->
                        LiveZapChannel(
                            channel.streamId,
                            channel.name,
                            channel.streamIcon,
                            programmeGuides[channel.streamId]?.now(now)?.title,
                        )
                    },
                    currentStreamId = streamId,
                    onZapChannel = { id ->
                        playQueue.firstOrNull { it.streamId == id }?.let(playbackViewModel::selectLiveChannel)
                    },
                    onLoadProgrammeWindow = liveViewModel::loadProgrammeWindow,
                )
            }
            LaunchedEffect(selectedPlayback.content.key) {
                selectedPlayback.seriesQueue?.let { queue ->
                    queue.episodes.firstOrNull { it.id == queue.currentEpisodeId }?.let {
                        seriesViewModelProvider().onSeasonSelected(it.season)
                    }
                }
            }
            key(selectedPlayback.content.key) {
                PlayerScreen(
                    content = selectedPlayback.content,
                    urls = selectedPlayback.urls,
                    playingPreview = fullscreenPreview?.player,
                    onBack = playbackViewModel::closePlayback,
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
                    onPlaybackEnded = { playbackViewModel.onPlaybackEnded(selectedPlayback) },
                    episodeControls = selectedPlayback.seriesQueue?.let { queue ->
                        EpisodeControls(
                            nextEpisodeLabel = queue.nextEpisode?.let { episodeLabel(it) },
                            onNextEpisode = { playbackViewModel.playNextEpisode(selectedPlayback.content.key) },
                        )
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = selectedPlayback == null && !searchVisible,
            enter = EnterTransition.None,
            exit = if (fullscreenPreview == null) ExitTransition.None else fadeOut(tween(LIVE_PREVIEW_EXPANSION_MILLIS)),
            modifier = Modifier.zIndex(-1f).onPreviewKeyEvent {
                selectedPlayback != null && it.nativeKeyEvent.keyCode != android.view.KeyEvent.KEYCODE_BACK
            },
        ) {
            catalogStates.SaveableStateProvider(selectedSection.name) {
                when (selectedSection) {
                    AppSection.Home -> {
                        LaunchedEffect(liveViewModel) { liveViewModel.refreshSportsWhileVisible() }
                        val resumes by playbackViewModel.homeResumes.collectAsStateWithLifecycle(initialValue = emptyList())
                        val homeChannels = liveState.visibleChannels.take(4)
                        val streamIds = homeChannels.map { it.streamId }
                        LaunchedEffect(streamIds) { liveViewModel.loadProgrammeWindow(streamIds) }
                        HomeScreen(
                            resumes = resumes,
                            lastChannel = liveState.lastLiveChannel,
                            featured = sportsPosters.firstOrNull { it.channel != null },
                            channels = homeChannels,
                            guides = programmeGuides,
                            now = rememberProgrammeClock(null),
                            visible = selectedPlayback == null,
                            onSectionSelected = onSectionSelected,
                            onOpenSettings = onOpenSettings,
                            onPlayChannel = { startLive(it) },
                            onResume = playbackViewModel::selectResume,
                        )
                    }
                    AppSection.Live -> {
                        LaunchedEffect(liveViewModel) { liveViewModel.refreshSportsWhileVisible() }
                        LiveScreen(
                            state = liveState,
                            sportsPosters = sportsPosters,
                            visible = selectedPlayback == null,
                            bodyModifier = tabBodyModifier,
                            selectedSection = selectedSection,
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
                            programmeGuides = programmeGuides,
                            onLoadProgrammeWindow = liveViewModel::loadProgrammeWindow,
                        )
                    }

                    AppSection.Movies -> {
                        val moviesViewModel = remember { moviesViewModelProvider() }
                        LaunchedEffect(moviesViewModel) { moviesViewModel.refresh(silent = true) }
                        val movieDetailsViewModel = remember { movieDetailsViewModelProvider() }
                        val moviesState by moviesViewModel.uiState.collectAsStateWithLifecycle()
                        val movieDetailsState by movieDetailsViewModel.uiState.collectAsStateWithLifecycle()
                        MediaScreen(
                            section = AppSection.Movies,
                            kind = MediaKind.Movies,
                            state = moviesState,
                            bodyModifier = tabBodyModifier,
                            selectedSection = selectedSection,
                            onSectionSelected = onSectionSelected,
                            onOpenSettings = onOpenSettings,
                            onMenuItemSelected = moviesViewModel::onMenuItemSelected,
                            onSearchChanged = moviesViewModel::onSearchChanged,
                            onSearchEverywhere = moviesViewModel::searchEverywhere,
                            onLanguageSelected = moviesViewModel::selectLanguage,
                            onRefresh = { moviesViewModel.refresh() },
                            loadFocusDetails = moviesViewModel::loadFocusDetails,
                            onItemSelected = movieDetailsViewModel::selectMovie,
                            movieDetailsState = movieDetailsState,
                            onMoviePlay = { movie, fromBeginning ->
                                playbackViewModel.selectMovie(
                                    movie = movie,
                                    progress = moviesState.progressByItemId[movie.id.toString()].takeUnless { fromBeginning },
                                )
                            },
                            onFavoriteToggled = moviesViewModel::toggleFavorite,
                            onResumeSelected = playbackViewModel::selectResume,
                            onBackFromDetails = {
                                movieDetailsViewModel.clearSelection()
                                searchInDetails = false
                                returnToLiveAfterDetails()
                            },
                            onRetryMovieDetails = movieDetailsViewModel::retry,
                            onEpisodeSelected = { _, _ -> },
                        )
                    }

                    AppSection.Series -> {
                        val seriesViewModel = remember { seriesViewModelProvider() }
                        val seriesState by seriesViewModel.uiState.collectAsStateWithLifecycle()
                        MediaScreen(
                            section = AppSection.Series,
                            kind = MediaKind.Series,
                            state = seriesState,
                            bodyModifier = tabBodyModifier,
                            selectedSection = selectedSection,
                            onSectionSelected = onSectionSelected,
                            onOpenSettings = onOpenSettings,
                            onMenuItemSelected = seriesViewModel::onMenuItemSelected,
                            onSearchChanged = seriesViewModel::onSearchChanged,
                            onSearchEverywhere = seriesViewModel::searchEverywhere,
                            onLanguageSelected = seriesViewModel::selectLanguage,
                            onRefresh = { seriesViewModel.refresh() },
                            loadFocusDetails = seriesViewModel::loadFocusDetails,
                            onItemSelected = seriesViewModel::onSeriesSelected,
                            onFavoriteToggled = seriesViewModel::toggleFavorite,
                            onResumeSelected = { progress ->
                                seriesViewModel.onSeriesResumeSelected(progress) { playbackViewModel.selectResume(progress) }
                            },
                            onBackFromDetails = {
                                seriesViewModel.clearSeriesSelection()
                                searchInDetails = false
                                returnToLiveAfterDetails()
                            },
                            onSeasonSelected = seriesViewModel::onSeasonSelected,
                            onWatchedChanged = seriesViewModel::setEpisodeWatched,
                            onRetryDetails = seriesViewModel::retrySeriesDetails,
                            onEpisodeSelected = { series, episode ->
                                playbackViewModel.selectEpisode(
                                    series = series,
                                    episode = episode,
                                    progress = seriesState.progressByItemId[episode.id],
                                    episodes = seriesState.seriesViewing.episodes,
                                )
                            },
                        )
                    }
                }
            }
        }
        if (searchVisible) {
            val section = searchSection
            if (section == AppSection.Live) {
                val results = remember(liveQuery, searchMenu) { liveViewModel.searchResults(liveQuery, searchMenu) }
                CatalogSearchRoute(
                    kind = CatalogSearchKind.Live,
                    query = liveQuery,
                    scopeLabel = searchScopeLabel,
                    language = null,
                    canExpand = searchMenu != CatalogMenuIds.ALL,
                    results = results,
                    loadingCatalog = liveState.isInitialCatalogLoading,
                    focusState = searchFocus,
                    itemKey = { it.streamId.toString() },
                    itemRow = { CatalogSearchResult(it.streamId.toString(), it.name, it.streamIcon) },
                    onQueryChange = { liveQuery = it },
                    onExpand = {
                        searchMenu = CatalogMenuIds.ALL
                        searchScopeLabel = "Toutes les chaînes"
                    },
                    onItemSelected = { channel, channels -> startLive(channel, channels) },
                    onBack = closeSearch,
                )
            } else if (section == AppSection.Movies || section == AppSection.Series) {
                val movies = section == AppSection.Movies
                val viewModel = if (movies) moviesViewModelProvider() else seriesViewModelProvider()
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val query = if (movies) moviesQuery else seriesQuery
                val all = if (movies) "Tous les films" else "Toutes les séries"
                val results = remember(viewModel, query, searchMenu, searchLanguage) {
                    viewModel.searchResults(query, searchMenu, searchLanguage)
                }
                CatalogSearchRoute(
                    kind = if (movies) CatalogSearchKind.Movies else CatalogSearchKind.Series,
                    query = query,
                    scopeLabel = searchScopeLabel.ifBlank { all },
                    language = searchLanguage,
                    canExpand = searchMenu != CatalogMenuIds.ALL || searchLanguage != null,
                    results = results,
                    loadingCatalog = state.isMoviePreview || (state.categories.isEmpty() &&
                        state.metadata.lastSuccessfulRefreshAt == null && state.blockingError == null),
                    catalogReadFailed = state.catalogReadFailed && (state.isMoviePreview || state.blockingError != null),
                    focusState = searchFocus,
                    itemKey = { it.id.toString() },
                    cardRevision = state.metadata.lastSuccessfulRefreshAt,
                    itemRow = { item ->
                        CatalogSearchResult(
                            key = item.id.toString(),
                            title = catalogDisplayTitle(item.name),
                            imageUrl = item.posterUrl,
                            metadata = listOfNotNull(
                                item.releaseDate?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) },
                                item.genre?.takeIf(String::isNotBlank),
                            ),
                        )
                    },
                    onQueryChange = { if (movies) moviesQuery = it else seriesQuery = it },
                    onExpand = {
                        searchMenu = CatalogMenuIds.ALL
                        searchLanguage = null
                        searchScopeLabel = all
                    },
                    onItemSelected = { item, _ ->
                        if (movies) movieDetailsViewModelProvider().selectMovie(item)
                        else seriesViewModelProvider().onSeriesSelected(item)
                        searchInDetails = true
                    },
                    onBack = closeSearch,
                )
            }
        }
    }
    }
}
