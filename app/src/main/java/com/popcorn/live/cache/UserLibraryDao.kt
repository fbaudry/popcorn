package com.popcorn.live.cache

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.popcorn.live.user.LibraryOwner
import com.popcorn.live.user.ProfileId
import kotlinx.coroutines.flow.Flow

enum class LegacyClaimResult {
    Claimed,
    NoPendingHistory,
    TargetNotEmpty,
}

@Dao
abstract class UserLibraryDao {
    @Query("SELECT * FROM favorites WHERE profileId = :profileId AND kind = :kind ORDER BY createdAtMillis DESC")
    abstract fun observeFavorites(profileId: String, kind: String): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites WHERE profileId = :profileId AND kind = :kind AND itemId = :itemId LIMIT 1")
    abstract suspend fun favorite(profileId: String, kind: String, itemId: String): FavoriteEntity?

    @Upsert
    abstract suspend fun upsertFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE profileId = :profileId AND kind = :kind AND itemId = :itemId")
    abstract suspend fun deleteFavorite(profileId: String, kind: String, itemId: String)

    @Query("SELECT * FROM playback_progress WHERE profileId = :profileId AND kind = :kind ORDER BY updatedAtMillis DESC")
    abstract fun observeProgress(profileId: String, kind: String): Flow<List<PlaybackProgressEntity>>

    @Query("SELECT * FROM playback_progress WHERE profileId = :profileId AND kind = :kind AND itemId = :itemId LIMIT 1")
    abstract suspend fun progress(profileId: String, kind: String, itemId: String): PlaybackProgressEntity?

    @Upsert
    abstract suspend fun upsertProgress(progress: PlaybackProgressEntity)

    @Query("DELETE FROM playback_progress WHERE profileId = :profileId AND kind = :kind AND itemId = :itemId")
    abstract suspend fun deleteProgress(profileId: String, kind: String, itemId: String)

    @Query("SELECT * FROM last_playback WHERE profileId = :profileId AND kind = :kind LIMIT 1")
    abstract fun observeLastPlayback(profileId: String, kind: String): Flow<LastPlaybackEntity?>

    @Upsert
    abstract suspend fun upsertLastPlayback(lastPlayback: LastPlaybackEntity)

    @Query("SELECT episodeId FROM watched_episodes WHERE profileId = :profileId")
    abstract fun observeWatchedEpisodeIds(profileId: String): Flow<List<String>>

    @Query("SELECT DISTINCT seriesId FROM watched_episodes WHERE profileId = :profileId")
    abstract fun observeWatchedSeriesIds(profileId: String): Flow<List<String>>

    @Upsert
    abstract suspend fun upsertWatchedEpisode(episode: WatchedEpisodeEntity)

    @Query("DELETE FROM watched_episodes WHERE profileId = :profileId AND episodeId = :episodeId")
    abstract suspend fun deleteWatchedEpisode(profileId: String, episodeId: String)

    @Transaction
    open suspend fun setEpisodeWatched(episode: WatchedEpisodeEntity, watched: Boolean) {
        if (watched) {
            upsertWatchedEpisode(episode)
            deleteProgress(episode.profileId, "series", episode.episodeId)
        } else {
            deleteWatchedEpisode(episode.profileId, episode.episodeId)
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
            deleteProgress(progress.profileId, progress.kind, progress.itemId)
        }
        if (completed && progress.kind == "series" && progress.parentId != null) {
            upsertWatchedEpisode(
                WatchedEpisodeEntity(progress.profileId, progress.itemId, progress.parentId, progress.updatedAtMillis),
            )
        }
    }

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM favorites WHERE profileId = :profileId
            UNION ALL SELECT 1 FROM playback_progress WHERE profileId = :profileId
            UNION ALL SELECT 1 FROM last_playback WHERE profileId = :profileId
            UNION ALL SELECT 1 FROM watched_episodes WHERE profileId = :profileId
        )
        """,
    )
    protected abstract suspend fun containsLibraryData(profileId: String): Boolean

    @Query("UPDATE favorites SET profileId = :ownerId WHERE profileId = :legacyId")
    protected abstract suspend fun transferFavorites(legacyId: String, ownerId: String)

    @Query("UPDATE playback_progress SET profileId = :ownerId WHERE profileId = :legacyId")
    protected abstract suspend fun transferProgress(legacyId: String, ownerId: String)

    @Query("UPDATE last_playback SET profileId = :ownerId WHERE profileId = :legacyId")
    protected abstract suspend fun transferLastPlayback(legacyId: String, ownerId: String)

    @Query("UPDATE watched_episodes SET profileId = :ownerId WHERE profileId = :legacyId")
    protected abstract suspend fun transferWatchedEpisodes(legacyId: String, ownerId: String)

    suspend fun hasPendingLegacy(): Boolean = containsLibraryData(LibraryOwner.Legacy.storageKey)

    @Transaction
    open suspend fun claimLegacy(ownerId: String): LegacyClaimResult {
        require(ProfileId.entries.any { it.storageKey == ownerId }) {
            "Legacy history must be assigned to a named profile"
        }
        val legacyId = LibraryOwner.Legacy.storageKey
        if (!containsLibraryData(legacyId)) return LegacyClaimResult.NoPendingHistory
        if (containsLibraryData(ownerId)) return LegacyClaimResult.TargetNotEmpty

        transferFavorites(legacyId, ownerId)
        transferProgress(legacyId, ownerId)
        transferLastPlayback(legacyId, ownerId)
        transferWatchedEpisodes(legacyId, ownerId)
        return LegacyClaimResult.Claimed
    }
}
