package com.popcorn.live.ui.home

import com.popcorn.live.catalog.MediaCatalogRepository
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.live.programmeClockLabel
import com.popcorn.live.ui.media.episodeResumeLabel
import com.popcorn.live.ui.media.movieRuntimeMillis
import com.popcorn.live.ui.media.playbackTimeLabel
import com.popcorn.live.user.LibraryItemKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val MINUTE_MS = 60_000L
internal const val TICKET_CACHE_LIMIT = 24

/** Called only when the viewer explicitly reveals a ticket. Never enumerate provider details. */
internal suspend fun MediaCatalogRepository.ticketRuntime(item: MediaItem): Long? = withContext(Dispatchers.IO) {
    try {
        when (item.kind) {
            MediaKind.Movies -> movieRuntimeMillis(null, movieDetails(item).durationMillis)
            MediaKind.Series -> seriesDetails(item).episodes
                .firstOrNull { it.season == 1 && it.episodeNumber == 1 }
                ?.durationSeconds?.takeIf { it in 1..Long.MAX_VALUE / 1_000 }?.times(1_000)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
}

internal fun HomeCard.runtime(): Long? = when (this) {
    is HomeCard.Title -> durationMillis?.takeIf { it > 0 }
    is HomeCard.Resume -> when (progress.kind) {
        LibraryItemKind.Movies -> movieRuntimeMillis(progress, null)
        LibraryItemKind.Series -> progress.durationMillis.takeIf { it > 0 && it >= progress.positionMillis }
        LibraryItemKind.Live -> null
    }
    else -> null
}

internal fun HomeCard.ticketTiming(now: Long): Pair<String, String?> {
    val total = runtime() ?: return caption to null
    val episode = this is HomeCard.Title && item.kind == MediaKind.Series
    val kind = when {
        episode -> "Épisode 1"
        this is HomeCard.Resume && progress.kind == LibraryItemKind.Series -> progress.episodeResumeLabel()?.code ?: "Épisode"
        else -> "Film"
    }
    val remaining = if (this is HomeCard.Resume) total - progress.positionMillis.coerceIn(0, total) else total
    if (remaining > Long.MAX_VALUE - now.coerceAtLeast(0)) return caption to null
    val end = programmeClockLabel(now + remaining)
    return "$kind · ${playbackTimeLabel(total)}" to "Fin à $end"
}

internal fun HomeMedia.withTicketRuntimes(
    known: Map<String, Long?>,
    previous: List<HomeCard>,
): HomeMedia {
    val durations = known.toMutableMap()
    for (resume in previous.filterIsInstance<HomeCard.Resume>()) {
        val duration = resume.runtime() ?: continue
        val progress = resume.progress
        when (progress.kind) {
            LibraryItemKind.Movies -> durations["${MediaKind.Movies}/${progress.itemId}"] = duration
            LibraryItemKind.Series -> {
                // A later episode is never evidence for the duration of a pilot.
                val episode = progress.episodeResumeLabel() ?: continue
                if (episode.season.toInt() == 1 && episode.episode.toInt() == 1) {
                    durations["${MediaKind.Series}/${progress.parentId}"] = duration
                }
            }
            LibraryItemKind.Live -> Unit
        }
    }
    if (durations.isEmpty()) return this
    fun List<HomeCard.Title>.timed() = map { card ->
        durations[card.key]?.let { card.copy(durationMillis = it) } ?: card
    }
    return HomeMedia(movies.timed(), series.timed(), favorites.timed(), mixed.timed())
}

internal fun HomeMedia.underMinutes(
    kind: MediaKind,
    minutes: Int,
    previous: List<HomeCard>,
): List<HomeCard> {
    val titles = if (kind == MediaKind.Movies) movies else series
    val type = if (kind == MediaKind.Movies) LibraryItemKind.Movies else LibraryItemKind.Series
    val resumes = previous.filterIsInstance<HomeCard.Resume>().filter { it.progress.kind == type }
    return (titles + resumes)
        .filter { (it.runtime() ?: return@filter false) <= MINUTE_MS * minutes }
        .distinctBy { card ->
            when (card) {
                is HomeCard.Title -> card.item.id.toString()
                is HomeCard.Resume -> card.progress.parentId ?: card.progress.itemId
                else -> card.key
            }
        }
}
