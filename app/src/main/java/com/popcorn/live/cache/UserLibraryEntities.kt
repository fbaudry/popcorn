package com.popcorn.live.cache

import androidx.room.Entity
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress

@Entity(tableName = "favorites", primaryKeys = ["profileId", "kind", "itemId"])
data class FavoriteEntity(
    val profileId: String,
    val kind: String,
    val itemId: String,
    val createdAtMillis: Long,
)

@Entity(tableName = "playback_progress", primaryKeys = ["profileId", "kind", "itemId"])
data class PlaybackProgressEntity(
    val profileId: String,
    val kind: String,
    val itemId: String,
    val parentId: String?,
    val title: String,
    val imageUrl: String?,
    val containerExtension: String?,
    val positionMillis: Long,
    val durationMillis: Long,
    val updatedAtMillis: Long,
)

@Entity(tableName = "last_playback", primaryKeys = ["profileId", "kind"])
data class LastPlaybackEntity(
    val profileId: String,
    val kind: String,
    val itemId: String,
    val updatedAtMillis: Long,
)

@Entity(tableName = "watched_episodes", primaryKeys = ["profileId", "episodeId"])
data class WatchedEpisodeEntity(
    val profileId: String,
    val episodeId: String,
    val seriesId: String,
    val watchedAtMillis: Long,
)

fun PlaybackProgress.toEntity(profileId: String) = PlaybackProgressEntity(
    profileId = profileId,
    kind = kind.storageKey,
    itemId = itemId,
    parentId = parentId,
    title = title,
    imageUrl = imageUrl,
    containerExtension = containerExtension,
    positionMillis = positionMillis,
    durationMillis = durationMillis,
    updatedAtMillis = updatedAtMillis,
)

fun PlaybackProgressEntity.toDomain() = PlaybackProgress(
    kind = kind.toLibraryItemKind(),
    itemId = itemId,
    parentId = parentId,
    title = title,
    imageUrl = imageUrl,
    containerExtension = containerExtension,
    positionMillis = positionMillis,
    durationMillis = durationMillis,
    updatedAtMillis = updatedAtMillis,
)

fun String.toLibraryItemKind(): LibraryItemKind =
    LibraryItemKind.entries.firstOrNull { itemKind -> itemKind.storageKey == this }
        ?: LibraryItemKind.Live
