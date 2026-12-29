package com.popcorn.live.ui.player

import android.database.sqlite.SQLiteException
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
import com.popcorn.live.ui.media.mediaTitlePresentation
import com.popcorn.live.ui.media.movieDeclaration
import com.popcorn.live.ui.media.movieResume
import com.popcorn.live.ui.media.movieTitleWithoutYear
import com.popcorn.live.ui.media.movieYear
import com.popcorn.live.ui.media.seasonLabel
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.navigation.catalogReleaseYear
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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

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
    private class ProgressSession(val key: String) {
        var saved: Pair<Long, Long>? = null
    }

    private val progressSessions = mutableMapOf<Pair<LibraryItemKind, String>, ProgressSession>()
    private val saveFailures = Channel<Unit>(Channel.CONFLATED)
    internal val resumeSaveFailures = saveFailures.receiveAsFlow()
    private var retired = false
    private var confirmedPlaybackKey: String? = null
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

    fun parkLivePlayback(programmeStartAtMillis: Long? = null): Boolean {
        val current = _selectedPlayback.value?.takeIf { it.liveChannelId != null } ?: return false
        parkedLivePlayback = if (programmeStartAtMillis == null) current else {
            current.copy(suppressedCatalogueProgrammeStart = programmeStartAtMillis)
        }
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
        if (retired || confirmedPlaybackKey == playbackKey) return
        val playback = _selectedPlayback.value?.takeIf { it.content.key == playbackKey } ?: return
        confirmedPlaybackKey = playbackKey
        playback.progressTarget?.let { target ->
            // Media3 exposes the requested position and sometimes duration before playback starts.
            progressSessions[target.kind to target.itemId] = ProgressSession(playbackKey)
            return
        }
        val streamId = playback.liveChannelId ?: return
        writeProgress { userLibraryRepository.recordLastLiveChannel(streamId) }
    }

    fun selectMovie(
        movie: MediaItem,
        progress: PlaybackProgress? = null,
        backdropUrl: String? = null,
    ) {
        val title = catalogDisplayTitle(movie.name)
        startPlayback(SelectedPlayback(
            content = moviePlayerContent("movie-${movie.id}", movie.name, movie.posterUrl, movie.releaseDate, backdropUrl),
            urls = playbackUrlFactory.movieUrlsFor(
                streamId = movie.id,
                extension = movie.containerExtension,
            ),
            startPositionMillis = movie.movieResume(progress)?.positionMillis ?: 0L,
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
        backdropUrl: String? = null,
    ) {
        val content = episodePlayerContent("series-${episode.id}", series, episode, backdropUrl)
        startPlayback(
            SelectedPlayback(
                content = content,
                urls = playbackUrlFactory.seriesUrlsFor(episode.id, episode.containerExtension),
                startPositionMillis = progress?.positionMillis ?: 0L,
                progressTarget = PlaybackProgressTarget(
                    kind = LibraryItemKind.Series, itemId = episode.id, parentId = series.id.toString(),
                    title = "${content.label} · ${content.title}", imageUrl = series.posterUrl, containerExtension = episode.containerExtension,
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
        selectEpisode(queue.series, next, episodes = queue.episodes, backdropUrl = current.content.backdropUrl)
    }

    fun onPlaybackEnded(playback: SelectedPlayback, positionMillis: Long? = null, durationMillis: Long = 0L): Boolean {
        val target = playback.progressTarget ?: return false
        if (retired || _selectedPlayback.value?.content?.key != playback.content.key) return false
        val id = target.kind to target.itemId
        if (progressSessions[id]?.key != playback.content.key) return false
        // Media3 can replay a film or an episode without a queue on the same player.
        confirmedPlaybackKey = null
        if (target.kind == LibraryItemKind.Series && target.parentId != null) {
            // Marking an episode watched also removes its resume in the same transaction.
            writeProgress(terminal = true) { userLibraryRepository.setEpisodeWatched(target.parentId, target.itemId, true) }
        } else if (positionMillis != null) {
            recordPlaybackProgress(playback, positionMillis, durationMillis, terminal = true)
        }
        progressSessions.remove(id)
        return true
    }

    fun selectResume(progress: PlaybackProgress) {
        startPlayback(when (progress.kind) {
            LibraryItemKind.Movies -> progress.itemId.toIntOrNull()?.let { streamId ->
                SelectedPlayback(
                    content = moviePlayerContent("resume-movie-${progress.itemId}", progress.title, progress.imageUrl),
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
            val (queue, backdropUrl) = try {
                withContext(dispatcher) {
                    val series = repository.item(MediaKind.Series, seriesId) ?: return@withContext null
                    val details = repository.seriesDetails(series)
                    val episodes = details.episodes
                    if (episodes.none { it.id == progress.itemId }) return@withContext null
                    SeriesPlaybackQueue(
                        series,
                        episodes.sortedWith(compareBy(SeriesEpisode::season, SeriesEpisode::episodeNumber)).distinctBy { it.id },
                        progress.itemId,
                    ) to details.backdropUrl
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                return@launch
            } ?: return@launch
            val current = _selectedPlayback.value?.takeIf { it.content.key == playbackKey } ?: return@launch
            val episode = queue.episodes.first { it.id == queue.currentEpisodeId }
            _selectedPlayback.value = current.copy(
                seriesQueue = queue,
                content = episodePlayerContent(playbackKey, queue.series, episode, backdropUrl),
            )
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
        val session = progressSessions[targetId] ?: return
        if (retired || session.key != playback.content.key) return
        if (!terminal && _selectedPlayback.value?.content?.key != playback.content.key) return
        if (terminal) progressSessions.remove(targetId)
        writeProgress(terminal) {
            val point = positionMillis to durationMillis
            if (session.saved == point) return@writeProgress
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
            session.saved = point
        }
    }

    private fun writeProgress(terminal: Boolean = false, write: suspend () -> Unit) {
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            progressWrites.withLock {
                try {
                    withContext(dispatcher) { write() }
                } catch (failure: Exception) {
                    if (failure !is SQLiteException && failure !is IOException) throw failure
                    if (terminal && !retired) saveFailures.trySend(Unit)
                }
            }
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
            // A late disposal from an older player must not overwrite the new selection.
            progressSessions.remove(target.kind to target.itemId)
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

private fun episodePlayerContent(
    key: String,
    series: MediaItem,
    episode: SeriesEpisode,
    backdropUrl: String?,
): PlayerContent {
    val seriesTitle = catalogDisplayTitle(series.name)
    return PlayerContent(
        key = key,
        title = episodeDisplayTitle(seriesTitle, episode),
        imageUrl = series.posterUrl,
        label = "$seriesTitle · ${episodeLabel(episode)}",
        backdropUrl = backdropUrl,
        loadingTitle = seriesTitle,
        loadingLabel = "${seasonLabel(episode.season)}  /  Épisode ${episode.episodeNumber}",
    )
}

private fun moviePlayerContent(
    key: String,
    name: String,
    imageUrl: String?,
    date: String? = null,
    backdropUrl: String? = null,
): PlayerContent {
    val presentation = mediaTitlePresentation(name, date)
    val year = catalogReleaseYear(date) ?: presentation.movieYear()
    val label = listOfNotNull(year, movieDeclaration(presentation.versionLabels)).joinToString("  ·  ")
    return PlayerContent(
        key = key,
        title = if (date == null) presentation.movieTitleWithoutYear() else presentation.title,
        imageUrl = imageUrl,
        label = label.ifEmpty { "Film" },
        backdropUrl = backdropUrl,
        loadingLabel = if (year == null) "Film" else "Film  /  $year",
    )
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
