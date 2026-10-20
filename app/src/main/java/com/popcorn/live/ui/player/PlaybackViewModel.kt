package com.popcorn.live.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.SeriesEpisode
import com.popcorn.live.ui.media.episodeDisplayTitle
import com.popcorn.live.ui.media.episodeLabel
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import com.popcorn.live.user.UserLibraryRepository
import com.popcorn.live.user.toLibraryItemKind
import com.popcorn.live.xtream.XtreamUrlFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class PlaybackViewModel(
    xtreamUrlFactory: XtreamUrlFactory,
    private val userLibraryRepository: UserLibraryRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val playbackUrlFactory = PlaybackUrlFactory(xtreamUrlFactory)
    private val _selectedPlayback = MutableStateFlow<SelectedPlayback?>(null)

    private var sessionId = 0L
    private val progressWrites = Mutex()

    val selectedPlayback: StateFlow<SelectedPlayback?> = _selectedPlayback.asStateFlow()

    fun selectLiveChannel(channel: LiveChannel) {
        startPlayback(playbackForLiveChannel(channel))
        viewModelScope.launch {
            withContext(dispatcher) {
                userLibraryRepository.recordLastLiveChannel(channel.streamId)
            }
        }
    }

    fun selectMovie(
        movie: MediaItem,
        progress: PlaybackProgress? = null,
    ) {
        startPlayback(SelectedPlayback(
            content = PlayerContent(
                key = "movie-${movie.id}",
                title = movie.name,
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
                title = movie.name,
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
        val title = "${series.name} · ${episodeLabel(episode)} · ${episodeDisplayTitle(series.name, episode)}"
        startPlayback(
            SelectedPlayback(
                content = PlayerContent(
                    key = "series-${episode.id}", title = series.name, imageUrl = series.posterUrl,
                    label = "${episodeLabel(episode)} · ${episodeDisplayTitle(series.name, episode)}",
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
        if (target.kind != LibraryItemKind.Series || target.parentId == null) return
        viewModelScope.launch {
            progressWrites.withLock {
                withContext(dispatcher) {
                    userLibraryRepository.setEpisodeWatched(target.parentId, target.itemId, true)
                }
            }
        }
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
        _selectedPlayback.value = null
    }

    fun recordPlaybackProgress(playback: SelectedPlayback, positionMillis: Long, durationMillis: Long) {
        val target = playback.progressTarget ?: return
        viewModelScope.launch {
            progressWrites.withLock {
                withContext(dispatcher) {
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
        }
    }

    private fun startPlayback(playback: SelectedPlayback?) {
        _selectedPlayback.value = playback?.copy(
            content = playback.content.copy(key = "${playback.content.key}-${++sessionId}"),
        )
    }

    private fun playbackForLiveChannel(channel: LiveChannel): SelectedPlayback =
        SelectedPlayback(
            content = PlayerContent(
                key = "live-${channel.streamId}",
                title = channel.name,
                imageUrl = channel.streamIcon,
                label = "LIVE",
            ),
            urls = playbackUrlFactory.liveUrlsFor(streamId = channel.streamId),
            liveChannelId = channel.streamId,
        )
}

data class SelectedPlayback(
    val content: PlayerContent,
    val urls: PlaybackUrls,
    val liveChannelId: Int? = null,
    val startPositionMillis: Long = 0L,
    val progressTarget: PlaybackProgressTarget? = null,
    val seriesQueue: SeriesPlaybackQueue? = null,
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
