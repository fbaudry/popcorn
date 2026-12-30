package com.popcorn.live.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.popcorn.live.catalog.MediaCatalogRepository
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.onboarding.CategoryChoice
import com.popcorn.live.ui.onboarding.CategoryNames
import com.popcorn.live.ui.onboarding.Premiere
import com.popcorn.live.ui.onboarding.PremiereCategoryScorer
import com.popcorn.live.ui.onboarding.categoryCandidates
import com.popcorn.live.ui.onboarding.categoryChoices
import com.popcorn.live.ui.onboarding.rankedCategories
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

internal class CategoryDirectory(val choices: List<CategoryChoice> = emptyList()) {
    val names: CategoryNames = choices.associate { it.category.kind to it.category.id to it.category.name }
    val sections = choices.groupBy { it.category.kind }
    private val byId = choices.associateBy { it.category.kind to it.category.id }

    fun find(kind: MediaKind, id: String?) = id?.let { byId[kind to it] }
}

internal val LocalCategoryDirectory = staticCompositionLocalOf { CategoryDirectory() }

@Composable
internal fun rememberCategoryDirectory(repository: MediaCatalogRepository): CategoryDirectory {
    val directory = remember(repository) {
        combine(repository.categories(MediaKind.Movies), repository.categories(MediaKind.Series)) { films, shows ->
            films + shows
        }.distinctUntilChanged().map { CategoryDirectory(categoryChoices(it)) }
            .catch { emit(CategoryDirectory()) }.flowOn(Dispatchers.Default)
    }
    return directory.collectAsStateWithLifecycle(remember(repository) { CategoryDirectory() }).value
}

// The activity retains this snapshot across the catalog, search and details. A background
// refresh cannot move the focused card. Only the third slot changes on the next visit.
internal class CategoryVisits {
    private var visit by mutableIntStateOf(0)
    private var frozen by mutableStateOf<List<HomeShelf>?>(null)

    fun rows(available: List<HomeShelf>): List<HomeShelf> = frozen ?: when {
        available.size <= 3 || visit % 2 == 0 -> available.take(3)
        else -> available.take(2) + available[3]
    }

    fun enter(available: List<HomeShelf>) {
        frozen = rows(available)
    }

    fun leave() {
        frozen = null
        visit++
    }
}

internal fun CategoryChoice.shelf(items: List<MediaItem> = emptyList()): HomeShelf {
    val section = if (category.kind == MediaKind.Movies) AppSection.Movies else AppSection.Series
    val cards = if (items.isEmpty()) emptyList() else items.take(8).map { HomeCard.Title(it) } + HomeCard.More(section)
    return HomeShelf("$label · ${section.title}", cards, section, CatalogMenuIds.category(category.id))
}

internal suspend fun categoryShelves(
    choices: List<CategoryChoice>,
    viewer: Premiere?,
    samples: suspend (MediaKind, List<String>) -> Map<String, List<MediaItem>>,
    preview: suspend (MediaKind, String) -> List<MediaItem>,
): List<HomeShelf> {
    val candidates = categoryCandidates(choices, viewer)
    val metadata = mutableMapOf<Pair<MediaKind, String>, List<MediaItem>>()
    for ((kind, entries) in candidates.groupBy { it.category.kind }) {
        for ((id, titles) in samples(kind, entries.map { it.category.id })) metadata[kind to id] = titles
    }
    // Recheck the visible cards so a later refusal only removes that title.
    // Bound the retries even if no category qualifies.
    // A one-title category is a poor first row when fuller, equally accessible choices exist.
    val (full, short) = candidates.partition { metadata[it.category.kind to it.category.id].orEmpty().size >= 3 }
    val ranked = (rankedCategories(full, viewer, metadata) + rankedCategories(short, viewer, metadata))
        .take(8).toMutableList()
    val scorer = PremiereCategoryScorer(viewer)
    val result = mutableListOf<HomeShelf>()
    while (ranked.isNotEmpty() && result.size < 4) {
        val missing = result.take(2).map { it.section }.distinct().singleOrNull()
        val next = ranked.firstOrNull {
            missing != null && (it.category.kind == MediaKind.Movies) != (missing == AppSection.Movies)
        } ?: ranked.first()
        ranked.remove(next)
        val titles = scorer.preview(next.category, preview(next.category.kind, next.category.id))
        if (titles.isNotEmpty()) result += next.shelf(titles)
    }
    return result
}

@Composable
internal fun rememberCategoryShelves(
    repository: MediaCatalogRepository,
    directory: CategoryDirectory,
    viewer: Premiere?,
): List<HomeShelf> {
    // Unlike the individual ticket, the aggregate score does not use consulted titles.
    val signals = remember(viewer) { viewer?.copy(history = emptyList()) }
    val shelves = remember(repository, directory, signals) {
        combine(repository.categoryRevision(MediaKind.Movies), repository.categoryRevision(MediaKind.Series)) { movies, series ->
            val ready = directory.choices.filter { (if (it.category.kind == MediaKind.Movies) movies else series) > 0L }
            categoryShelves(ready, signals, repository::categorySamples) { kind, id -> repository.categoryPreview(kind, id) }
        }.catch { emit(emptyList()) }.flowOn(Dispatchers.IO)
    }
    return shelves.collectAsStateWithLifecycle(emptyList()).value
}
