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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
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
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.config.LivePreviewMode
import com.popcorn.live.ui.config.ConfigScreen
import com.popcorn.live.ui.config.ConfigViewModel
import com.popcorn.live.ui.components.CatalogSearchAction
import com.popcorn.live.ui.components.CatalogSearchKind
import com.popcorn.live.ui.components.CatalogSearchResult
import com.popcorn.live.ui.components.CatalogSearchRoute
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.components.SearchFocusArea
import com.popcorn.live.ui.components.rememberCatalogSearchFocusState
import com.popcorn.live.ui.home.HomeScreen
import com.popcorn.live.ui.home.HomeMedia
import com.popcorn.live.ui.home.homeMedia
import com.popcorn.live.ui.home.homeStations
import com.popcorn.live.user.UserLibraryRepository
import com.popcorn.live.ui.live.ChannelLogoColors
import com.popcorn.live.ui.live.LiveChannelPreview
import com.popcorn.live.ui.live.LivePreviewPlayback
import com.popcorn.live.ui.live.LivePreviewRequest
import com.popcorn.live.ui.live.LiveScreen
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
import com.popcorn.live.ui.media.movieResume
import com.popcorn.live.ui.media.rememberMoviePreview
import com.popcorn.live.ui.media.SeriesViewModel
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.CatalogPages
import com.popcorn.live.ui.navigation.CatalogSessionViewModel
import com.popcorn.live.ui.navigation.WarmCatalogOnStartup
import com.popcorn.live.ui.navigation.playbackQueue
import com.popcorn.live.ui.navigation.withLiveSource
import com.popcorn.live.ui.navigation.catalogReleaseYear
import com.popcorn.live.ui.media.mediaTitlePresentation
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.ui.player.EpisodeControls
import com.popcorn.live.ui.media.episodeDisplayTitle
import com.popcorn.live.ui.media.episodeLabel
import com.popcorn.live.ui.player.LiveRemoteInputState
import com.popcorn.live.ui.player.LiveCatalogueOffer
import com.popcorn.live.ui.player.LiveChannelControls
import com.popcorn.live.ui.player.LiveZapChannel
import com.popcorn.live.ui.player.PlaybackViewModel
import com.popcorn.live.ui.player.PlayerScreen
import com.popcorn.live.ui.profile.LocalCatalogProfile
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
                                    liveViewModel = catalog.live,
                                    liveState = liveState,
                                    moviesViewModelProvider = { catalog.movies },
                                    movieDetailsViewModelProvider = { catalog.movieDetails },
                                    seriesViewModelProvider = { catalog.series },
                                    playbackViewModel = catalog.playback,
                                    mediaCatalogRepository = catalog.services.mediaCatalogRepository,
                                    library = catalog.library,
                                    modalOpen = showSettings || (availableUpdate != null && !updateHandled),
                                    onOpenSettings = { showSettings = true },
                                    homeUpdate = {
                                        if (!showSettings && !updateHandled) {
                                            availableUpdate?.let { release ->
                                                UpdateDialog(container.updates, release) { updateHandled = true }
                                            }
                                        }
                                    },
                                    previewMode = previewMode,
                                    profilePickerOpen = profilePickerOpen,
                                )
                            }
                            if (showSettings && !profilePickerOpen) {
                                val profiles = checkNotNull(LocalCatalogProfile.current)
                                val popcornCategories by catalog.popcornCategories.collectAsStateWithLifecycle()
                                SettingsScreen(
                                    onManageProfiles = profiles.open,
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
    startup: StartupTransition?,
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
    var selectedSection by rememberSaveable { mutableStateOf(AppSection.Home) }
    val catalogStates = rememberSaveableStateHolder()
    var openGuideRequested by rememberSaveable { mutableStateOf(false) }
    var detailsFromHome by rememberSaveable { mutableStateOf(false) }
    var homeVisit by rememberSaveable { mutableIntStateOf(0) }
    var recent by remember { mutableStateOf(emptyList<Int>()) }
    LaunchedEffect(liveState.lastLiveChannel) {
        liveState.lastLiveChannel?.streamId?.let { id ->
            recent = (listOf(id) + recent.filterNot { it == id }).take(8)
        }
    }
    val homeChannels = remember(liveState.allChannels, liveState.sourcesByStreamId, liveState.lastLiveChannel, recent) {
        homeStations(liveState.lastLiveChannel, recent, liveState.allChannels, liveState.sourcesByStreamId)
    }
    val homeContent = remember(mediaCatalogRepository, library) { homeMedia(mediaCatalogRepository, library) }
    val homeMedia by homeContent.collectAsStateWithLifecycle(initialValue = HomeMedia())
    var viewport by remember { mutableStateOf(IntSize.Zero) }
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
    var catalogueOpenedFromLive by rememberSaveable { mutableStateOf(false) }
    var liveOriginSection by rememberSaveable { mutableStateOf(AppSection.Live) }
    var liveQueue by remember { mutableStateOf<List<LiveChannel>>(emptyList()) }
    var searchSection by rememberSaveable { mutableStateOf<AppSection?>(null) }
    var searchInDetails by rememberSaveable { mutableStateOf(false) }
    var searchMenu by rememberSaveable { mutableStateOf(CatalogMenuIds.ALL) }
    var searchLanguage by rememberSaveable { mutableStateOf<String?>(null) }
    var searchScopeLabel by rememberSaveable { mutableStateOf("") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val displayedSection = if (searchInDetails) searchSection ?: selectedSection else selectedSection
    val searchFocus = rememberCatalogSearchFocusState()
    val searchTrigger = remember { FocusRequester() }
    var restoreSearchTrigger by remember { mutableStateOf(false) }
    val searchVisible = searchSection != null && !searchInDetails && !catalogueOpenedFromLive && playback == null
    LaunchedEffect(profilePickerOpen, searchVisible) {
        if (profilePickerOpen || searchVisible) previewRequest = null
    }
    val openSearch = CatalogSearchAction(
        focus = searchTrigger,
        restoreFocus = restoreSearchTrigger && !searchVisible && playback == null,
        onFocusRestored = { restoreSearchTrigger = false },
    ) {
        searchFocus.reset()
        searchQuery = ""
        searchInDetails = false
        searchSection = if (selectedSection == AppSection.Home) AppSection.Live else selectedSection
        searchMenu = CatalogMenuIds.ALL
        searchLanguage = null
        searchScopeLabel = ""
        when (selectedSection) {
            AppSection.Home -> Unit
            AppSection.Live -> {
                searchMenu = liveState.selectedMenuItemId
                searchScopeLabel = liveState.menuItems.firstOrNull { it.id == searchMenu }?.title.orEmpty()
            }
            AppSection.Movies, AppSection.Series -> {
                val state = if (selectedSection == AppSection.Movies) {
                    moviesViewModelProvider().uiState.value
                } else seriesViewModelProvider().uiState.value
                searchMenu = state.selectedMenuItemId
                searchLanguage = state.selectedLanguage
                searchScopeLabel = state.menuItems.firstOrNull { it.id == searchMenu }?.title.orEmpty()
            }
        }
    }
    val switchSearch: (CatalogSearchKind) -> Unit = { kind ->
        searchFocus.reset()
        searchSection = when (kind) {
            CatalogSearchKind.Live -> AppSection.Live
            CatalogSearchKind.Movies -> AppSection.Movies
            CatalogSearchKind.Series -> AppSection.Series
        }
    }
    val closeSearch: () -> Unit = {
        searchSection = null
        searchInDetails = false
        restoreSearchTrigger = true
    }

    fun startLive(channel: LiveChannel, global: Boolean = false) {
        liveOriginSection = selectedSection
        liveQueue = liveState.playbackQueue(channel, global)
        playbackViewModel.selectLiveChannel(channel)
    }

    val onSectionSelected: (AppSection) -> Unit = selectTab@{ section ->
        if (section == selectedSection) return@selectTab
        val previousSection = selectedSection
        if (section == AppSection.Home && !detailsFromHome) homeVisit++
        if (section != AppSection.Live) openGuideRequested = false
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

    // Registered before guide and detail callbacks so Back closes the innermost surface first.
    BackHandler(
        enabled = selectedSection != AppSection.Home && playback == null &&
            searchSection == null && !profilePickerOpen && !catalogueOpenedFromLive,
    ) { onSectionSelected(AppSection.Home) }

    val returnAfterDetails: () -> Unit = {
        if (detailsFromHome) {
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
    val homePreview = if (
        displayedSection == AppSection.Home && startup == null && !searchVisible && !profilePickerOpen &&
        !modalOpen && previewMode != LivePreviewMode.Off && backgroundId != null && viewport.width > 0 &&
        lifecycleState.isAtLeast(Lifecycle.State.RESUMED) && readyPreview?.fullscreenKey == null
    ) {
        val frame = Rect(0f, 0f, viewport.width.toFloat(), viewport.height.toFloat())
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
        LocalCatalogSearch provides openSearch,
        LocalChannelLogoColors provides remember(liveViewModel) { ChannelLogoColors() },
        LocalMediaCardLoader provides mediaCardLoader,
    ) {
    val catalogInput = if (startup != null) Modifier.clearAndSetSemantics { } else Modifier
    Box(Modifier.fillMaxSize().onSizeChanged { viewport = it }.background(Color.Black).then(catalogInput)) {
        // Keep the video surface mounted at the same position in the composition on OK.
        if (activePreview != null) {
            key(activePreview.streamId, displayedSection == AppSection.Home) {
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
                LiveChannelControls(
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
                        if (selectedSection == AppSection.Home && searchSection == null) homeVisit++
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
                            target.itemId.toIntOrNull()?.let { movieDetailsViewModelProvider().onMovieEnded(it) }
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
                prepareLive = startup?.preparingNavigation == true && liveState.visibleChannels.isNotEmpty(),
            ) { page, active ->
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
                            visit = homeVisit,
                            videoReady = homePreview != null && readyPreview?.request == homePreview,
                            featured = sportsPosters.firstOrNull { it.channel != null },
                            channels = homeChannels,
                            sourcesByStreamId = liveState.sourcesByStreamId,
                            guides = programmeGuides,
                            now = rememberProgrammeClock(null),
                            visible = ready && selectedPlayback == null && !modalOpen && !profilePickerOpen && !searchVisible,
                            onOpenGuide = {
                                openGuideRequested = true
                                onSectionSelected(AppSection.Live)
                            },
                            onDetails = { item ->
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
                            programmeGuides = programmeGuides,
                            onLoadProgrammeWindow = liveViewModel::loadProgrammeWindow,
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
                                    backdropUrl = movieDetailsState.details?.takeIf { it.movie.id == movie.id }?.backdropUrl,
                                )
                            },
                            onFavoriteToggled = moviesViewModel::toggleFavorite,
                            onResumeSelected = playbackViewModel::selectResume,
                            onBackFromDetails = {
                                movieDetailsViewModel.clearSelection()
                                searchInDetails = false
                                returnAfterDetails()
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
                            onResumeSelected = playbackViewModel::selectResume,
                            onBackFromDetails = {
                                seriesViewModel.clearSeriesSelection()
                                searchInDetails = false
                                returnAfterDetails()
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
        if (searchVisible) {
            val section = searchSection
            val useOriginFilters = section == selectedSection
            val menu = if (useOriginFilters) searchMenu else CatalogMenuIds.ALL
            val language = searchLanguage.takeIf { useOriginFilters }
            val label = if (useOriginFilters) searchScopeLabel else ""
            val expand = {
                searchMenu = CatalogMenuIds.ALL
                searchLanguage = null
                searchScopeLabel = ""
            }
            if (section == AppSection.Live) {
                val results = remember(searchQuery, menu) { liveViewModel.searchResults(searchQuery, menu) }
                CatalogSearchRoute(
                    kind = CatalogSearchKind.Live,
                    query = searchQuery,
                    scopeLabel = label,
                    language = null,
                    canExpand = menu != CatalogMenuIds.ALL,
                    results = results,
                    loadingCatalog = liveState.isInitialCatalogLoading || (liveState.blockingError != null && liveState.isRefreshing),
                    catalogReadFailed = liveState.blockingError != null && !liveState.isRefreshing,
                    focusState = searchFocus,
                    itemKey = { it.streamId.toString() },
                    itemRow = { channel ->
                        val sources = liveState.sourcesByStreamId[channel.streamId].orEmpty()
                        CatalogSearchResult(
                            channel.streamId.toString(), channel.name, channel.streamIcon,
                            channelSources = sources,
                            metadata = listOfNotNull(
                                if (sources.size > 1) "${sources.size} sources" else null,
                                programmeGuides[channel.streamId]?.now(System.currentTimeMillis())?.title,
                            ),
                        )
                    },
                    onQueryChange = { searchQuery = it },
                    onKindSelected = switchSearch,
                    onRetry = { liveViewModel.refresh() },
                    onExpand = expand,
                    onItemSelected = { channel -> startLive(channel, global = menu == CatalogMenuIds.ALL) },
                    onBack = closeSearch,
                )
            } else if (section == AppSection.Movies || section == AppSection.Series) {
                val movies = section == AppSection.Movies
                val viewModel = if (movies) moviesViewModelProvider() else seriesViewModelProvider()
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val results = remember(viewModel, searchQuery, menu, language) {
                    val restoreId = searchFocus.resultKey?.toIntOrNull().takeIf {
                        movies && searchFocus.area == SearchFocusArea.Results
                    }
                    viewModel.searchResults(searchQuery, menu, language, restoreId)
                }
                val unavailable = state.blockingError != null || (state.catalogReadFailed && state.isCatalogPreview)
                CatalogSearchRoute(
                    kind = if (movies) CatalogSearchKind.Movies else CatalogSearchKind.Series,
                    query = searchQuery,
                    scopeLabel = label,
                    language = language,
                    canExpand = menu != CatalogMenuIds.ALL || language != null,
                    results = results,
                    loadingCatalog = (unavailable && state.isRefreshing) ||
                        (state.categories.isEmpty() && state.metadata.lastSuccessfulRefreshAt == null && !unavailable),
                    catalogReadFailed = unavailable && !state.isRefreshing,
                    focusState = searchFocus,
                    itemKey = { it.id.toString() },
                    preview = { rememberMoviePreview(it, null, null, viewModel::loadFocusDetails) },
                    cardRevision = state.movieRevision ?: state.metadata.lastSuccessfulRefreshAt,
                    itemRow = { item ->
                        val presentation = mediaTitlePresentation(item.name, item.releaseDate)
                        CatalogSearchResult(
                            key = item.id.toString(),
                            title = presentation.title,
                            imageUrl = item.posterUrl,
                            versionLabels = presentation.versionLabels,
                            metadata = listOfNotNull(catalogReleaseYear(item.releaseDate), item.genre),
                            resumePositionMillis = if (movies) {
                                item.movieResume(state.progressByItemId[item.id.toString()])?.positionMillis
                            } else null,
                        )
                    },
                    onQueryChange = { searchQuery = it },
                    onKindSelected = switchSearch,
                    onRetry = { viewModel.refresh() },
                    onExpand = expand,
                    onItemSelected = { item ->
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
