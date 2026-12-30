package com.popcorn.live.cache

import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.LibraryOwner
import com.popcorn.live.user.PlaybackProgress
import com.popcorn.live.user.UserLibraryStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomUserLibraryStore(
    private val dao: UserLibraryDao,
    owner: LibraryOwner = LibraryOwner.Legacy,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : UserLibraryStore {
    private val profileId = owner.storageKey

    override fun favorites(kind: LibraryItemKind): Flow<Set<String>> =
        dao.observeFavorites(profileId, kind.storageKey).map { favorites ->
            favorites.mapTo(linkedSetOf()) { favorite -> favorite.itemId }
        }

    override fun progress(kind: LibraryItemKind): Flow<List<PlaybackProgress>> =
        dao.observeProgress(profileId, kind.storageKey).map { progress ->
            progress.map(PlaybackProgressEntity::toDomain)
        }

    override fun lastPlayback(kind: LibraryItemKind): Flow<String?> =
        dao.observeLastPlayback(profileId, kind.storageKey).map { lastPlayback ->
            lastPlayback?.itemId
        }

    override fun watchedEpisodeIds(): Flow<Set<String>> =
        dao.observeWatchedEpisodeIds(profileId).map { it.toSet() }

    override fun watchedSeriesIds(): Flow<Set<String>> =
        dao.observeWatchedSeriesIds(profileId).map { it.toSet() }

    override suspend fun setEpisodeWatched(seriesId: String, episodeId: String, watched: Boolean) {
        dao.setEpisodeWatched(WatchedEpisodeEntity(profileId, episodeId, seriesId, clock()), watched)
    }

    override suspend fun isFavorite(kind: LibraryItemKind, itemId: String): Boolean =
        dao.favorite(profileId, kind.storageKey, itemId) != null

    override suspend fun setFavorite(kind: LibraryItemKind, itemId: String, favorite: Boolean) {
        if (favorite) {
            dao.upsertFavorite(
                FavoriteEntity(
                    profileId = profileId,
                    kind = kind.storageKey,
                    itemId = itemId,
                    createdAtMillis = clock(),
                ),
            )
        } else {
            dao.deleteFavorite(profileId, kind.storageKey, itemId)
        }
    }

    override suspend fun recordProgress(progress: PlaybackProgress) {
        val completed = progress.durationMillis > 0L &&
            progress.positionMillis >= maxOf(
                progress.durationMillis - COMPLETED_THRESHOLD_MILLIS,
                (progress.durationMillis * 0.9).toLong(),
            )
        dao.savePlaybackProgress(
            progress = progress.toEntity(profileId),
            keepForResume = progress.positionMillis >= MIN_RESUME_POSITION_MILLIS && !completed,
            completed = completed,
        )
    }

    override suspend fun recordLastPlayback(kind: LibraryItemKind, itemId: String) {
        dao.upsertLastPlayback(
            LastPlaybackEntity(
                profileId = profileId,
                kind = kind.storageKey,
                itemId = itemId,
                updatedAtMillis = clock(),
            ),
        )
    }

    private companion object {
        const val MIN_RESUME_POSITION_MILLIS = 30_000L
        const val COMPLETED_THRESHOLD_MILLIS = 60_000L
    }
}
