package com.popcorn.live.cache

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import com.popcorn.live.user.LibraryOwner
import com.popcorn.live.user.ProfileId

data class LegacySplitCounts(val firstOwner: Int, val secondOwner: Int)

@Dao
abstract class LegacyHistorySplitDao {
    suspend fun legacyLiveChannelIds(): List<String> = legacyLiveRowItemIds().distinct()

    @Transaction
    open suspend fun previewLegacySplit(sportsChannelIds: List<String>): LegacySplitCounts {
        val sports = sportsChannelIds.toHashSet()
        val secondOwner = legacyLiveRowItemIds().count { it in sports }
        val total = libraryRowCount(LibraryOwner.Legacy.storageKey)
        return LegacySplitCounts(firstOwner = total - secondOwner, secondOwner = secondOwner)
    }

    @Transaction
    open suspend fun splitLegacy(sportsChannelIds: List<String>): LegacyClaimResult {
        val legacy = LibraryOwner.Legacy.storageKey
        val firstOwner = ProfileId.First.storageKey
        val secondOwner = ProfileId.Second.storageKey
        if (libraryRowCount(legacy) == 0) return LegacyClaimResult.NoPendingHistory
        if (libraryRowCount(firstOwner) != 0 || libraryRowCount(secondOwner) != 0) {
            return LegacyClaimResult.TargetNotEmpty
        }

        // Keep each statement below the 999-bind limit on older Android SQLite versions.
        sportsChannelIds.distinct().chunked(900).forEach { ids ->
            transferLiveFavorites(legacy, secondOwner, ids)
            transferLiveProgress(legacy, secondOwner, ids)
            transferLiveLastPlayback(legacy, secondOwner, ids)
        }
        transferFavorites(legacy, firstOwner)
        transferProgress(legacy, firstOwner)
        transferLastPlayback(legacy, firstOwner)
        transferWatchedEpisodes(legacy, firstOwner)
        return LegacyClaimResult.Claimed
    }

    @Query(
        """
        SELECT itemId FROM favorites WHERE profileId = 'legacy' AND kind = 'live'
        UNION ALL SELECT itemId FROM playback_progress WHERE profileId = 'legacy' AND kind = 'live'
        UNION ALL SELECT itemId FROM last_playback WHERE profileId = 'legacy' AND kind = 'live'
        ORDER BY itemId
        """,
    )
    protected abstract suspend fun legacyLiveRowItemIds(): List<String>

    @Query(
        """
        SELECT (SELECT COUNT(*) FROM favorites WHERE profileId = :profileId)
             + (SELECT COUNT(*) FROM playback_progress WHERE profileId = :profileId)
             + (SELECT COUNT(*) FROM last_playback WHERE profileId = :profileId)
             + (SELECT COUNT(*) FROM watched_episodes WHERE profileId = :profileId)
        """,
    )
    protected abstract suspend fun libraryRowCount(profileId: String): Int

    @Query("UPDATE favorites SET profileId = :to WHERE profileId = :from AND kind = 'live' AND itemId IN (:channelIds)")
    protected abstract suspend fun transferLiveFavorites(from: String, to: String, channelIds: List<String>)

    @Query("UPDATE playback_progress SET profileId = :to WHERE profileId = :from AND kind = 'live' AND itemId IN (:channelIds)")
    protected abstract suspend fun transferLiveProgress(from: String, to: String, channelIds: List<String>)

    @Query("UPDATE last_playback SET profileId = :to WHERE profileId = :from AND kind = 'live' AND itemId IN (:channelIds)")
    protected abstract suspend fun transferLiveLastPlayback(from: String, to: String, channelIds: List<String>)

    @Query("UPDATE favorites SET profileId = :to WHERE profileId = :from")
    protected abstract suspend fun transferFavorites(from: String, to: String)

    @Query("UPDATE playback_progress SET profileId = :to WHERE profileId = :from")
    protected abstract suspend fun transferProgress(from: String, to: String)

    @Query("UPDATE last_playback SET profileId = :to WHERE profileId = :from")
    protected abstract suspend fun transferLastPlayback(from: String, to: String)

    @Query("UPDATE watched_episodes SET profileId = :to WHERE profileId = :from")
    protected abstract suspend fun transferWatchedEpisodes(from: String, to: String)
}
