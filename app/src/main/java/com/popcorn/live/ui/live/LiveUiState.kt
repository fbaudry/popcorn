package com.popcorn.live.ui.live

import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.LiveCategory
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.CatalogMenuItem
import com.popcorn.live.ui.navigation.CatalogMenuItemType

internal val livePrimaryFilters = listOf(
    CatalogMenuItem(CatalogMenuIds.ALL, "Toutes les chaînes", CatalogMenuItemType.All),
    CatalogMenuItem(CatalogMenuIds.FAVORITES, "Favoris", CatalogMenuItemType.Favorites),
)

data class LiveUiState(
    val categories: List<LiveCategory> = emptyList(),
    val menuItems: List<CatalogMenuItem> = livePrimaryFilters,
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
    val allChannels: List<LiveChannel> = emptyList(),
    val sourcesByStreamId: Map<Int, List<LiveChannelVariant>> = emptyMap(),
    val channelsById: Map<Int, LiveChannel> = emptyMap(),
    val nationalChannels: List<LiveChannel> = emptyList(),
    val countryMenuByCategoryId: Map<String, String> = emptyMap(),
) {
    // Favorites saved before grouping may refer to a different quality of the same station.
    internal fun favoriteSourceId(streamId: Int): Int? {
        if (streamId in favoriteChannelIds) return streamId
        return sourcesByStreamId[streamId]?.firstOrNull { it.channel.streamId in favoriteChannelIds }?.channel?.streamId
    }

    // Programme matches include secondary qualities even when the guide shows one row per station.
    internal fun matchesLiveMenu(menuId: String, channel: LiveChannel): Boolean = when (menuId) {
        CatalogMenuIds.ALL -> true
        CatalogMenuIds.FAVORITES -> favoriteSourceId(channel.streamId) != null
        CatalogMenuIds.category(channel.categoryId) -> true
        countryMenuByCategoryId[channel.categoryId] -> true
        else -> channel.popcornCategory?.let(CatalogMenuIds::theme) == menuId
    }

    val isInitialCatalogLoading: Boolean
        get() = categories.isEmpty() &&
            visibleChannels.isEmpty() &&
            metadata.lastSuccessfulRefreshAt == null &&
            blockingError == null

    internal val firstPlayableChannelId: Int?
        get() = visibleChannels.firstOrNull { !it.isSectionLabel }?.streamId
}

// Some bouquets send section labels as stream entries.
internal val LiveChannel.isSectionLabel: Boolean
    get() = sectionHeader || name.trim().let { it.startsWith("▬▬") && it.endsWith("▬▬") }
