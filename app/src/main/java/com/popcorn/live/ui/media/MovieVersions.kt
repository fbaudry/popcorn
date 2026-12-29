package com.popcorn.live.ui.media

import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress

internal fun movieDubLabel(labels: List<String>): String? = when {
    "VFF" in labels && "VFQ" !in labels -> "Français (France)"
    "VFQ" in labels && "VFF" !in labels -> "Français (Québec)"
    else -> null
}

// Only the discovery rail gets a single entry point per version menu. The
// choices, filtered results and personal library retain each provider ID.
internal fun movieDiscoveryPosters(
    items: List<MediaItem>,
    versions: Map<Int, List<MediaItem>>,
): List<MediaItem> {
    if (versions.isEmpty()) return items
    val shown = HashSet<Int>()
    return items.filter { movie ->
        val menu = versions[movie.id]
        menu == null || shown.add(menu.first().id)
    }
}

internal fun MediaTitlePresentation.movieEditionLabel(): String? =
    versionLabels.singleOrNull { it == "VFF" || it == "VFQ" }
        ?: versionLabels.takeIf { it.isNotEmpty() }?.joinToString(" · ")

internal fun MediaTitlePresentation.movieTitleWithoutYear(): String =
    titleYear.replace(title, "").trim().ifEmpty { title }

internal fun MediaTitlePresentation.movieYear(): String? = titleYear.find(title)?.groupValues?.get(1)

internal fun movieDeclaration(labels: List<String>): String? = when {
    labels.isEmpty() -> null
    movieDubLabel(labels) == null -> labels.joinToString(" · ", prefix = "Catalogue · ")
    "VFF" in labels -> "VFF annoncée"
    else -> "VFQ annoncée"
}

internal fun movieTimeLabel(millis: Long): String {
    if (millis < 3_600_000L) return playbackTimeLabel(millis)
    val minutes = millis / 60_000L
    val remaining = minutes % 60
    return if (remaining == 0L) "${minutes / 60} h" else "${minutes / 60} h ${remaining.toString().padStart(2, '0')}"
}

internal fun MediaItem.movieResume(progress: PlaybackProgress?): PlaybackProgress? = progress?.takeIf {
    it.kind == LibraryItemKind.Movies && it.itemId == id.toString() && it.positionMillis > 0L
}

// Some providers put a duration in minutes in a field labelled seconds.
// Keep the position even if neither total is plausible for the selected edition.
internal fun movieRuntimeMillis(resume: PlaybackProgress?, catalogDuration: Long?): Long? {
    val position = resume?.positionMillis ?: 0L
    return resume?.durationMillis?.takeIf { it >= 120_000L && it >= position }
        ?: catalogDuration?.takeIf { it >= 120_000L && it >= position }
}

internal fun movieVersionIndex(
    versions: List<MediaItem>,
    progress: Map<String, PlaybackProgress>,
    selectedId: Int?,
): Int {
    val selected = versions.indexOfFirst { it.id == selectedId }
    if (selected >= 0) return selected
    return versions.indices.maxByOrNull { index ->
        val item = versions[index]
        item.movieResume(progress[item.id.toString()])?.updatedAtMillis ?: Long.MIN_VALUE
    } ?: -1
}
