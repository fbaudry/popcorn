package com.popcorn.live.cache

import androidx.room.withTransaction
import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.MediaCatalogStore
import com.popcorn.live.catalog.MediaCategory
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.MovieIndexBuilder
import com.popcorn.live.catalog.MoviePages
import com.popcorn.live.catalog.MovieRevision
import com.popcorn.live.catalog.MovieScope
import com.popcorn.live.catalog.mediaCatalogOrder
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
) : MediaCatalogStore, MoviePages {
    private val dao = database.mediaCatalogDao()
    private val browseDao = database.mediaBrowseDao()
    private val index = database.movieIndexDao()
    private val sameTimestampReplacements = MediaKind.entries.associateWith { MutableStateFlow(0L) }

    override val revisions = dao.observeMetadata(MediaKind.Movies.storageKey).map { metadata ->
        MovieRevision(metadata?.revision ?: 0, metadata?.hasMovieIndex == true, metadata?.lastSuccessfulRefreshAt != null)
    }.distinctUntilChanged()

    override suspend fun prepareMovies() {
        val current = dao.currentMetadata(MediaKind.Movies.storageKey) ?: return
        if (current.hasMovieIndex || current.lastSuccessfulRefreshAt == null) return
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

    override suspend fun populatedCategories(): Set<String> = buildSet {
        val sql = "SELECT categoryId FROM movie_index GROUP BY categoryId ORDER BY MIN(position)"
        database.openHelper.readableDatabase.query(sql).use { rows ->
            while (rows.moveToNext()) add(rows.getString(0))
        }
    }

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

    override suspend fun open(scope: MovieScope) = RoomMovieList(database, scope).prepare()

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

    override suspend fun cachedMoviePreview(limit: Int): List<MediaItem> = browseDao
        .firstCards(MediaKind.Movies.storageKey, limit.coerceIn(0, MAX_PREVIEW_COUNT))
        .map { it.toDomain(MediaKind.Movies) }

    override suspend fun cachedSeriesPreview(limit: Int): List<MediaItem> = browseDao
        .firstCards(MediaKind.Series.storageKey, limit.coerceIn(0, MAX_PREVIEW_COUNT))
        .map { it.toDomain(MediaKind.Series) }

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
                browseDao.rebuildProgrammeTitles(kind)
            }
            dao.upsertMetadata(
                MediaMetadataEntity(
                    kind.storageKey, refreshedAtMillis, null,
                    revision = if (movies) (previous?.revision ?: 0L) + 1 else 0,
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
