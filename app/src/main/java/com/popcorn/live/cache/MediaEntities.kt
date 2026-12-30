package com.popcorn.live.cache

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.MediaCategory
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind

@Entity(tableName = "media_categories", primaryKeys = ["kind", "id"])
data class MediaCategoryEntity(
    val kind: String,
    val id: String,
    val name: String,
    val sortOrder: Int,
    val lastUpdatedAtMillis: Long,
)

@Entity(tableName = "media_items", primaryKeys = ["kind", "id"])
data class MediaItemEntity(
    val kind: String,
    val id: Int,
    val name: String,
    val categoryId: String,
    val posterUrl: String?,
    val plot: String?,
    val genre: String?,
    val rating: String?,
    val releaseDate: String?,
    val containerExtension: String?,
    val sortOrder: Int,
    val lastUpdatedAtMillis: Long,
)

// Bump only the format whose lookup rules change, independently of Room and the APK.
internal const val MOVIE_INDEX_FORMAT = 1
internal const val PROGRAMME_TITLES_FORMAT = 1

@Entity(tableName = "media_metadata", primaryKeys = ["kind"])
data class MediaMetadataEntity(
    val kind: String,
    val lastSuccessfulRefreshAt: Long?,
    val lastRefreshError: String?,
    @ColumnInfo(defaultValue = "0") val revision: Long = 0,
    @ColumnInfo(defaultValue = "0") val movieIndexFormat: Int = 0,
    @ColumnInfo(defaultValue = "0") val programmeTitlesFormat: Int = 0,
)

internal val MediaMetadataEntity.hasMovieIndex: Boolean
    get() = lastSuccessfulRefreshAt != null && movieIndexFormat == MOVIE_INDEX_FORMAT

internal val MediaMetadataEntity.hasProgrammeTitles: Boolean
    get() = lastSuccessfulRefreshAt != null && programmeTitlesFormat == PROGRAMME_TITLES_FORMAT

@Entity(tableName = "programme_titles", primaryKeys = ["kind", "title", "id"])
internal data class ProgrammeTitleEntity(val kind: String, val title: String, val id: Int)

// SQLite assigns positions starting at 1 in the order of the INSERT ... SELECT.
@Entity(
    tableName = "series_index",
    primaryKeys = ["position"],
    indices = [
        Index(value = ["categoryId", "position"]),
        Index(value = ["id"], unique = true),
    ],
)
internal data class SeriesIndexEntity(val position: Int, val categoryId: String, val id: Int)

// These tables contain only films. The account is scoped by the database file.
@Entity(
    tableName = "movie_index",
    primaryKeys = ["id"],
    indices = [
        Index(value = ["position"], unique = true),
        Index(value = ["categoryId", "position"]),
        Index(value = ["groupId", "position"]),
    ],
)
internal data class MovieIndexEntity(
    val id: Int,
    val position: Int,
    val categoryId: String,
    val normalizedTitle: String,
    val groupId: Int?,
    val editionRank: Int?,
)

@Entity(
    tableName = "movie_languages",
    primaryKeys = ["id", "code"],
    indices = [Index(value = ["code", "id"])],
)
internal data class MovieLanguageEntity(val id: Int, val code: String)

@Entity(tableName = "movie_word_keys", primaryKeys = ["prefixKey", "word"])
internal data class MovieWordKeyEntity(val prefixKey: Long, val word: String)

@Entity(tableName = "movie_word_items", primaryKeys = ["word", "id"])
internal data class MovieWordItemEntity(val word: String, val id: Int)

fun MediaCategory.toEntity(lastUpdatedAtMillis: Long) = MediaCategoryEntity(
    kind = kind.storageKey,
    id = id,
    name = name,
    sortOrder = sortOrder,
    lastUpdatedAtMillis = lastUpdatedAtMillis,
)

fun MediaItem.toEntity(lastUpdatedAtMillis: Long) = MediaItemEntity(
    kind = kind.storageKey,
    id = id,
    name = name,
    categoryId = categoryId,
    posterUrl = posterUrl,
    plot = plot,
    genre = genre,
    rating = rating,
    releaseDate = releaseDate,
    containerExtension = containerExtension,
    sortOrder = sortOrder,
    lastUpdatedAtMillis = lastUpdatedAtMillis,
)

fun MediaCategoryEntity.toDomain() = MediaCategory(
    id = id,
    name = name,
    kind = kind.toMediaKind(),
    sortOrder = sortOrder,
)

fun MediaItemEntity.toDomain() = MediaItem(
    id = id,
    kind = kind.toMediaKind(),
    name = name,
    categoryId = categoryId,
    posterUrl = posterUrl,
    plot = plot,
    genre = genre,
    rating = rating,
    releaseDate = releaseDate,
    containerExtension = containerExtension,
    sortOrder = sortOrder,
)

fun MediaMetadataEntity.toDomain() = CatalogMetadata(
    lastSuccessfulRefreshAt = lastSuccessfulRefreshAt,
    lastRefreshError = lastRefreshError,
)

private fun String.toMediaKind(): MediaKind =
    MediaKind.entries.firstOrNull { kind -> kind.storageKey == this } ?: MediaKind.Movies
