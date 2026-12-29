package com.popcorn.live.cache

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.sqlite.db.SupportSQLiteQuery
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.programmeTitleKey
import com.popcorn.live.ui.media.mediaTitlePresentation

private const val TITLE_BATCH_SIZE = 256

internal const val TITLE_COLUMNS = """
    id,
    CASE WHEN length(CAST(name AS BLOB)) <= 4096 THEN name ELSE substr(name, 1, 1024) END AS name,
    CASE WHEN length(CAST(categoryId AS BLOB)) <= 256 THEN categoryId ELSE substr(categoryId, 1, 64) END AS categoryId,
    CASE WHEN length(CAST(releaseDate AS BLOB)) <= 128 THEN releaseDate END AS releaseDate,
    CASE WHEN length(CAST(containerExtension AS BLOB)) <= 32 THEN containerExtension END AS containerExtension,
    sortOrder
"""

internal const val GENRE_COLUMN = "CASE WHEN length(CAST(genre AS BLOB)) <= 256 THEN genre END AS genre"

private const val CARD_COLUMNS = """
    $TITLE_COLUMNS,
    CASE WHEN length(CAST(posterUrl AS BLOB)) <= 8192 THEN posterUrl END AS posterUrl,
    $GENRE_COLUMN,
    CASE WHEN length(CAST(rating AS BLOB)) <= 64 THEN rating END AS rating
"""

@Dao
abstract class MediaBrowseDao {
    @Query("SELECT $TITLE_COLUMNS, $GENRE_COLUMN FROM media_items WHERE kind = :kind AND id > :afterId ORDER BY id LIMIT $TITLE_BATCH_SIZE")
    protected abstract suspend fun titlesAfterId(kind: String, afterId: Long): List<MediaTitleRow>

    @Transaction
    open suspend fun scanTitles(kind: MediaKind, consume: (MediaItem) -> Unit) {
        forEachTitleBatch(kind) { page ->
            for (row in page) consume(row.toDomain(kind))
        }
    }

    private suspend fun forEachTitleBatch(kind: MediaKind, consume: suspend (List<MediaTitleRow>) -> Unit) {
        var afterId = Long.MIN_VALUE
        do {
            val page = titlesAfterId(kind.storageKey, afterId)
            if (page.isEmpty()) return
            consume(page)
            afterId = page.last().id.toLong()
        } while (page.size == TITLE_BATCH_SIZE)
    }

    @Query("DELETE FROM programme_titles WHERE kind = :kind")
    internal abstract suspend fun deleteProgrammeTitles(kind: String)

    @Insert
    internal abstract suspend fun insertProgrammeTitles(rows: List<ProgrammeTitleEntity>)

    // Use the same bounded projection as the original scan, even for truncated provider titles.
    internal suspend fun rebuildProgrammeTitles(kind: MediaKind) {
        deleteProgrammeTitles(kind.storageKey)
        forEachTitleBatch(kind) { page ->
            insertProgrammeTitles(page.map { row ->
                val title = mediaTitlePresentation(row.name, row.releaseDate).title
                ProgrammeTitleEntity(kind.storageKey, programmeTitleKey(title), row.id)
            })
        }
    }

    @Query(
        """SELECT $TITLE_COLUMNS, NULL AS genre FROM media_items WHERE kind = :kind AND id IN (
            SELECT id FROM programme_titles WHERE kind = :kind AND title = :title
        )""",
    )
    abstract suspend fun programmeCandidates(kind: String, title: String): List<MediaTitleRow>

    @Query(
        """
        SELECT $CARD_COLUMNS, NULL AS plot FROM media_items WHERE kind = :kind
        ORDER BY sortOrder, media_items.name COLLATE NOCASE, id LIMIT :limit
        """,
    )
    abstract suspend fun firstCards(kind: String, limit: Int): List<MediaCardRow>

    @Query("SELECT $CARD_COLUMNS, NULL AS plot FROM media_items WHERE kind = :kind AND id IN (:ids)")
    abstract suspend fun cards(kind: String, ids: List<Int>): List<MediaCardRow>

    @Query("SELECT $TITLE_COLUMNS, $GENRE_COLUMN FROM media_items WHERE kind = :kind AND id IN (:ids)")
    abstract suspend fun titles(kind: String, ids: List<Int>): List<MediaTitleRow>

    @Query(
        """SELECT CASE WHEN :kind = 'movies' THEN EXISTS(SELECT 1 FROM movie_index)
                       ELSE EXISTS(SELECT 1 FROM series_index) END
                  OR NOT EXISTS(SELECT 1 FROM media_items WHERE kind = :kind)""",
    )
    internal abstract suspend fun hasBrowseIndex(kind: String): Boolean

    @Query("SELECT position FROM series_index WHERE id = :id AND (:category IS NULL OR categoryId = :category)")
    internal abstract suspend fun seriesPosition(id: Int, category: String?): Int?

    @Query("SELECT id, position FROM series_index WHERE id IN (:ids)")
    internal abstract suspend fun seriesKeys(ids: List<Int>): List<SeriesKey>

    @RawQuery
    internal abstract suspend fun seriesCount(query: SupportSQLiteQuery): Int

    @RawQuery
    internal abstract suspend fun seriesIds(query: SupportSQLiteQuery): List<Int>

    @RawQuery
    internal abstract suspend fun previewKeys(query: SupportSQLiteQuery): List<PreviewKey>

    @Query(
        """
        SELECT posterUrl FROM media_items
        WHERE kind = :kind AND posterUrl IS NOT NULL AND length(CAST(posterUrl AS BLOB)) <= 8192
        ORDER BY sortOrder, name COLLATE NOCASE, id LIMIT MAX(0, :limit)
        """,
    )
    abstract suspend fun artworkUrls(kind: String, limit: Int): List<String>

    @Query(
        """
        SELECT $CARD_COLUMNS,
               CASE WHEN length(CAST(plot AS BLOB)) <= 65536 THEN plot ELSE substr(plot, 1, 16384) END AS plot
        FROM media_items WHERE kind = :kind AND id = :id
        """,
    )
    abstract suspend fun item(kind: String, id: Int): MediaCardRow?
}

data class MediaTitleRow(
    val id: Int,
    val name: String,
    val categoryId: String,
    val releaseDate: String?,
    val containerExtension: String?,
    val sortOrder: Int,
    val genre: String? = null,
) {
    internal fun toDomain(kind: MediaKind) = MediaItem(
        id = id, kind = kind, name = name, categoryId = categoryId,
        posterUrl = null, plot = null, genre = genre, rating = null,
        releaseDate = releaseDate, containerExtension = containerExtension, sortOrder = sortOrder,
    )
}

data class MediaCardRow(
    val id: Int,
    val name: String,
    val categoryId: String,
    val releaseDate: String?,
    val containerExtension: String?,
    val sortOrder: Int,
    val posterUrl: String?,
    val genre: String?,
    val rating: String?,
    val plot: String?,
) {
    internal fun toDomain(kind: MediaKind) = MediaItem(
        id = id, kind = kind, name = name, categoryId = categoryId,
        posterUrl = posterUrl, plot = plot, genre = genre, rating = rating,
        releaseDate = releaseDate, containerExtension = containerExtension, sortOrder = sortOrder,
    )
}
