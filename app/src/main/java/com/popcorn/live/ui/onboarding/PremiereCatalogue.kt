package com.popcorn.live.ui.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.MediaCatalogRepository
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.sports.SportsPoster
import com.popcorn.live.ui.home.HomeCard
import com.popcorn.live.ui.home.HomeMedia
import com.popcorn.live.ui.home.homeStations
import com.popcorn.live.ui.live.LiveUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

internal typealias CategoryNames = Map<Pair<MediaKind, String>, String>

@Composable
internal fun rememberCategoryNames(repository: MediaCatalogRepository): CategoryNames {
    val names = remember(repository) {
        combine(repository.categories(MediaKind.Movies), repository.categories(MediaKind.Series)) { films, shows ->
            (films + shows).associate { it.kind to it.id to it.name }
        }.catch { emit(emptyMap()) }.flowOn(Dispatchers.Default)
    }
    return names.collectAsStateWithLifecycle(emptyMap()).value
}

internal fun HomeMedia.forViewer(draft: Premiere, categories: CategoryNames): HomeMedia {
    val ranked = rankPremiere(mixed.map { it.item }, draft, categories = categories).map { HomeCard.Title(it) }
    return HomeMedia(
        ranked.filter { it.item.kind == MediaKind.Movies },
        ranked.filter { it.item.kind == MediaKind.Series },
        favorites,
        ranked,
    )
}

@Composable
internal fun rememberPersonalMedia(media: HomeMedia, choice: Premiere?, categories: CategoryNames): HomeMedia {
    if (choice == null) return media
    return produceState(HomeMedia(favorites = media.favorites), media, choice, categories) {
        value = withContext(Dispatchers.Default) { media.forViewer(choice, categories) }
    }.value
}

@Composable
internal fun rememberStations(live: LiveUiState, draft: Premiere?): List<LiveChannel>? {
    if (draft == null) return emptyList()
    // Changing a film or moving the discovery slider must never rescan the TV line-up.
    val signal = remember(draft) {
        Premiere(
            channels = draft.channels, interests = draft.interests, prefs = draft.prefs,
            clubs = draft.clubs, sports = draft.sports, pace = draft.pace,
        )
    }
    return produceState<List<LiveChannel>?>(null, live.allChannels, live.categories, signal) {
        value = withContext(Dispatchers.Default) {
            premiereStations(live.allChannels, signal, categoryNames = live.categories.associate { it.id to it.name }) {
                ensureActive()
            }
        }
    }.value
}

internal fun viewerStations(
    live: LiveUiState,
    recent: List<Int>,
    choice: Premiere?,
    candidates: List<LiveChannel>,
): List<LiveChannel> {
    val all = live.allChannels
    val variants = live.sourcesByStreamId
    val ids = choice?.channels.orEmpty()
    val pinned = ids.mapNotNull { id ->
        candidates.firstOrNull { it.streamId == id } ?: variants[id]?.firstOrNull { it.channel.streamId == id }?.channel
    }
    val watched = homeStations(live.lastLiveChannel, recent, candidates.ifEmpty { all }, variants)
    return homeStations(null, emptyList(), pinned + watched + candidates, variants)
}

internal fun premiereSport(posters: List<SportsPoster>, choice: Premiere?): SportsPoster? {
    val first = posters.firstOrNull { it.channel != null } ?: return null
    if (choice == null || choice.sports.isEmpty()) return first
    val labels = choice.clubs.values.flatten() + choice.sports.map { PremiereOptions.sports[it] }
    return posters.firstOrNull { p ->
        p.channel != null && labels.any { p.event.title.contains(it, true) || p.event.subtitle.contains(it, true) }
    } ?: first
}

@Composable
internal fun rememberPremierePage(
    flow: PremiereFlow,
    live: LiveUiState,
    media: HomeMedia,
    categories: CategoryNames,
): PremierePage {
    val draft = flow.draft
    val items = remember(media) { media.mixed.map { it.item } }
    // Preserve the grid order while OK toggles a channel or records an opinion.
    val stationDraft = remember(draft.prefs, draft.interests, draft.clubs, draft.sports) { draft }
    // A provider can have tens of thousands of streams. Ignore intermediate taste edits.
    val needStations = flow.step in listOf("channels", "casting", "pace", "ticket", "reveal")
    val result = rememberStations(live, stationDraft.takeIf { needStations })
    val stations = result.orEmpty()
    val casting = flow.step == "casting"
    val castKey = remember(flow.step, items, categories) { draft }
    // Snapshot the initial cast for the duration of a vote. The list is reranked on exit.

    val ranked by produceState<List<MediaItem>?>(null, items, castKey, categories, casting, flow.step) {
        if (flow.step in listOf("interests", "genres", "casting", "ticket", "reveal")) {
            value = withContext(Dispatchers.Default) {
                rankPremiere(items, castKey, casting = casting, categories = categories)
            }
        }
    }
    val pool = ranked.orEmpty()
    val chosen = remember(draft.ratings, pool) {
        pool.filter { draft.ratings[it.premiereId()] in listOf("love", "wish", "more") }
            .sortedByDescending { draft.ratings[it.premiereId()] == "love" }
    }
    val titles = if (casting) {
        val offset = if (pool.isEmpty()) 0 else (flow.batch * 12) % pool.size
        (pool.drop(offset) + pool.take(offset)).take(12)
    } else pool
    val channels = if (flow.step == "channels") stations else {
        val first = draft.channels.mapNotNull { id -> stations.find { it.streamId == id } }
        (first + stations).distinctBy { it.streamId }
    }
    return PremierePage(
        flow.step, flow.route, draft, flow.editing, flow.hiding, channels,
        titles, chosen, pool.size > 12, live.isInitialCatalogLoading || (if (flow.step == "channels") result == null else ranked == null), categories,
    )
}
