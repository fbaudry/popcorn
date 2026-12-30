package com.popcorn.live.cache

import androidx.sqlite.db.SupportSQLiteDatabase
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.media.mediaLanguageCode
import com.popcorn.live.ui.media.mediaTitlePresentation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val WINDOWS = 16
private const val WIDTH = 8
private const val CATEGORY_LIMIT = 8
private const val PREVIEW_LIMIT = 80

internal suspend fun PopcornMediaDatabase.discoveryCards(
    kind: MediaKind,
    language: String?,
    select: (List<MediaItem>, Map<String, List<String>>) -> List<Int>,
): List<MediaItem>? = withContext(Dispatchers.IO) {
    val metadata = mediaCatalogDao()
    val revision = metadata.currentMetadata(kind.storageKey)?.previewRevision
    if (revision == null || revision == 0L) return@withContext null
    val db = openHelper.readableDatabase
    val categories = if (language == null) emptyMap() else db.categoryLanguages(kind)
    val preferred = categories.filterValues { language in it }.keys.toList()
    val ids = db.sampleIds(kind, language, preferred)
    if (ids.isEmpty()) return@withContext null
    val dao = mediaBrowseDao()
    val titles = dao.titles(kind.storageKey, ids).map { it.toDomain(kind) }
    val selected = select(titles, categories).take(PREVIEW_LIMIT)
    val cards = dao.cards(kind.storageKey, selected).associate { it.id to it.toDomain(kind) }
    if (metadata.currentMetadata(kind.storageKey)?.previewRevision != revision) return@withContext null
    selected.mapNotNull(cards::get)
}

// Series have no language index. Look for labelled categories even if they occupy a tiny
// slice of the catalogue. Unknown or absent labels never suppress the position windows.
private fun SupportSQLiteDatabase.categoryLanguages(kind: MediaKind): Map<String, List<String>> = buildMap {
    query(
        """SELECT id, name FROM media_categories WHERE kind = ? AND id != ''
           AND length(id) <= 256 AND length(name) <= 256 ORDER BY id LIMIT 512""",
        arrayOf(kind.storageKey),
    ).use { rows ->
        while (rows.moveToNext()) {
            val codes = mediaTitlePresentation(rows.getString(1), null).versionLabels.mapNotNull(::mediaLanguageCode)
            if (codes.isNotEmpty()) put(rows.getString(0), codes)
        }
    }
}

private fun SupportSQLiteDatabase.sampleIds(
    kind: MediaKind,
    language: String?,
    categories: List<String>,
): List<Int> {
    val movies = kind == MediaKind.Movies
    val table = if (movies) "movie_index" else "series_index"
    val first = if (movies) 0 else 1
    val count = query("SELECT MAX(position) FROM $table").use {
        if (!it.moveToFirst() || it.isNull(0)) return emptyList()
        it.getLong(0) - first + 1
    }
    val ranges = mutableListOf<String>()
    val args = mutableListOf<String>()
    if (count <= WINDOWS * WIDTH) {
        ranges += "SELECT id FROM $table ORDER BY position LIMIT ${WINDOWS * WIDTH}"
    } else {
        // All branches seek directly into an existing index. No OFFSET, random sort or scan of media_items.
        repeat(WINDOWS) { window ->
            val start = first + window * (count - WIDTH) / (WINDOWS - 1)
            ranges += "SELECT id FROM $table WHERE position >= $start ORDER BY position LIMIT $WIDTH"
        }
        val slots = minOf(categories.size, CATEGORY_LIMIT)
        repeat(slots) { slot ->
            val category = slot * categories.lastIndex / (slots - 1).coerceAtLeast(1)
            args += categories[category]
            ranges += "SELECT id FROM $table WHERE categoryId = ? ORDER BY position LIMIT ${PREVIEW_LIMIT / slots}"
        }
        if (movies && language != null) {
            // Both ends of the covering index, irrespective of how a provider labels or orders categories.
            for (order in listOf("ASC", "DESC")) {
                args += language
                ranges += "SELECT id FROM movie_languages WHERE code = ? ORDER BY id $order LIMIT ${PREVIEW_LIMIT / 2}"
            }
        }
    }
    val sql = ranges.joinToString(" UNION ALL ") { "SELECT * FROM ($it)" }
    return query(sql, args.toTypedArray()).use { rows ->
        buildSet { while (rows.moveToNext()) add(rows.getInt(0)) }.toList()
    }
}
