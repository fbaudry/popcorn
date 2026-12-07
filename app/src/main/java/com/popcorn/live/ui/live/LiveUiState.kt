package com.popcorn.live.ui.live

import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.LiveCategory
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.CatalogMenuItem

data class LiveUiState(
    val categories: List<LiveCategory> = emptyList(),
    val menuItems: List<CatalogMenuItem> = emptyList(),
    val visibleChannels: List<LiveChannel> = emptyList(),
    val variantsByChannelId: Map<Int, List<LiveChannelVariant>> = emptyMap(),
    val favoriteChannelIds: Set<Int> = emptySet(),
    val lastLiveChannelId: Int? = null,
    val lastLiveChannel: LiveChannel? = null,
    val selectedMenuItemId: String = CatalogMenuIds.ALL,
    val selectedCategoryId: String? = null,
    val searchQuery: String = "",
    val searchSuggestions: List<String> = emptyList(),
    val isApproximateSearch: Boolean = false,
    val metadata: CatalogMetadata = CatalogMetadata(),
    val isRefreshing: Boolean = false,
    val blockingError: String? = null,
) {
    val isInitialCatalogLoading: Boolean
        get() = categories.isEmpty() &&
            visibleChannels.isEmpty() &&
            metadata.lastSuccessfulRefreshAt == null &&
            blockingError == null

    internal val firstPlayableChannelId: Int?
        get() = visibleChannels.firstOrNull { channel ->
            // Some bouquets send section labels as stream entries.
            val name = channel.name.trim()
            !(name.startsWith("▬▬") && name.endsWith("▬▬"))
        }?.streamId
}
