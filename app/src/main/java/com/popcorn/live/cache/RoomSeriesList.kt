package com.popcorn.live.cache

import androidx.sqlite.db.SimpleSQLiteQuery
import com.popcorn.live.catalog.MOVIE_PAGE_SIZE
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.MovieAnchor
import com.popcorn.live.catalog.MovieList
import com.popcorn.live.catalog.MoviePage

internal data class SeriesKey(val id: Int, val position: Int)

internal class RoomSeriesList private constructor(
    private val database: PopcornMediaDatabase,
    private val revision: Long,
    private val category: String?,
    private val favorites: List<Int>?,
    override val total: Int,
) : MovieList {
    private val dao = database.mediaBrowseDao()
    override val approximate = false

    override suspend fun page(anchor: MovieAnchor?, direction: Int): MoviePage? {
        val backwards = direction < 0
        val position = if (anchor != null && favorites == null) dao.seriesPosition(anchor.id, category) else null
        val start = when {
            anchor == null -> 0
            backwards -> (anchor.index - MOVIE_PAGE_SIZE).coerceAtLeast(0)
            direction > 0 -> anchor.index + 1
            else -> {
                // A refresh may move or delete the saved series. Prefer its identity, then its rank.
                val rank = when {
                    favorites != null -> favorites.indexOf(anchor.id).takeIf { it >= 0 }
                    position != null -> dao.seriesCount(query(category, "count(*)", "AND position < $position"))
                    else -> null
                } ?: anchor.index.coerceAtMost(total - 1)
                (rank - MOVIE_PAGE_SIZE / 2).coerceAtLeast(0)
            }
        }
        val end = if (backwards && anchor != null) anchor.index else minOf(total, start + MOVIE_PAGE_SIZE)
        val ids = if (favorites != null) {
            favorites.subList(start, end)
        } else {
            // Seek by position for both directions. Only restoration can need a positional offset.
            val suffix = when {
                direction == 0 -> "ORDER BY position LIMIT $MOVIE_PAGE_SIZE OFFSET $start"
                position == null -> return null
                backwards -> "AND position < $position ORDER BY position DESC LIMIT $MOVIE_PAGE_SIZE"
                else -> "AND position > $position ORDER BY position LIMIT $MOVIE_PAGE_SIZE"
            }
            dao.seriesIds(query(category, "id", suffix)).let { if (backwards) it.reversed() else it }
        }
        val kind = MediaKind.Series
        val cards = dao.cards(kind.storageKey, ids).associate { it.id to it.toDomain(kind) }
        if (database.mediaCatalogDao().currentMetadata(kind.storageKey)?.previewRevision != revision) return null
        return MoviePage(start, ids.map(cards::getValue), emptyMap(), previous = start > 0, next = end < total)
    }

    companion object {
        private fun query(category: String?, fields: String, suffix: String = ""): SimpleSQLiteQuery {
            val filter = if (category == null) "1" else "categoryId = ?"
            return SimpleSQLiteQuery("SELECT $fields FROM series_index WHERE $filter $suffix", listOfNotNull(category).toTypedArray())
        }

        suspend fun open(
            database: PopcornMediaDatabase,
            revision: Long,
            category: String?,
            favorites: Set<Int>?,
        ): RoomSeriesList {
            val dao = database.mediaBrowseDao()
            val ids = favorites?.chunked(700)?.flatMap { dao.seriesKeys(it) }?.sortedBy { it.position }?.map { it.id }
            val total = ids?.size ?: dao.seriesCount(query(category, "count(*)"))
            return RoomSeriesList(database, revision, category, ids, total)
        }
    }
}
