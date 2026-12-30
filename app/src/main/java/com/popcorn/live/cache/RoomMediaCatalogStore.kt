package com.popcorn.live.cache

import androidx.room.withTransaction
import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.MediaCatalogStore
import com.popcorn.live.catalog.MediaCategory
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.MovieBrowseSnapshot
import com.popcorn.live.catalog.MovieIndexBuilder
import com.popcorn.live.catalog.MoviePage
import com.popcorn.live.catalog.MoviePages
import com.popcorn.live.catalog.MovieRevision
import com.popcorn.live.catalog.MovieScope
import com.popcorn.live.catalog.SeriesPages
import com.popcorn.live.catalog.mediaCatalogOrder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update

internal class RoomMediaCatalogStore(
    private val database: PopcornMediaDatabase,
) : MediaCatalogStore, MoviePages, SeriesPages {
    private val dao = database.mediaCatalogDao()
    private val browseDao = database.mediaBrowseDao()
    private val index = database.movieIndexDao()
    private val sameTimestampReplacements = MediaKind.entries.associateWith { MutableStateFlow(0L) }

    override val revisions = dao.observeMetadata(MediaKind.Movies.storageKey).map { metadata ->
        val ready = metadata?.hasMovieIndex == true && browseDao.hasBrowseIndex(metadata.kind)
        MovieRevision(metadata?.revision ?: 0, ready, metadata?.lastSuccessfulRefreshAt != null)
    }.distinctUntilChanged()

    override suspend fun prepareMovies() {
        val current = dao.currentMetadata(MediaKind.Movies.storageKey) ?: return
        if (current.lastSuccessfulRefreshAt == null || (current.hasMovieIndex && browseDao.hasBrowseIndex(current.kind))) return
        database.withTransaction {
            val latest = dao.currentMetadata(MediaKind.Movies.storageKey) ?: return@withTransaction
            if (latest != current) return@withTransaction
            database.rebuildMovieIndex(includeProgrammeTitles = !latest.hasProgrammeTitles)
            dao.upsertMetadata(
                latest.copy(
                    movieIndexFormat = MOVIE_INDEX_FORMAT,
                    programmeTitlesFormat = PROGRAMME_TITLES_FORMAT,
                    revision = latest.revision + 1,
                ),
            )
        }
    }

    override suspend fun languages() = index.languages()

    override suspend fun inLanguage(code: String, ids: List<Int>): Set<Int> =
        ids.chunked(700).flatMap { index.inLanguage(code, it) }.toSet()

    override suspend fun editions(id: Int): List<MediaItem> {
        // A detail screen can open directly from Home before the paged catalog is ready.
        val metadata = dao.currentMetadata(MediaKind.Movies.storageKey) ?: return emptyList()
        val ids = if (metadata.hasMovieIndex) {
            val group = index.key(id)?.groupId ?: return emptyList()
            index.editions(listOf(group)).map { it.id }
        } else {
            val builder = MovieIndexBuilder(emptyList())
            for (movie in items(MediaKind.Movies).first()) builder.add(movie)
            builder.groups().firstOrNull { id in it } ?: return emptyList()
        }
        val cards = database.movieCards(ids)
        return ids.mapNotNull(cards::get)
    }

    override suspend fun initialAlphabeticalPage(revision: Long): MoviePage? {
        val metadata = dao.currentMetadata("movies") ?: return null
        if (!metadata.hasMovieIndex || !metadata.hasProgrammeTitles || metadata.revision != revision) return null
        return RoomMovieList(database, MovieScope(revision, groupEditions = true)).initialAlphabeticalPage()
    }

    override suspend fun browseSnapshot(scope: MovieScope): MovieBrowseSnapshot? {
        val metadata = dao.currentMetadata("movies") ?: return null
        if (!metadata.hasMovieIndex || !metadata.hasProgrammeTitles || metadata.revision != scope.revision) return null
        val sql = database.openHelper.readableDatabase
        val context = currentCoroutineContext()
        // The programme index is keyed by (kind, title, id). Read it once in key order.
        // Joining this table by ID for every film would repeatedly scan the entire vocabulary.
        val keys = HashMap<Int, String>()
        sql.query("SELECT id, title FROM programme_titles WHERE kind = 'movies'").use { rows ->
            while (rows.moveToNext()) {
                context.ensureActive()
                keys[rows.getInt(0)] = rows.getString(1)
            }
        }
        val allowed = scope.language?.let { code ->
            buildSet {
                sql.query("SELECT id FROM movie_languages WHERE code = ?", arrayOf(code)).use { rows ->
                    while (rows.moveToNext()) add(rows.getInt(0))
                }
            }
        }
        val items = ArrayList<MediaItem>()
        val editions = mutableMapOf<Int, MutableList<Pair<Int, MediaItem>>>()
        val query = """
            SELECT t.*, m.groupId, m.editionRank
            FROM movie_index m CROSS JOIN
                (SELECT $TITLE_COLUMNS, $GENRE_COLUMN FROM media_items WHERE kind = 'movies') t ON t.id = m.id
            ORDER BY m.position
        """
        sql.query(query).use { rows ->
            while (rows.moveToNext()) {
                context.ensureActive()
                val id = rows.getInt(0)
                val eligible = (scope.ids == null || id in scope.ids) &&
                    (scope.category == null || scope.category == rows.getString(2)) && (allowed == null || id in allowed)
                val grouped = scope.groupEditions && !rows.isNull(7)
                if (!eligible && !grouped) continue
                if (id !in keys) return null
                val movie = MediaTitleRow(
                    id, rows.getString(1), rows.getString(2), rows.getString(3),
                    rows.getString(4), rows.getInt(5), rows.getString(6),
                ).toDomain(MediaKind.Movies)
                if (eligible) items.add(movie)
                // A category may pick just one representative, but OK must still open every version.
                if (grouped) editions.getOrPut(rows.getInt(7)) { mutableListOf() }.add(rows.getInt(8) to movie)
            }
        }
        if (dao.currentMetadata("movies") != metadata) return null
        val versions = buildMap {
            for (entries in editions.values) {
                val group = entries.sortedBy { it.first }.map { it.second }
                for (movie in group) put(movie.id, group)
            }
        }
        return MovieBrowseSnapshot(items, versions, keys)
    }

    override suspend fun open(scope: MovieScope) = RoomMovieList(database, scope).prepare()

    override suspend fun openSeries(revision: Long, category: String?, favorites: Set<Int>?) =
        RoomSeriesList.open(database, revision, category, favorites)

    override fun categories(kind: MediaKind): Flow<List<MediaCategory>> =
        dao.observeCategories(kind.storageKey).map { rows -> rows.map(MediaCategoryEntity::toDomain) }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun items(kind: MediaKind): Flow<List<MediaItem>> = combine(
        dao.observeMetadata(kind.storageKey).map { it?.lastSuccessfulRefreshAt }.distinctUntilChanged(),
        sameTimestampReplacements.getValue(kind),
        ::Pair,
    ).mapLatest {
        val items = ArrayList<MediaItem>()
        scanTitles(kind) { items += it }
        items.sortWith(mediaCatalogOrder)
        items
    }

    override suspend fun scanTitles(kind: MediaKind, consume: (MediaItem) -> Unit) =
        browseDao.scanTitles(kind, consume)

    override suspend fun prepareProgrammeTitles(kind: MediaKind) {
        val metadata = dao.currentMetadata(kind.storageKey) ?: return
        if (metadata.hasProgrammeTitles || metadata.lastSuccessfulRefreshAt == null) return
        database.withTransaction {
            val latest = dao.currentMetadata(kind.storageKey) ?: return@withTransaction
            if (latest != metadata) return@withTransaction
            browseDao.rebuildProgrammeTitles(kind)
            dao.upsertMetadata(latest.copy(programmeTitlesFormat = PROGRAMME_TITLES_FORMAT))
        }
    }

    override suspend fun programmeCandidates(kind: MediaKind, title: String): List<MediaItem>? {
        if (dao.currentMetadata(kind.storageKey)?.hasProgrammeTitles != true) return null
        return browseDao.programmeCandidates(kind.storageKey, title).map { it.toDomain(kind) }
    }

    override suspend fun item(kind: MediaKind, id: Int): MediaItem? =
        browseDao.item(kind.storageKey, id)?.toDomain(kind)

    override suspend fun hasItems(kind: MediaKind): Boolean =
        database.openHelper.readableDatabase.query(
            "SELECT 1 FROM media_items WHERE kind = ? LIMIT 1", arrayOf(kind.storageKey),
        ).use { it.moveToFirst() }

    override suspend fun cachedMoviePreview(limit: Int) = cachedPreview(MediaKind.Movies, limit)

    override suspend fun cachedSeriesPreview(limit: Int) = cachedPreview(MediaKind.Series, limit)

    override suspend fun sampledCards(
        kind: MediaKind,
        language: String?,
        select: (List<MediaItem>, Map<String, List<String>>) -> List<Int>,
    ): List<MediaItem>? = database.discoveryCards(kind, language, select)

    private suspend fun cachedPreview(kind: MediaKind, limit: Int) =
        database.previews(kind, emptyList(), limit.coerceIn(0, MAX_PREVIEW_COUNT))[0].orEmpty()

    override fun categoryRevision(kind: MediaKind) = dao.observeMetadata(kind.storageKey)
        .map { metadata ->
            val revision = metadata?.previewRevision ?: 0L
            if (revision > 0 && browseDao.hasBrowseIndex(kind.storageKey)) revision else 0L
        }.distinctUntilChanged()

    override suspend fun categoryPreview(kind: MediaKind, categoryId: String, limit: Int) =
        database.previews(kind, listOf(categoryId), limit.coerceIn(0, 8))[0].orEmpty()

    override suspend fun categorySamples(kind: MediaKind, categoryIds: List<String>): Map<String, List<MediaItem>> {
        if (categoryIds.isEmpty()) return emptyMap()
        val ids = categoryIds.take(64)
        return database.previews(kind, ids, 3, titlesOnly = true).mapKeys { (slot, _) -> ids[slot] }
    }

    override fun metadata(kind: MediaKind): Flow<CatalogMetadata> =
        dao.observeMetadata(kind.storageKey).map { row -> row?.toDomain() ?: CatalogMetadata() }

    override suspend fun replaceCatalog(
        kind: MediaKind,
        categories: List<MediaCategory>,
        items: List<MediaItem>,
        refreshedAtMillis: Long,
    ) {
        val sameTimestamp = database.withTransaction {
            val previous = dao.currentMetadata(kind.storageKey)
            dao.deleteItems(kind.storageKey)
            dao.deleteCategories(kind.storageKey)
            dao.upsertCategories(categories.map { it.toEntity(refreshedAtMillis) })
            items.asSequence().chunked(256).forEach { batch ->
                dao.upsertItems(batch.map { it.toEntity(refreshedAtMillis) })
            }
            val movies = kind == MediaKind.Movies
            if (movies) {
                database.rebuildMovieIndex(includeProgrammeTitles = true)
            } else {
                val sql = database.openHelper.writableDatabase
                sql.execSQL("DELETE FROM series_index")
                sql.insertSeriesIndex()
                browseDao.rebuildProgrammeTitles(kind)
            }
            dao.upsertMetadata(
                MediaMetadataEntity(
                    kind.storageKey, refreshedAtMillis, null,
                    revision = (previous?.revision ?: 0L) + 1,
                    movieIndexFormat = if (movies) MOVIE_INDEX_FORMAT else 0,
                    programmeTitlesFormat = PROGRAMME_TITLES_FORMAT,
                ),
            )
            previous?.lastSuccessfulRefreshAt == refreshedAtMillis
        }
        if (sameTimestamp) {
            sameTimestampReplacements.getValue(kind).update { it + 1 }
        }
    }

    override suspend fun recordRefreshError(kind: MediaKind, message: String) {
        database.withTransaction {
            val current = dao.currentMetadata(kind.storageKey) ?: MediaMetadataEntity(kind.storageKey, null, null)
            dao.upsertMetadata(current.copy(lastRefreshError = message))
        }
    }

    private companion object {
        const val MAX_PREVIEW_COUNT = 80
    }
}
