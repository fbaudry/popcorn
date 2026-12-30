package com.popcorn.live.ui.home

import androidx.compose.ui.geometry.Rect
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.catalog.MediaCatalogRepository
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.live.isSectionLabel
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.UserLibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

internal fun homeStations(
    last: LiveChannel?,
    recent: List<Int>,
    channels: List<LiveChannel>,
    sources: Map<Int, List<LiveChannelVariant>>,
): List<LiveChannel> {
    val watched = recent.mapNotNull { id ->
        sources[id]?.firstOrNull { it.channel.streamId == id }?.channel ?: channels.firstOrNull { it.streamId == id }
    }
    return (sequenceOf(last).filterNotNull() + watched.asSequence() + channels.asSequence())
        .filterNot { it.isSectionLabel }
        .distinctBy { sources[it.streamId]?.firstOrNull()?.channel?.streamId ?: it.streamId }
        .take(4).toList()
}

internal data class HomeMedia(
    val movies: List<HomeCard.Title> = emptyList(),
    val series: List<HomeCard.Title> = emptyList(),
    val favorites: List<HomeCard.Title> = emptyList(),
    val mixed: List<HomeCard.Title> = interleave(movies, series),
)

private fun <T> interleave(first: List<T>, second: List<T>) = buildList {
    repeat(maxOf(first.size, second.size)) { index ->
        first.getOrNull(index)?.let { add(it) }
        second.getOrNull(index)?.let { add(it) }
    }
}

// Read only small Room projections, independently of the current grid filters and pagination.
internal fun homeMedia(
    repository: MediaCatalogRepository,
    library: UserLibraryRepository,
    language: Int,
): Flow<HomeMedia> {
    fun preview(kind: MediaKind) = repository.metadata(kind).map { it.lastSuccessfulRefreshAt }.distinctUntilChanged()
        .map {
            repository.discoveryPreview(kind, language).map { HomeCard.Title(it) }
        }.catch { emit(emptyList()) }

    fun favorites(kind: MediaKind, libraryKind: LibraryItemKind) = library.favorites(libraryKind)
        .distinctUntilChanged().map { ids ->
            ids.asSequence().mapNotNull { it.toIntOrNull() }.take(8).toList()
                .mapNotNull { repository.itemIfReadable(kind, it)?.let(HomeCard::Title) }
        }.catch { emit(emptyList()) }

    return combine(
        preview(MediaKind.Movies), preview(MediaKind.Series),
        favorites(MediaKind.Movies, LibraryItemKind.Movies), favorites(MediaKind.Series, LibraryItemKind.Series),
    ) { movies, series, filmList, showList ->
        HomeMedia(movies, series, interleave(filmList, showList))
    }.flowOn(Dispatchers.IO)
}

internal enum class Mood(val label: String, private vararg val genres: String) {
    Escape("M’évader", "aventure", "adventure", "fantas", "science", "animation", "voyage"),
    Laugh("Rire", "comédie", "comed", "humour"),
    Thrill("Frissonner", "action", "policier", "thriller", "crime", "myst", "horreur", "horror", "suspense"),
    Feel("M’émouvoir", "dram", "romance", "famill", "family", "romant"),
    Short("30 min max"),
    Any("Surprends-moi");

    val genreAliases = genres.toList()

    fun matches(item: MediaItem) = this == Any || genreAliases.any { item.genre?.contains(it, ignoreCase = true) == true }
}

internal val pairMoods = listOf(Mood.Escape, Mood.Laugh, Mood.Thrill, Mood.Feel)
internal val ticketMoods = listOf(Mood.Escape, Mood.Laugh, Mood.Thrill, Mood.Short, Mood.Any)

internal fun List<HomeCard.Title>.suggestions(
    first: Mood,
    second: Mood = Mood.Any,
    moods: HomeMoods = HomeMoods(this),
): List<HomeCard.Title> {
    if (first == Mood.Any && second == Mood.Any) return this
    val left = filter { moods.matches(it, first) }
    if (second == Mood.Any || first == second) return left.ifEmpty { this }
    val both = left.filter { moods.matches(it, second) }
    if (both.isNotEmpty()) return both
    val right = filter { moods.matches(it, second) }
    return interleave(left, right).ifEmpty { this }
}

private val posterCounts = intArrayOf(2, 3, 4, 2, 1, 3, 2, 4)

internal fun posterCount(visit: Int) = posterCounts[visit.mod(posterCounts.size)]

internal fun List<HomeCard.Title>.mosaic(visit: Int, ticket: HomeCard?, failed: Set<String>): List<HomeCard.Title> {
    val pool = filterNot { it.title == ticket?.title }
    // A one-title catalog keeps its only poster, including after other URLs fail.
    if (ticket != null && pool.none { it.image?.trim() !in failed }) {
        return listOfNotNull(firstOrNull { it.title == ticket.title && it.image?.trim() !in failed })
    }
    return pool.rotatePosters(visit, posterCount(visit), failed)
}

internal data class HomeShelf(
    val title: String,
    val cards: List<HomeCard>,
    val section: AppSection = AppSection.Home,
    val menu: String = CatalogMenuIds.ALL,
    val mood: Mood = Mood.Any,
    // Catalog shortcuts keep using the paged provider. Curated selections retain their exact order.
    val collection: List<HomeCard> = emptyList(),
    val origin: Rect? = null,
    val discover: Boolean = false,
    val paired: Boolean = false,
) {
    val id = when {
        CatalogMenuIds.categoryId(menu) != null -> "$section/$menu"
        cards.firstOrNull() == HomeCard.Pairing -> "duo"
        else -> title
    }
    // A paged catalog has no in-memory collection. Its visible cards still supply artwork.
    val doorwayCards = collection.ifEmpty { cards.filterIsInstance<HomeCard.Title>() }
    val doorwayCaption = if (collection.isNotEmpty()) quantity(collection.size) else section.title
}

internal fun homeShelves(
    discover: Boolean,
    media: HomeMedia,
    previous: List<HomeCard>,
    mood: Mood,
    pair: Pair<Mood, Mood>?,
    categories: List<HomeShelf> = emptyList(),
    moods: HomeMoods = HomeMoods(if (discover) media.mixed else emptyList()),
): List<HomeShelf> = buildList {
    fun shelf(
        title: String,
        cards: List<HomeCard>,
        section: AppSection,
        mixed: Boolean = false,
        menu: String = CatalogMenuIds.ALL,
        genre: Mood = Mood.Any,
        paged: Boolean = false,
        paired: Boolean = false,
    ) {
        if (cards.isNotEmpty()) add(HomeShelf(
            title, cards.take(if (cards.first() == HomeCard.Pairing) 9 else 8) + HomeCard.More(section),
            if (mixed) AppSection.Home else section, menu, genre,
            if (paged) emptyList() else cards.filter { it is HomeCard.Title || it is HomeCard.Resume },
            discover = discover,
            paired = paired,
        ))
    }
    if (discover) {
        val short = media.underMinutes(MediaKind.Series, 30, previous)
        if (mood == Mood.Short) {
            for ((low, high) in listOf(0 to 25, 25 to 28, 28 to 30)) {
                val episodes = short.filter { it.runtime()!! in (low * MINUTE_MS + 1)..(high * MINUTE_MS) }
                val name = if (low == 0) "Épisodes en 25 min maxi" else "Épisodes de ${low + 1} à $high min"
                shelf(name, episodes, AppSection.Series)
            }
        } else {
            if (mood != Mood.Any) {
                val selected = media.mixed.filter { moods.matches(it, mood) }
                shelf("${mood.label} maintenant", selected, selected.firstOrNull()?.section ?: AppSection.Movies,
                    mixed = true, genre = mood)
            }
            val choices = media.movies.ifEmpty { media.series }
            val picks = pair?.let { choices.suggestions(it.first, it.second, moods) } ?: choices
            val agreement = pair != null && picks.firstOrNull()?.let {
                moods.matches(it, pair.first) && moods.matches(it, pair.second)
            } == true
            val title = when {
                pair == null && media.movies.isEmpty() -> "À deux · Deux envies, une série"
                pair == null -> "À deux · Deux envies, un film"
                agreement -> "À deux · " + listOf(pair.first.label, pair.second.label).distinct().joinToString(" + ")
                picks.none(moods::hasClue) -> "À deux · Aucun indice pour ces envies"
                picks.none { moods.matches(it, pair.first) || moods.matches(it, pair.second) } -> "À deux · D’autres idées"
                picks.any { moods.matches(it, pair.first) } && picks.any { moods.matches(it, pair.second) } ->
                    "À deux · Une idée chacun"
                else -> "À deux · Une envie sur deux"
            }
            if (picks.isNotEmpty()) shelf(title, listOf(HomeCard.Pairing) + picks, picks.first().section, paired = agreement)
            shelf("Un épisode en 30 min maxi", short, AppSection.Series)
            shelf("Des films en 90 min maxi", media.underMinutes(MediaKind.Movies, 90, previous), AppSection.Movies)
            if (mood == Mood.Any) shelf("À découvrir", media.mixed, media.mixed.firstOrNull()?.section ?: AppSection.Movies, mixed = true)
            for (genre in pairMoods.filter { it != mood }) {
                val titles = media.mixed.filter { moods.matches(it, genre) }
                shelf(genre.label, titles.variedAfter(lastOrNull()), titles.firstOrNull()?.section ?: AppSection.Movies,
                    mixed = true, genre = genre)
            }
        }
    } else {
        val resumes = previous.filterIsInstance<HomeCard.Resume>()
        val firstMovie = resumes.firstOrNull()?.progress?.kind == LibraryItemKind.Movies
        shelf("Reprendre", resumes, if (firstMovie) AppSection.Movies else AppSection.Series, mixed = true, menu = CatalogMenuIds.RESUME)
        if (categories.isNotEmpty()) addAll(categories)
        else shelf("À l’affiche", media.mixed, media.mixed.firstOrNull()?.section ?: AppSection.Movies, mixed = true)
    }
    if (discover || categories.none { it.section == AppSection.Movies }) {
        shelf("Films à découvrir", media.movies, AppSection.Movies, paged = true)
    }
    if (discover || categories.none { it.section == AppSection.Series }) {
        shelf("Séries du moment", media.series, AppSection.Series, paged = true)
    }
    shelf("Ma liste", media.favorites, media.favorites.firstOrNull()?.section ?: AppSection.Movies, mixed = true, menu = CatalogMenuIds.FAVORITES)
    shelf("Sport à la une", previous.filterIsInstance<HomeCard.Channel>().filter { it.sport != null }, AppSection.Live)
    add(HomeShelf("Catalogues", listOf(HomeCard.More(AppSection.Movies), HomeCard.More(AppSection.Series), HomeCard.Browse), discover = discover))
}
