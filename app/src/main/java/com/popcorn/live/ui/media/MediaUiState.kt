package com.popcorn.live.ui.media

import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.MediaCategory
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.PageNavigation
import com.popcorn.live.catalog.SeriesDetails
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.CatalogMenuItem
import com.popcorn.live.user.PlaybackProgress

data class MediaUiState(
    val categories: List<MediaCategory> = emptyList(),
    val menuItems: List<CatalogMenuItem> = emptyList(),
    val visibleItems: List<MediaItem> = emptyList(),
    val moviePosters: List<MediaItem> = visibleItems,
    val movieRevision: Long? = null,
    val movieNavigation: PageNavigation? = null,
    val isCatalogPreview: Boolean = false,
    val favoriteItemIds: Set<Int> = emptySet(),
    val movieVersions: Map<Int, List<MediaItem>> = emptyMap(),
    val progressByItemId: Map<String, PlaybackProgress> = emptyMap(),
    val resumeItems: List<PlaybackProgress> = emptyList(),
    val selectedMenuItemId: String = CatalogMenuIds.ALL,
    val selectedCategoryId: String? = null,
    val languageChoices: List<String> = emptyList(),
    val selectedLanguage: String? = null,
    val searchQuery: String = "",
    val searchSuggestions: List<String> = emptyList(),
    val isApproximateSearch: Boolean = false,
    val metadata: CatalogMetadata = CatalogMetadata(),
    val isRefreshing: Boolean = false,
    val catalogReadFailed: Boolean = false,
    val blockingError: String? = null,
    val selectedSeries: MediaItem? = null,
    val lastPlayedEpisodeId: String? = null,
    val seriesDetails: SeriesDetails? = null,
    val isLoadingDetails: Boolean = false,
    val detailsError: String? = null,
    val seriesViewing: SeriesViewingState = SeriesViewingState(),
    val browseOptions: MediaBrowseOptions = MediaBrowseOptions(),
    val browseFacets: MediaBrowseFacets? = null,
    val browseFilteredIds: Set<Int>? = null,
)
