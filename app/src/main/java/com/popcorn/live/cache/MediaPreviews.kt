package com.popcorn.live.cache

import androidx.sqlite.db.SimpleSQLiteQuery
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind

internal data class PreviewKey(val slot: Int, val id: Int, val position: Int, val groupId: Int?)

internal val MediaMetadataEntity.previewRevision: Long
    get() = when {
        lastSuccessfulRefreshAt == null -> 0
        kind == MediaKind.Movies.storageKey && !hasMovieIndex -> 0
        else -> revision
    }

// A single request for all candidate categories, including on SQLite before ROW_NUMBER().
// Apply LIMIT inside each branch, before the union. Category IDs are always bound as text.
private fun previewQuery(kind: MediaKind, categories: List<String>, limit: Int): SimpleSQLiteQuery {
    val movies = kind == MediaKind.Movies
    val table = if (movies) "movie_index" else "series_index"
    val group = if (movies) "groupId" else "NULL AS groupId"
    val sql = if (categories.isEmpty()) {
        "SELECT 0 AS slot, id, position, $group FROM $table ORDER BY position LIMIT $limit"
    } else categories.indices.joinToString(" UNION ALL ") { slot ->
        """SELECT * FROM (
            SELECT $slot AS slot, id, position, $group FROM $table
            WHERE categoryId = ? ORDER BY position LIMIT ${if (movies) 24 else limit}
        )"""
    }
    return SimpleSQLiteQuery(sql, categories.toTypedArray())
}

internal suspend fun PopcornMediaDatabase.previews(
    kind: MediaKind,
    categories: List<String>,
    limit: Int,
    titlesOnly: Boolean = false,
): Map<Int, List<MediaItem>> {
    if (limit == 0) return emptyMap()
    val dao = mediaBrowseDao()
    val metadata = mediaCatalogDao()
    val revision = metadata.currentMetadata(kind.storageKey)?.previewRevision
    val indexed = if (revision == null || revision == 0L) emptyList() else {
        dao.previewKeys(previewQuery(kind, categories, limit))
    }
    if (indexed.isEmpty()) {
        // The general rails remain usable during an offline upgrade or if an index is missing.
        if (categories.isNotEmpty()) return emptyMap()
        return mapOf(0 to dao.firstCards(kind.storageKey, limit).map { it.toDomain(kind) })
    }
    val keys = indexed.groupBy { it.slot }.mapValues { (_, rows) ->
        val ordered = rows.sortedBy { it.position }
        if (categories.isEmpty()) ordered else ordered.distinctBy { it.groupId ?: it.id }.take(limit)
    }
    val ids = keys.values.flatten().map { it.id }
    val items = if (titlesOnly) {
        dao.titles(kind.storageKey, ids).associate { it.id to it.toDomain(kind) }
    } else {
        dao.cards(kind.storageKey, ids).associate { it.id to it.toDomain(kind) }
    }
    // A replacement may have committed between the two SELECTs.
    if (metadata.currentMetadata(kind.storageKey)?.previewRevision != revision) return emptyMap()
    return keys.mapValues { (_, rows) -> rows.mapNotNull { items[it.id] } }
}
