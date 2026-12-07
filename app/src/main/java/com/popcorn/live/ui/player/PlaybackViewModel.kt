package com.popcorn.live.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.MediaCatalogRepository
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.SeriesEpisode
import com.popcorn.live.ui.media.episodeDisplayTitle
import com.popcorn.live.ui.media.episodeLabel
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import com.popcorn.live.user.UserLibraryRepository
import com.popcorn.live.user.toLibraryItemKind
import com.popcorn.live.xtream.XtreamUrlFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class PlaybackViewModel(
    xtreamUrlFactory: XtreamUrlFactory,
    private val userLibraryRepository: UserLibraryRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val mediaCatalogRepository: MediaCatalogRepository? = null,
) : ViewModel() {
    private val playbackUrlFactory = PlaybackUrlFactory(xtreamUrlFactory)
    private val _selectedPlayback = MutableStateFlow<SelectedPlayback?>(null)

    private var sessionId = 0L
    private val progressWrites = Mutex()
    private val progressSessions = mutableMapOf<Pair<LibraryItemKind, String>, String>()
    private var retired = false
    private var confirmedLiveKey: String? = null
    private var parkedLivePlayback: SelectedPlayback? = null
    private var resumeQueueJob: Job? = null

    val selectedPlayback: StateFlow<SelectedPlayback?> = _selectedPlayback.asStateFlow()

    internal val homeResumes: Flow<List<PlaybackProgress>> = combine(
        userLibraryRepository.progress(LibraryItemKind.Movies),
        userLibraryRepository.progress(LibraryItemKind.Series),
        mediaCatalogRepository?.metadata(MediaKind.Movies) ?: flowOf(CatalogMetadata()),
        mediaCatalogRepository?.metadata(MediaKind.Series) ?: flowOf(CatalogMetadata()),
    ) { movies, series, movieCatalog, seriesCatalog ->
        val recent = (movies + series.distinctBy { it.parentId ?: it.itemId }).sortedByDescending { it.updatedAtMillis }
        val available = ArrayList<PlaybackProgress>(HOME_RESUME_COUNT)
        for (progress in recent) {
            val known = when (progress.kind) {
                LibraryItemKind.Movies -> movieCatalog.lastSuccessfulRefreshAt != null
                LibraryItemKind.Series -> seriesCatalog.lastSuccessfulRefreshAt != null
                LibraryItemKind.Live -> continue
            }
            if (!known || hasCatalogItem(progress)) available.add(progress)
            if (available.size == HOME_RESUME_COUNT) break
        }
        available
    }.flowOn(dispatcher)

    private suspend fun hasCatalogItem(progress: PlaybackProgress): Boolean {
        val repository = mediaCatalogRepository ?: return true
        val (kind, id) = when (progress.kind) {
            LibraryItemKind.Movies -> MediaKind.Movies to progress.itemId.toIntOrNull()
            LibraryItemKind.Series -> MediaKind.Series to progress.parentId?.toIntOrNull()
            LibraryItemKind.Live -> return false
        }
        if (id == null) return false
        return try {
            repository.item(kind, id) != null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            true
        }
    }

    internal fun programmeMatch(title: String): Flow<MediaItem?> =
        mediaCatalogRepository?.programmeMatch(title)?.flowOn(dispatcher) ?: flowOf(null)

    fun parkLivePlayback(programmeStartAtMillis: Long): Boolean {
        val current = _selectedPlayback.value?.takeIf { it.liveChannelId != null } ?: return false
        parkedLivePlayback = current.copy(suppressedCatalogueProgrammeStart = programmeStartAtMillis)
        return true
    }

    fun restoreLivePlayback(): Boolean {
        val playback = parkedLivePlayback ?: return false
        parkedLivePlayback = null
        val originalKey = playback.content.key.substringBeforeLast('-')
        startPlayback(playback.copy(content = playback.content.copy(key = originalKey)))
        return true
    }

    fun clearParkedLivePlayback() {
        parkedLivePlayback = null
    }

    fun liveUrlsFor(streamId: Int): PlaybackUrls = playbackUrlFactory.liveUrlsFor(streamId)

    fun selectLiveChannel(channel: LiveChannel) {
        startPlayback(playbackForLiveChannel(channel))
    }

    fun onFirstFrameRendered(playbackKey: String) {
        if (retired || confirmedLiveKey == playbackKey) return
        val playback = _selectedPlayback.value?.takeIf { it.content.key == playbackKey } ?: return
        val streamId = playback.liveChannelId ?: return
        confirmedLiveKey = playbackKey
        writeProgress { userLibraryRepository.recordLastLiveChannel(streamId) }
    }

    fun selectMovie(
        movie: MediaItem,
        progress: PlaybackProgress? = null,
    ) {
        val title = catalogDisplayTitle(movie.name)
        startPlayback(SelectedPlayback(
            content = PlayerContent(
                key = "movie-${movie.id}",
                title = title,
                imageUrl = movie.posterUrl,
                label = "FILM",
            ),
            urls = playbackUrlFactory.movieUrlsFor(
                streamId = movie.id,
                extension = movie.containerExtension,
            ),
            startPositionMillis = progress?.positionMillis ?: 0L,
            progressTarget = PlaybackProgressTarget(
                kind = movie.kind.toLibraryItemKind(),
                itemId = movie.id.toString(),
                parentId = null,
                title = title,
                imageUrl = movie.posterUrl,
                containerExtension = movie.containerExtension,
            ),
        ))
    }

    fun selectEpisode(
        series: MediaItem,
        episode: SeriesEpisode,
        progress: PlaybackProgress? = null,
        episodes: List<SeriesEpisode> = listOf(episode),
    ) {
        val seriesTitle = catalogDisplayTitle(series.name)
        val title = "$seriesTitle · ${episodeLabel(episode)} · ${episodeDisplayTitle(seriesTitle, episode)}"
        startPlayback(
            SelectedPlayback(
                content = PlayerContent(
                    key = "series-${episode.id}", title = seriesTitle, imageUrl = series.posterUrl,
                    label = "${episodeLabel(episode)} · ${episodeDisplayTitle(seriesTitle, episode)}",
                ),
                urls = playbackUrlFactory.seriesUrlsFor(episode.id, episode.containerExtension),
                startPositionMillis = progress?.positionMillis ?: 0L,
                progressTarget = PlaybackProgressTarget(
                    kind = LibraryItemKind.Series, itemId = episode.id, parentId = series.id.toString(),
                    title = title, imageUrl = series.posterUrl, containerExtension = episode.containerExtension,
                ),
                seriesQueue = SeriesPlaybackQueue(
                    series = series,
                    episodes = episodes.sortedWith(compareBy(SeriesEpisode::season, SeriesEpisode::episodeNumber))
                        .distinctBy { it.id },
                    currentEpisodeId = episode.id,
                ),
            ),
        )
    }

    fun playNextEpisode(playbackKey: String) {
        val current = _selectedPlayback.value?.takeIf { it.content.key == playbackKey } ?: return
        val queue = current.seriesQueue ?: return
        val next = queue.nextEpisode ?: return
        selectEpisode(queue.series, next, episodes = queue.episodes)
    }

    fun onPlaybackEnded(playback: SelectedPlayback) {
        val target = playback.progressTarget ?: return
        if (retired || _selectedPlayback.value?.content?.key != playback.content.key) return
        progressSessions.remove(target.kind to target.itemId)
        if (target.kind != LibraryItemKind.Series || target.parentId == null) return
        writeProgress { userLibraryRepository.setEpisodeWatched(target.parentId, target.itemId, true) }
    }

    fun selectResume(progress: PlaybackProgress) {
        startPlayback(when (progress.kind) {
            LibraryItemKind.Movies -> progress.itemId.toIntOrNull()?.let { streamId ->
                SelectedPlayback(
                    content = PlayerContent(
                        key = "resume-movie-${progress.itemId}",
                        title = progress.title,
                        imageUrl = progress.imageUrl,
                        label = "FILM",
                    ),
                    urls = playbackUrlFactory.movieUrlsFor(
                        streamId = streamId,
                        extension = progress.containerExtension,
                    ),
                    startPositionMillis = progress.positionMillis,
                    progressTarget = progress.toTarget(),
                )
            }
            LibraryItemKind.Series -> SelectedPlayback(
                content = PlayerContent(
                    key = "resume-series-${progress.itemId}",
                    title = progress.title,
                    imageUrl = progress.imageUrl,
                    label = "ÉPISODE",
                ),
                urls = playbackUrlFactory.seriesUrlsFor(
                    episodeId = progress.itemId,
                    extension = progress.containerExtension,
                ),
                startPositionMillis = progress.positionMillis,
                progressTarget = progress.toTarget(),
            )
            LibraryItemKind.Live -> null
        })
        val repository = mediaCatalogRepository ?: return
        if (progress.kind != LibraryItemKind.Series) return
        val seriesId = progress.parentId?.toIntOrNull() ?: return
        val playbackKey = _selectedPlayback.value?.content?.key ?: return
        resumeQueueJob = viewModelScope.launch {
            val queue = try {
                withContext(dispatcher) {
                    val series = repository.item(MediaKind.Series, seriesId) ?: return@withContext null
                    val episodes = repository.seriesDetails(series).episodes
                    if (episodes.none { it.id == progress.itemId }) return@withContext null
                    SeriesPlaybackQueue(
                        series,
                        episodes.sortedWith(compareBy(SeriesEpisode::season, SeriesEpisode::episodeNumber)).distinctBy { it.id },
                        progress.itemId,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                return@launch
            } ?: return@launch
            val current = _selectedPlayback.value?.takeIf { it.content.key == playbackKey } ?: return@launch
            _selectedPlayback.value = current.copy(seriesQueue = queue)
        }
    }

    fun switchLiveChannel(offset: Int, visibleChannels: List<LiveChannel>) {
        val currentChannelId = _selectedPlayback.value?.liveChannelId ?: return
        if (visibleChannels.size < 2) {
            return
        }

        val currentIndex = visibleChannels.indexOfFirst { channel ->
            channel.streamId == currentChannelId
        }
        if (currentIndex == -1) {
            return
        }

        val nextIndex = (currentIndex + offset + visibleChannels.size) % visibleChannels.size
        selectLiveChannel(visibleChannels[nextIndex])
    }

    fun closePlayback() {
        resumeQueueJob?.cancel()
        resumeQueueJob = null
        _selectedPlayback.value = null
    }

    fun recordPlaybackProgress(
        playback: SelectedPlayback,
        positionMillis: Long,
        durationMillis: Long,
        terminal: Boolean = false,
    ) {
        val target = playback.progressTarget ?: return
        val targetId = target.kind to target.itemId
        if (retired || progressSessions[targetId] != playback.content.key) return
        if (!terminal && _selectedPlayback.value?.content?.key != playback.content.key) return
        if (terminal) progressSessions.remove(targetId)
        writeProgress {
            userLibraryRepository.recordProgress(
                kind = target.kind,
                itemId = target.itemId,
                parentId = target.parentId,
                title = target.title,
                imageUrl = target.imageUrl,
                containerExtension = target.containerExtension,
                positionMillis = positionMillis,
                durationMillis = durationMillis,
            )
        }
    }

    private fun writeProgress(write: suspend () -> Unit) {
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            progressWrites.withLock { withContext(dispatcher) { write() } }
        }
    }

    internal suspend fun retire() {
        retired = true
        progressSessions.clear()
        closePlayback()
        clearParkedLivePlayback()
        progressWrites.withLock { }
    }

    private fun startPlayback(playback: SelectedPlayback?) {
        if (retired) return
        resumeQueueJob?.cancel()
        resumeQueueJob = null
        val selected = playback?.copy(
            content = playback.content.copy(key = "${playback.content.key}-${++sessionId}"),
        )
        selected?.progressTarget?.let { target ->
            progressSessions[target.kind to target.itemId] = selected.content.key
        }
        _selectedPlayback.value = selected
    }

    private fun playbackForLiveChannel(channel: LiveChannel): SelectedPlayback =
        SelectedPlayback(
            content = PlayerContent(
                key = "live-${channel.streamId}",
                title = channel.name,
                imageUrl = channel.streamIcon,
                label = "LIVE",
            ),
            urls = liveUrlsFor(channel.streamId),
            liveChannelId = channel.streamId,
            liveChannel = channel,
        )

    private companion object {
        const val HOME_RESUME_COUNT = 2
    }
}

data class SelectedPlayback(
    val content: PlayerContent,
    val urls: PlaybackUrls,
    val liveChannelId: Int? = null,
    val startPositionMillis: Long = 0L,
    val progressTarget: PlaybackProgressTarget? = null,
    val seriesQueue: SeriesPlaybackQueue? = null,
    val suppressedCatalogueProgrammeStart: Long? = null,
    val liveChannel: LiveChannel? = null,
)

data class SeriesPlaybackQueue(
    val series: MediaItem,
    val episodes: List<SeriesEpisode>,
    val currentEpisodeId: String,
) {
    val nextEpisode: SeriesEpisode?
        get() {
            val index = episodes.indexOfFirst { it.id == currentEpisodeId }
            return if (index >= 0) episodes.getOrNull(index + 1) else null
        }
}

data class PlaybackProgressTarget(
    val kind: LibraryItemKind,
    val itemId: String,
    val parentId: String?,
    val title: String,
    val imageUrl: String?,
    val containerExtension: String?,
)

private fun PlaybackProgress.toTarget() = PlaybackProgressTarget(
    kind = kind,
    itemId = itemId,
    parentId = parentId,
    title = title,
    imageUrl = imageUrl,
    containerExtension = containerExtension,
)
