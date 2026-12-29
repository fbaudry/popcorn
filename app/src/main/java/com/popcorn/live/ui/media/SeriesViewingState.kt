package com.popcorn.live.ui.media

import com.popcorn.live.catalog.SeriesEpisode
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress

data class SeriesViewingState(
    val episodes: List<SeriesEpisode> = emptyList(),
    val selectedSeason: Int? = null,
    val watchedEpisodeIds: Set<String> = emptySet(),
    val progressByEpisodeId: Map<String, PlaybackProgress> = emptyMap(),
    val primaryEpisode: SeriesEpisode? = null,
    val primaryAction: String = "Commencer",
    val allWatched: Boolean = false,
) {
    val seasons: List<Int> get() = episodes.map { it.season }.distinct()
    val visibleEpisodes: List<SeriesEpisode> get() = episodes.filter { it.season == selectedSeason }
    val watchedCount: Int get() = episodes.count { it.id in watchedEpisodeIds }
}

internal fun episodeFocusIndex(
    episodes: List<SeriesEpisode>,
    primaryEpisodeId: String?,
    watchedEpisodeIds: Set<String>,
    rememberedEpisodeId: String?,
    rememberedIndex: Int,
): Int {
    if (episodes.isEmpty()) return -1
    if (rememberedEpisodeId != null) {
        val currentIndex = episodes.indexOfFirst { it.id == rememberedEpisodeId }
        return if (currentIndex >= 0) currentIndex else rememberedIndex.coerceIn(0, episodes.lastIndex)
    }
    val primaryIndex = episodes.indexOfFirst { it.id == primaryEpisodeId }
    if (primaryIndex >= 0) return primaryIndex
    return episodes.indexOfFirst { it.id !in watchedEpisodeIds }.coerceAtLeast(0)
}

fun seriesViewingState(
    seriesId: Int,
    episodes: List<SeriesEpisode>,
    progress: List<PlaybackProgress>,
    watchedEpisodeIds: Set<String>,
    selectedSeason: Int?,
): SeriesViewingState {
    val ordered = episodes.sortedWith(compareBy(SeriesEpisode::season, SeriesEpisode::episodeNumber))
        .distinctBy { it.id }
    val byId = ordered.associateBy { it.id }
    val episodeProgress = progress.filter { it.parentId == seriesId.toString() && it.itemId in byId }
    val resume = episodeProgress.maxByOrNull { it.updatedAtMillis }?.let { byId[it.itemId] }
    val allWatched = ordered.isNotEmpty() && ordered.all { it.id in watchedEpisodeIds }
    val primary = resume ?: ordered.firstOrNull { it.id !in watchedEpisodeIds } ?: ordered.firstOrNull()
    val action = when {
        resume != null -> "Reprendre"
        allWatched -> "Revoir"
        ordered.any { it.id in watchedEpisodeIds } -> "Continuer"
        else -> "Commencer"
    }
    return SeriesViewingState(
        episodes = ordered,
        selectedSeason = selectedSeason?.takeIf { season -> ordered.any { it.season == season } }
            ?: primary?.season,
        watchedEpisodeIds = watchedEpisodeIds.intersect(byId.keys),
        progressByEpisodeId = episodeProgress.associateBy { it.itemId },
        primaryEpisode = primary,
        primaryAction = primary?.let { "$action ${episodeLabel(it)}" } ?: action,
        allWatched = allWatched,
    )
}

fun episodeLabel(episode: SeriesEpisode): String =
    "S%02d E%02d".format(episode.season, episode.episodeNumber)

fun seasonLabel(season: Int): String = if (season == 0) "Spéciaux" else "Saison $season"

private val episodeTitle = Regex("""(.+?) · S([0-9]{2,4}) E([0-9]{2,4}) · (.+)""")

internal data class EpisodeResumeLabel(val series: String, val season: String, val episode: String, val title: String) {
    val code get() = "S$season E$episode"
    val description get() = "${seasonLabel(season.toInt())}  ·  Épisode ${episode.toInt()}"
}

// Only split the exact label saved by PlaybackViewModel.selectEpisode.
internal fun PlaybackProgress.episodeResumeLabel(): EpisodeResumeLabel? {
    if (kind != LibraryItemKind.Series) return null
    val (series, season, episode, name) = episodeTitle.matchEntire(title)?.destructured ?: return null
    return EpisodeResumeLabel(series, season, episode, name)
}

private val languagePrefix = Regex("^(?:\\|[^|]{1,12}\\|\\s*|\\[(?:FR|VF|VOSTFR|EN|MULTI)]\\s*)", RegexOption.IGNORE_CASE)
private val releaseYear = Regex("\\s*\\(\\d{4}\\)\\s*$")

fun episodeDisplayTitle(seriesName: String, episode: SeriesEpisode): String {
    fun String.withoutLanguage(): String = replace(languagePrefix, "").trim()
    val seriesTitle = seriesName.withoutLanguage().replace(releaseYear, "").trim()
    var title = episode.title.withoutLanguage()
    if (seriesTitle.isNotEmpty() && title.startsWith(seriesTitle, ignoreCase = true) &&
        (title.length == seriesTitle.length || !title[seriesTitle.length].isLetterOrDigit())
    ) {
        title = title.substring(seriesTitle.length).trim(' ', '-', ':', '–', '—', '|')
            .replace(Regex("^\\(\\d{4}\\)"), "").trim(' ', '-', ':', '–', '—', '|')
    }
    val episodePrefix = Regex(
        "^S0*${episode.season}\\s*[-. ]*E0*${episode.episodeNumber}\\b",
        RegexOption.IGNORE_CASE,
    )
    title = title.replace(episodePrefix, "").trim(' ', '-', ':', '–', '—', '|')
    return title.ifBlank { "Épisode ${episode.episodeNumber}" }
}

fun playbackTimeLabel(positionMillis: Long): String {
    val seconds = positionMillis.coerceAtLeast(0L) / 1_000L
    val minutes = seconds / 60L
    return when {
        minutes == 0L -> "$seconds s"
        minutes < 60L -> "$minutes min"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }
}
