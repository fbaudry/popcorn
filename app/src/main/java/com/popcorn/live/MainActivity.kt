package com.popcorn.live

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.config.ConfigScreen
import com.popcorn.live.ui.config.ConfigViewModel
import com.popcorn.live.ui.live.LiveScreen
import com.popcorn.live.ui.live.LiveViewModel
import com.popcorn.live.ui.live.rememberProgrammeClock
import com.popcorn.live.ui.live.programmeTimeRange
import com.popcorn.live.ui.player.PlayerProgramInfo
import com.popcorn.live.ui.media.MediaScreen
import com.popcorn.live.ui.media.MoviesViewModel
import com.popcorn.live.ui.media.MovieDetailsViewModel
import com.popcorn.live.ui.media.SeriesViewModel
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.player.EpisodeControls
import com.popcorn.live.ui.media.episodeLabel
import com.popcorn.live.ui.player.LiveRemoteInputState
import com.popcorn.live.ui.player.LiveChannelControls
import com.popcorn.live.ui.player.PlaybackViewModel
import com.popcorn.live.ui.player.PlayerScreen
import com.popcorn.live.ui.theme.PopcornTheme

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

    private val liveViewModel by viewModels<LiveViewModel> {
        val container = (application as PopcornApplication).container
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val services = container.requireXtreamServices()
                @Suppress("UNCHECKED_CAST")
                return LiveViewModel(
                    repository = services.liveCatalogRepository,
                    programmeRepository = services.liveProgrammeRepository,
                    userLibraryRepository = container.userLibraryRepository,
                ) as T
            }
        }
    }

    private val moviesViewModel by viewModels<MoviesViewModel> {
        val container = (application as PopcornApplication).container
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val services = container.requireXtreamServices()
                @Suppress("UNCHECKED_CAST")
                return MoviesViewModel(
                    repository = services.mediaCatalogRepository,
                    userLibraryRepository = container.userLibraryRepository,
                ) as T
            }
        }
    }

    private val movieDetailsViewModel by viewModels<MovieDetailsViewModel> {
        val container = (application as PopcornApplication).container
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return MovieDetailsViewModel(container.requireXtreamServices().mediaCatalogRepository) as T
            }
        }
    }

    private val seriesViewModel by viewModels<SeriesViewModel> {
        val container = (application as PopcornApplication).container
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val services = container.requireXtreamServices()
                @Suppress("UNCHECKED_CAST")
                return SeriesViewModel(
                    repository = services.mediaCatalogRepository,
                    userLibraryRepository = container.userLibraryRepository,
                ) as T
            }
        }
    }

    private val playbackViewModel by viewModels<PlaybackViewModel> {
        val container = (application as PopcornApplication).container
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val services = container.requireXtreamServices()
                @Suppress("UNCHECKED_CAST")
                return PlaybackViewModel(
                    xtreamUrlFactory = services.xtreamUrlFactory,
                    userLibraryRepository = container.userLibraryRepository,
                ) as T
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PopcornTheme {
                val configState by configViewModel.uiState.collectAsStateWithLifecycle()
                if (!configState.isConfigured) {
                    ConfigScreen(
                        state = configState,
                        onBaseUrlChanged = configViewModel::onBaseUrlChanged,
                        onUsernameChanged = configViewModel::onUsernameChanged,
                        onPasswordChanged = configViewModel::onPasswordChanged,
                        onSave = configViewModel::save,
                    )
                } else {
                    PopcornAppContent(
                        liveViewModel = liveViewModel,
                        moviesViewModelProvider = { moviesViewModel },
                        movieDetailsViewModelProvider = { movieDetailsViewModel },
                        seriesViewModelProvider = { seriesViewModel },
                        playbackViewModel = playbackViewModel,
                    )
                }
            }
        }
    }
}

@Composable
private fun PopcornAppContent(
    liveViewModel: LiveViewModel,
    moviesViewModelProvider: () -> MoviesViewModel,
    movieDetailsViewModelProvider: () -> MovieDetailsViewModel,
    seriesViewModelProvider: () -> SeriesViewModel,
    playbackViewModel: PlaybackViewModel,
) {
    var selectedSection by rememberSaveable { mutableStateOf(AppSection.Live) }
    val catalogStates = rememberSaveableStateHolder()
    val liveState by liveViewModel.uiState.collectAsStateWithLifecycle()
    val programmeGuides by liveViewModel.programmeGuides.collectAsStateWithLifecycle()
    val playback by playbackViewModel.selectedPlayback.collectAsStateWithLifecycle()

    val onSectionSelected: (AppSection) -> Unit = { section ->
        val previousSection = selectedSection
        selectedSection = section
        playbackViewModel.closePlayback()
        if (previousSection == AppSection.Series && section != AppSection.Series) {
            seriesViewModelProvider().clearSeriesSelection()
        }
        if (previousSection == AppSection.Movies && section != AppSection.Movies) {
            movieDetailsViewModelProvider().clearSelection()
        }
    }

    val selectedPlayback = playback
    if (selectedPlayback != null) {
        // Keep zapping order stable while last-played state updates the Favorites catalog.
        val liveQueue = remember { liveState.visibleChannels.toList() }
        val liveRemoteInput = remember { LiveRemoteInputState() }
        val liveChannelControls = selectedPlayback.liveChannelId?.let { streamId ->
            val now = rememberProgrammeClock()
            val guide = programmeGuides[streamId]
            LaunchedEffect(streamId, now / 60_000) { liveViewModel.loadProgrammes(streamId) }
            LiveChannelControls(
                canChangeChannel = liveQueue.size > 1,
                onPreviousChannel = { playbackViewModel.switchLiveChannel(-1, liveQueue) },
                onNextChannel = { playbackViewModel.switchLiveChannel(1, liveQueue) },
                currentProgram = guide?.now(now)?.let {
                    PlayerProgramInfo(it.title, programmeTimeRange(it), it.progressAt(now))
                },
                nextProgram = guide?.next(now)?.let { PlayerProgramInfo(it.title, programmeTimeRange(it)) },
                isLoadingPrograms = guide?.isLoading == true,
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
                onBack = playbackViewModel::closePlayback,
                liveRemoteInputState = liveRemoteInput,
                liveChannelControls = liveChannelControls,
                startPositionMillis = selectedPlayback.startPositionMillis,
                onPlaybackProgress = { position, duration ->
                    playbackViewModel.recordPlaybackProgress(selectedPlayback, position, duration)
                },
                onPlaybackEnded = { playbackViewModel.onPlaybackEnded(selectedPlayback) },
                episodeControls = selectedPlayback.seriesQueue?.let { queue ->
                    EpisodeControls(
                        nextEpisodeLabel = queue.nextEpisode?.let { episodeLabel(it) },
                        onNextEpisode = { playbackViewModel.playNextEpisode(selectedPlayback.content.key) },
                    )
                },
            )
        }
        return
    }

    catalogStates.SaveableStateProvider(selectedSection.name) {
        when (selectedSection) {
            AppSection.Live -> {
                LiveScreen(
                    state = liveState,
                    selectedSection = selectedSection,
                    onSectionSelected = onSectionSelected,
                    onMenuItemSelected = liveViewModel::onMenuItemSelected,
                    onSearchChanged = liveViewModel::onSearchChanged,
                    onRefresh = { liveViewModel.refresh() },
                    onChannelSelected = playbackViewModel::selectLiveChannel,
                    onFavoriteToggled = liveViewModel::toggleFavorite,
                    programmeGuides = programmeGuides,
                    onLoadProgrammes = liveViewModel::loadProgrammes,
                )
            }

            AppSection.Movies -> {
                val moviesViewModel = remember { moviesViewModelProvider() }
                val movieDetailsViewModel = remember { movieDetailsViewModelProvider() }
                val moviesState by moviesViewModel.uiState.collectAsStateWithLifecycle()
                val movieDetailsState by movieDetailsViewModel.uiState.collectAsStateWithLifecycle()
                MediaScreen(
                    section = AppSection.Movies,
                    kind = MediaKind.Movies,
                    state = moviesState,
                    selectedSection = selectedSection,
                    onSectionSelected = onSectionSelected,
                    onMenuItemSelected = moviesViewModel::onMenuItemSelected,
                    onSearchChanged = moviesViewModel::onSearchChanged,
                    onRefresh = { moviesViewModel.refresh() },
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
                    onBackFromDetails = movieDetailsViewModel::clearSelection,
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
                    selectedSection = selectedSection,
                    onSectionSelected = onSectionSelected,
                    onMenuItemSelected = seriesViewModel::onMenuItemSelected,
                    onSearchChanged = seriesViewModel::onSearchChanged,
                    onRefresh = { seriesViewModel.refresh() },
                    onItemSelected = seriesViewModel::onSeriesSelected,
                    onFavoriteToggled = seriesViewModel::toggleFavorite,
                    onResumeSelected = { progress ->
                        seriesViewModel.onSeriesResumeSelected(progress) { playbackViewModel.selectResume(progress) }
                    },
                    onBackFromDetails = seriesViewModel::clearSeriesSelection,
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
