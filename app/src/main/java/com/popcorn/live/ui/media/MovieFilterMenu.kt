package com.popcorn.live.ui.media

import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.home.CategoryDirectory
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.catalogMenuLabel

internal enum class MovieFilterPage(val title: String, val expands: Boolean = true) {
    Order("Trier"), Letter("Aller à"), Format("Format"), Genre("Genre"), Decade("Décennie"), Time("Temps dispo"),
    Unseen("Non vus", false), Reset("Effacer", false), Categories("Catégories"), Languages("Langue"),
    All("Tout", false), List("Ma liste", false), Resume("À reprendre", false), Switch("Autre catalogue", false),
    Sections("Rubriques"), Refresh("Actualiser", false),
}

internal data class CollectionTool(
    val page: MovieFilterPage,
    val label: String = page.title,
    val chosen: Boolean = false,
)

internal data class MovieChoice(
    val value: String,
    val label: String,
    val count: Int? = null,
    val chosen: Boolean = false,
)

private fun MediaKind.label() = if (this == MediaKind.Movies) "Films" else "Séries"

internal fun collectionControls(
    state: MediaUiState,
    series: Boolean,
    resume: Boolean,
    canBrowse: Boolean,
    exact: Boolean,
): List<CollectionTool> = buildList {
    val options = state.browseOptions
    val facets = state.browseFacets
    fun addTool(page: MovieFilterPage, label: String? = null, chosen: Boolean = label != null) {
        add(CollectionTool(page, label ?: page.title, chosen))
    }
    if (canBrowse && (!resume || exact)) {
        addTool(MovieFilterPage.Order, options.order.takeUnless { it == MediaBrowseOrder.Provider }?.label)
        if (!facets?.letterPositions.isNullOrEmpty()) addTool(MovieFilterPage.Letter)
        if ((facets?.formats?.size ?: 0) > 1 || options.format != null) {
            addTool(MovieFilterPage.Format, options.format?.label())
        }
        if ((facets?.genres?.size ?: 0) > 1 || options.genre != null) {
            addTool(MovieFilterPage.Genre, options.genre?.let { facets?.genres?.get(it) ?: it })
        }
        if ((facets?.decades?.size ?: 0) > 1 || options.decade != null) {
            addTool(MovieFilterPage.Decade, options.decade?.let { "Années $it" })
        }
        if (!facets?.timeChoices.isNullOrEmpty() || options.maximumMinutes != null) {
            addTool(MovieFilterPage.Time, options.maximumMinutes?.let { "${movieTimeLabel(it * 60_000L)} max" })
        }
        if (facets?.canFilterUnseen == true || options.unseen) addTool(MovieFilterPage.Unseen, chosen = options.unseen)
        if (options != MediaBrowseOptions() || state.selectedLanguage != null) addTool(MovieFilterPage.Reset)
    }
    if (exact) return@buildList
    val hasList = state.selectedMenuItemId == CatalogMenuIds.FAVORITES
    if (state.categories.isNotEmpty()) addTool(MovieFilterPage.Categories, chosen = state.selectedCategoryId != null && !resume)
    if (state.languageChoices.isNotEmpty()) addTool(MovieFilterPage.Languages, state.selectedLanguage?.let(::mediaLanguageLabel))
    if (resume || hasList) addTool(MovieFilterPage.All, if (series) "Toutes les séries" else "Tous les films", false)
    if (!hasList || resume) addTool(MovieFilterPage.List)
    if (state.resumeItems.isNotEmpty() && !resume) addTool(MovieFilterPage.Resume)
    addTool(MovieFilterPage.Switch, if (series) "Films" else "Séries", false)
    addTool(MovieFilterPage.Sections)
    addTool(MovieFilterPage.Refresh)
}

internal fun movieChoices(
    page: MovieFilterPage,
    state: MediaUiState,
    position: Int,
    section: AppSection,
    directory: CategoryDirectory? = null,
): List<MovieChoice> {
    val options = state.browseOptions
    val facets = state.browseFacets ?: MediaBrowseFacets()
    fun <T> counted(
        all: String,
        choices: Iterable<T>,
        counts: Map<T?, Int>,
        selected: T?,
        label: (T) -> String,
    ) = buildList {
        add(MovieChoice("", all, counts[null], selected == null))
        for (choice in choices) {
            val count = counts[choice] ?: 0
            if (choice == selected || count > 0 || counts.isEmpty()) {
                add(MovieChoice(choice.toString(), label(choice), count, choice == selected))
            }
        }
    }
    return when (page) {
        MovieFilterPage.Order -> MediaBrowseOrder.entries.filter {
            it != MediaBrowseOrder.Shortest || facets.hasDurations || options.order == it
        }.map { MovieChoice(it.name, it.label, chosen = options.order == it) }
        MovieFilterPage.Format -> counted("Tous", MediaKind.entries, facets.formatCounts, options.format) { it.label() }
        MovieFilterPage.Genre -> counted("Tous", facets.genres.keys, facets.genreCounts, options.genre) { facets.genres.getValue(it) }
        MovieFilterPage.Decade -> counted("Toutes", facets.decades, facets.decadeCounts, options.decade) { "Années $it" }
        MovieFilterPage.Time -> counted(
            "Libre", (facets.timeChoices + listOfNotNull(options.maximumMinutes)).distinct().sorted(),
            facets.timeCounts, options.maximumMinutes,
        ) { movieTimeLabel(it * 60_000L) }
        MovieFilterPage.Letter -> {
            val current = facets.letterPositions.entries.lastOrNull { it.value <= position }?.key
            facets.letterPositions.keys.map { MovieChoice(it, it, chosen = it == current) }
        }
        MovieFilterPage.Sections -> AppSection.entries.map { MovieChoice(it.name, it.title, chosen = it == section) }
        MovieFilterPage.Categories -> listOf(
            MovieChoice(CatalogMenuIds.ALL, "Toutes les catégories", chosen = state.selectedCategoryId == null),
        ) + state.categories.map {
            val name = directory?.find(it.kind, it.id)?.label ?: catalogMenuLabel(it.name).scopeTitle
            MovieChoice(CatalogMenuIds.category(it.id), name, chosen = state.selectedCategoryId == it.id)
        }
        MovieFilterPage.Languages -> listOf(
            MovieChoice("", "Toutes les langues", chosen = state.selectedLanguage == null),
        ) + state.languageChoices.map { MovieChoice(it, mediaLanguageLabel(it), chosen = it == state.selectedLanguage) }
        else -> emptyList()
    }
}

internal fun MediaBrowseOptions.preview(page: MovieFilterPage, value: String): MediaBrowseOptions? = when (page) {
    MovieFilterPage.Order -> copy(order = MediaBrowseOrder.valueOf(value))
    MovieFilterPage.Format -> copy(format = value.takeIf(String::isNotEmpty)?.let(MediaKind::valueOf))
    MovieFilterPage.Genre -> copy(genre = value.ifEmpty { null })
    MovieFilterPage.Decade -> copy(decade = value.toIntOrNull())
    MovieFilterPage.Time -> copy(maximumMinutes = value.toIntOrNull())
    else -> null
}
