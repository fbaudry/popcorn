package com.popcorn.live.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.components.CatalogSearchFocusState
import com.popcorn.live.ui.components.ContextualSearchScope
import com.popcorn.live.ui.home.HomeShelf
import com.popcorn.live.ui.home.Mood

// Owned by one profile's catalog session. Keep the title, scope and exact selection
// together across Activity recreation, never serialize a catalog into saved state.
internal class TvNavigation {
    var catalogueOpenedFromLive by mutableStateOf(false)
    var searchFromLivePlayer by mutableStateOf(false)
    var detailsFromHome by mutableStateOf(false)
    var selectedSection by mutableStateOf(AppSection.Home)
    var mixedDetails by mutableStateOf<AppSection?>(null)
    var shelfSnapshot by mutableStateOf<HomeShelf?>(null)
    var shelfTitle by mutableStateOf<String?>(null)
    var shelfMood by mutableStateOf(Mood.Any)
    var shelfMenu by mutableStateOf(CatalogMenuIds.ALL)
    var filteredKeys by mutableStateOf<Set<Pair<MediaKind, Int>>?>(null)
    var search by mutableStateOf(SearchPage())
        private set
    private val trail = ArrayDeque<Pair<SearchPage, MediaItem>>()

    fun openSearch(from: MediaItem?) {
        if (from != null) {
            if (trail.size == 8) trail.removeFirst()
            trail.addLast(search to from)
        } else {
            trail.clear()
        }
        search = SearchPage()
    }

    fun closeSearch(): MediaItem? {
        val prior = trail.removeLastOrNull()
        search = prior?.first ?: SearchPage()
        return prior?.second
    }

    fun clearSearch() {
        trail.clear()
        search = SearchPage()
    }
}

internal class SearchPage {
    var section by mutableStateOf<AppSection?>(null)
    var inDetails by mutableStateOf(false)
    var origin by mutableStateOf(AppSection.Home)
    var scope by mutableStateOf(ContextualSearchScope.Everywhere)
    var filtered by mutableStateOf(false)
    var shortcut by mutableStateOf(false)
    var keys by mutableStateOf<Set<Pair<MediaKind, Int>>?>(null)
    var filteredKeys by mutableStateOf<Set<Pair<MediaKind, Int>>?>(null)
    var mediaKindScope by mutableStateOf(false)
    var mood by mutableStateOf(Mood.Any)
    var menu by mutableStateOf(CatalogMenuIds.ALL)
    var language by mutableStateOf<String?>(null)
    var label by mutableStateOf("")
    var query by mutableStateOf("")
    val focus = CatalogSearchFocusState()
}
