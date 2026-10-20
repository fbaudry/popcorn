package com.popcorn.live.cache

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
abstract class UserLibraryDao {
    @Query("SELECT * FROM favorites WHERE kind = :kind ORDER BY createdAtMillis DESC")
    abstract fun observeFavorites(kind: String): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites WHERE kind = :kind AND itemId = :itemId LIMIT 1")
    abstract suspend fun favorite(kind: String, itemId: String): FavoriteEntity?

    @Upsert
    abstract suspend fun upsertFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE kind = :kind AND itemId = :itemId")
    abstract suspend fun deleteFavorite(kind: String, itemId: String)

    @Query("SELECT * FROM playback_progress WHERE kind = :kind ORDER BY updatedAtMillis DESC")
    abstract fun observeProgress(kind: String): Flow<List<PlaybackProgressEntity>>

    @Query("SELECT * FROM playback_progress WHERE kind = :kind AND itemId = :itemId LIMIT 1")
    abstract suspend fun progress(kind: String, itemId: String): PlaybackProgressEntity?

    @Upsert
    abstract suspend fun upsertProgress(progress: PlaybackProgressEntity)

    @Query("DELETE FROM playback_progress WHERE kind = :kind AND itemId = :itemId")
    abstract suspend fun deleteProgress(kind: String, itemId: String)

    @Query("SELECT * FROM last_playback WHERE kind = :kind LIMIT 1")
    abstract fun observeLastPlayback(kind: String): Flow<LastPlaybackEntity?>

    @Upsert
    abstract suspend fun upsertLastPlayback(lastPlayback: LastPlaybackEntity)

    @Query("SELECT episodeId FROM watched_episodes")
    abstract fun observeWatchedEpisodeIds(): Flow<List<String>>

    @Upsert
    abstract suspend fun upsertWatchedEpisode(episode: WatchedEpisodeEntity)

    @Query("DELETE FROM watched_episodes WHERE episodeId = :episodeId")
    abstract suspend fun deleteWatchedEpisode(episodeId: String)

    @Transaction
    open suspend fun setEpisodeWatched(episode: WatchedEpisodeEntity, watched: Boolean) {
        if (watched) {
            upsertWatchedEpisode(episode)
            deleteProgress("series", episode.episodeId)
        } else {
            deleteWatchedEpisode(episode.episodeId)
        }
    }

    @Transaction
    open suspend fun savePlaybackProgress(
        progress: PlaybackProgressEntity,
        keepForResume: Boolean,
        completed: Boolean,
    ) {
        if (keepForResume) {
            upsertProgress(progress)
        } else {
            deleteProgress(progress.kind, progress.itemId)
        }
        if (completed && progress.kind == "series" && progress.parentId != null) {
            upsertWatchedEpisode(
                WatchedEpisodeEntity(progress.itemId, progress.parentId, progress.updatedAtMillis),
            )
        }
    }
}
