package com.popcorn.live.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.components.CatalogSearchShortcutHint
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.components.catalogSearchShortcut
import com.popcorn.live.ui.home.Copy
import com.popcorn.live.ui.home.LocalCategoryDirectory
import com.popcorn.live.ui.home.HomeHeader
import com.popcorn.live.ui.home.HomeTarget
import com.popcorn.live.ui.home.Honey
import com.popcorn.live.ui.live.programmeClockLabel
import com.popcorn.live.ui.live.rememberProgrammeClock
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.LocalCatalogPage
import com.popcorn.live.ui.navigation.catalogMenuLabel
import com.popcorn.live.ui.profile.LocalCatalogProfile
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress
import java.text.NumberFormat
import java.util.Locale

private const val Columns = COLLECTION_COLUMNS

private val GalleryFlight = CubicBezierEasing(.36f, .1f, .23f, 1f)
internal fun galleryProgress(reveal: State<Float>) = GalleryFlight.transform(reveal.value.coerceIn(0f, 1f))

private val PlaybackProgress.resumeKey: String get() = parentId ?: itemId

@Composable
internal fun MediaCatalog(
    kind: MediaKind,
    state: MediaUiState,
    resumeArea: Boolean,
    onResumeAreaChanged: (Boolean) -> Unit,
    selectedSection: AppSection,
    onSectionSelected: (AppSection) -> Unit,
    onOpenSettings: () -> Unit,
    onMenuItemSelected: (String) -> Unit,
    onLanguageSelected: (String?) -> Unit,
    onSearchEverywhere: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onRefresh: () -> Unit,
    onItemSelected: (MediaItem, Rect?) -> Unit,
    onListItemSelected: (MediaItem, Rect?) -> Unit,
    onFavoriteToggled: (MediaItem) -> Unit,
    onResumeSelected: (PlaybackProgress) -> Unit,
    loadFocusDetails: suspend (MediaItem) -> MediaFocusDetails?,
    covered: Boolean = false,
    onPrepareBrowseOptions: () -> Unit = {},
    onFinishBrowseOptions: () -> Unit = {},
    onBrowseOptionsChanged: (MediaBrowseOptions) -> Unit = {},
    browseOptionsAvailable: Boolean = false,
    sourceShelfTitle: String? = null,
    startInResume: Boolean = false,
) {
    val collection = LocalMovieCollection.current
    val exact = collection?.takeIf { if (resumeArea) it.resumes.isNotEmpty() else it.items.isNotEmpty() }
    var localOptions by rememberSaveable(sourceShelfTitle, resumeArea, stateSaver = CollectionOptionsSaver) {
        mutableStateOf(MediaBrowseOptions())
    }
    val view = exact?.rememberSelection(localOptions, resumeArea, !covered) ?: state
    if (collection != null && exact == null && !covered) {
        LaunchedEffect(sourceShelfTitle) { collection.onFilteredItems(null) }
    }
    val page = LocalCatalogPage.current
    val reduced = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    val reveal = collection?.reveal?.takeUnless { reduced }
    val titleMotion = if (reveal == null) Modifier else Modifier.graphicsLayer {
        val t = ((galleryProgress(reveal) - .58f) / .42f).coerceIn(0f, 1f)
        translationY = 19.2.dp.toPx() * (1f - t)
        compositingStrategy = CompositingStrategy.ModulateAlpha
        alpha = t
    }
    var requested by remember { mutableStateOf<MediaBrowseOptions?>(null) }
    fun applyOptions(options: MediaBrowseOptions) {
        requested = options
        if (exact == null) onBrowseOptionsChanged(options) else localOptions = options
    }
    val series = kind == MediaKind.Series
    val listOnly = view.selectedMenuItemId == CatalogMenuIds.FAVORITES
    val allTitle = if (series) "Toutes les séries" else "Tous les films"
    val category = LocalCategoryDirectory.current.find(kind, view.selectedCategoryId)
    val heading = when {
        exact != null && sourceShelfTitle != null -> sourceShelfTitle
        resumeArea -> "À reprendre"
        listOnly -> "Ma liste"
        category != null -> category.label + if (series) " · Séries" else " · Films"
        view.selectedMenuItemId == CatalogMenuIds.ALL -> sourceShelfTitle?.takeUnless { startInResume } ?: allTitle
        else -> view.menuItems.firstOrNull { it.id == view.selectedMenuItemId }?.let { catalogMenuLabel(it.title).scopeTitle } ?: allTitle
    }
    val posters = view.moviePosters
    val resumes = view.resumeItems
    val navigation = view.movieNavigation.takeUnless { resumeArea }
    val start = navigation?.start ?: 0
    val size = if (resumeArea) resumes.size else posters.size
    val end = start + size
    val total = navigation?.total ?: size
    val now = rememberProgrammeClock()
    val loading = exact == null && !view.catalogReadFailed && view.blockingError == null && size == 0 &&
        (view.isCatalogPreview || (view.categories.isEmpty() && view.metadata.lastSuccessfulRefreshAt == null))
    val progressByPoster = remember(series, resumes, view.progressByItemId) {
        if (series) resumes.associateBy { it.parentId } else view.progressByItemId
    }
    val exactProgress = remember(exact?.resumes) { exact?.resumes?.associateBy { it.collectionKey } }
    val profile = LocalCatalogProfile.current
    val search = LocalCatalogSearch.current
    val settings = remember { FocusRequester() }
    val filters = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val posterFocus = remember { FocusRequester() }
    var topRow by rememberSaveable { mutableIntStateOf(0) }
    var toolsFocused by remember { mutableStateOf(false) }
    var headerFocused by remember { mutableStateOf(false) }
    if (!covered && toolsFocused && !resumeArea && exact == null && browseOptionsAvailable) {
        DisposableEffect(Unit) {
            onPrepareBrowseOptions()
            onDispose(onFinishBrowseOptions)
        }
    }
    var entering by remember(covered) { mutableStateOf(!covered && search?.restoreFocus != true) }
    var pending by remember(covered, view.movieRevision) { mutableStateOf<Int?>(null) }
    var posterId by rememberSaveable { mutableStateOf<String?>(null) }
    var posterIndex by rememberSaveable { mutableIntStateOf(0) }
    fun cardKey(i: Int) = when {
        resumeArea -> "${resumes[i].kind}/${resumes[i].resumeKey}"
        else -> "${posters[i].kind}/${posters[i].id}"
    }
    val poster = when {
        size == 0 -> -1
        posterId == null -> posterIndex.coerceIn(start, end - 1)
        posterIndex in start until end && cardKey(posterIndex - start) == posterId -> posterIndex
        else -> {
            val id = posterId?.substringAfter('/')?.toIntOrNull()
            val group = if (resumeArea || listOnly) null else view.movieVersions[id]
            // Compare numeric IDs first. Avoid allocating one key string per catalogue entry on recovery.
            val local = (0 until size).firstOrNull {
                if (resumeArea) cardKey(it) == posterId
                else (posters[it].id == id && cardKey(it) == posterId) || (group != null && posters[it] in group)
            }
            if (local != null) start + local else posterIndex.coerceIn(start, end - 1)
        }
    }
    fun choose(id: String) {
        pending = null
        onResumeAreaChanged(id == CatalogMenuIds.RESUME)
        if (id != CatalogMenuIds.RESUME && id != view.selectedMenuItemId) onMenuItemSelected(id)
        entering = true
    }
    BackHandler(!covered && (headerFocused || (toolsFocused && size > 0) || (resumeArea && !startInResume) || collection != null)) {
        when {
            headerFocused -> filters.requestFocus()
            resumeArea && !startInResume -> onResumeAreaChanged(false)
            collection != null -> collection.onReturnToRail()
            toolsFocused && size > 0 -> entering = true
            else -> onResumeAreaChanged(false)
        }
    }
    LaunchedEffect(covered, search?.restoreFocus) {
        if (!covered && search?.restoreFocus == true) {
            search.focus.requestFocus()
            search.onFocusRestored()
        }
    }
    // A requested row may not be composed yet. Only actual focus changes OK.
    val target = pending ?: poster
    LaunchedEffect(navigation) {
        if (navigation?.failed == true) pending = null
    }
    val applying = requested != null && view.browseOptions != requested && !view.catalogReadFailed
    if (requested != null && !applying) SideEffect { requested = null }
    LaunchedEffect(entering, loading, pending, poster, navigation, applying) {
        if ((!entering && pending == null) || covered || applying) return@LaunchedEffect
        if (size == 0) {
            filters.requestFocus()
            entering = loading
            return@LaunchedEffect
        }
        if (target !in start until end) {
            when {
                target >= end && navigation?.next == true -> navigation.select(size - 1, 1)
                target < start && navigation?.previous == true -> navigation.select(0, -1)
                else -> pending = target.coerceIn(start, end - 1)
            }
            return@LaunchedEffect
        }
        if (!entering && pending != target) return@LaunchedEffect
        if (!posterFocus.requestFocus()) filters.requestFocus()
        pending = null
        entering = false
    }
    var removing by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(removing, view.favoriteItemIds) {
        if (removing != null && removing !in view.favoriteItemIds) {
            removing = null
            entering = true
        }
    }
    val status = when {
        navigation?.failed == true -> "Page indisponible · Réessaie avec la flèche"
        view.catalogReadFailed || view.metadata.lastRefreshError != null -> "Actualisation indisponible"
        view.isRefreshing -> "Actualisation…"
        applying -> "Filtrage…"
        toolsFocused && !resumeArea && browseOptionsAvailable && view.browseFacets == null -> "Préparation des filtres…"
        view.isApproximateSearch -> "Résultats proches"
        else -> null
    }
    val revision = view.movieRevision ?: view.metadata.lastSuccessfulRefreshAt
    val width = LocalWindowInfo.current.containerSize.width
    val fontScale = LocalConfiguration.current.fontScale
    val canvas = remember(width, fontScale) { Density(width.coerceAtLeast(1) / 1280f, fontScale) }
    CompositionLocalProvider(LocalDensity provides canvas) {
        Box(Modifier.fillMaxSize().catalogSearchShortcut(enabled = !covered).onPreviewKeyEvent {
            if (it.type == KeyEventType.KeyDown) {
                entering = false
                if (pending != null && (it.key == Key.DirectionCenter || it.key == Key.Enter || it.key == Key.NumPadEnter)) {
                    return@onPreviewKeyEvent true
                }
            }
            false
        }) {
            Box(Modifier.matchParentSize().then(page.backdrop).background(
                Color(0xFF0C0E14),
            ).drawBehind {
                drawRect(Brush.radialGradient(
                    0f to Color(0xFF674A36), .36f to Color(0xFF1F1D22), .73f to Color.Transparent,
                    center = Offset(this.size.width * .68f, -this.size.height * .5f), radius = this.size.height * 2.2f,
                ))
            })
            val background = when {
                covered -> Modifier.focusProperties { canFocus = false }.clearAndSetSemantics { }
                else -> Modifier
            }
            Column(Modifier.fillMaxSize().then(page.controls).then(background).padding(horizontal = 47.488.dp).padding(top = 18.dp)) {
                Box(Modifier.fillMaxWidth().height(52.5.dp).then(titleMotion)) {
                    HomeHeader(
                        now, null, { control ->
                            val requester = when (control) {
                                HomeTarget.Search -> search?.focus
                                HomeTarget.Profile -> profile?.focus
                                else -> settings
                            }
                            val trigger = if (requester != null && !covered) Modifier.focusRequester(requester) else Modifier
                            trigger.focusProperties { down = filters; up = FocusRequester.Cancel }
                        }, onOpenSettings, null,
                        Modifier.fillMaxWidth().padding(horizontal = 8.192.dp).height(52.5.dp).onFocusChanged { headerFocused = it.hasFocus },
                    )
                    collection?.sectionTitle?.let { Copy("↑   $it", 19, Modifier.align(Alignment.Center), color = Color(0xFFE7E5DF)) }
                }
                Row(
                    Modifier.fillMaxWidth().then(page.title).then(titleMotion).height(74.96.dp).padding(horizontal = 8.192.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Copy(heading, 39, Modifier.weight(1f))
                    if (!loading && !view.catalogReadFailed && !view.isCatalogPreview) {
                        val number = remember(total) { NumberFormat.getIntegerInstance(Locale.FRANCE).format(total) }
                        val unit = when {
                            (view.browseFacets?.formats?.size ?: 0) > 1 -> "titre"
                            (view.browseFacets?.formats?.singleOrNull() ?: kind) == MediaKind.Series -> "série"
                            else -> "film"
                        }
                        val sourceCount = view.browseFacets?.sourceCount ?: total
                        val count = when {
                            total < sourceCount -> "$number sur $sourceCount ${unit}s"
                            toolsFocused -> "$number $unit${if (total != 1) "s" else ""}"
                            else -> "${(poster + 1).toString().padStart(2, '0')} / $number"
                        }
                        Copy(count, 21, color = Honey)
                    }
                    if (status != null) Copy(status, 16, color = TextSecondary)
                }
                MovieCollectionTools(
                    view, selectedSection, resumeArea, browseOptionsAvailable || exact != null, exact != null,
                    toolsFocused, poster, topRow,
                    onOptions = ::applyOptions,
                    onPosition = { index, row -> posterId = null; posterIndex = index; topRow = row },
                    onUp = { if (collection != null) collection.onReturnToRail() else (search?.focus ?: settings).requestFocus() },
                    onDown = { if (size > 0) entering = true else focusManager.moveFocus(FocusDirection.Down) },
                    choose = ::choose,
                    onSectionSelected = { if (it == selectedSection) entering = true else onSectionSelected(it) },
                    onLanguageSelected = onLanguageSelected,
                    onRefresh = onRefresh,
                    modifier = Modifier.fillMaxWidth().then(titleMotion).focusRequester(filters)
                        .onFocusChanged { toolsFocused = it.hasFocus },
                )
                if (size == 0) {
                    Box(Modifier.weight(1f).fillMaxWidth().focusProperties { up = filters }) {
                        when {
                            view.blockingError != null -> BlockingMessage(
                                "Catalogue indisponible", "Vérifie ta connexion puis réessaie.", "Réessayer",
                                { entering = true; onRefresh() }, movie = true,
                            )
                            loading -> BlockingMessage("Chargement du catalogue…", "Tu peux changer de rubrique.", isLoading = true)
                            resumeArea -> BlockingMessage(
                                "Aucune reprise", "Retrouve ici les lectures en cours.", allTitle, { choose(CatalogMenuIds.ALL) }, movie = true,
                            )
                            view.browseOptions.filterCount > 0 -> BlockingMessage(
                                "Aucun résultat", "Essaie une autre combinaison de filtres.", "Effacer les filtres",
                                { applyOptions(MediaBrowseOptions()); onLanguageSelected(null); entering = true }, movie = true,
                            )
                            view.searchQuery.isNotBlank() -> BlockingMessage(
                                "Aucun résultat", "Essaie un autre titre.", "Effacer la recherche", { onSearchChanged("") }, movie = true,
                            )
                            else -> {
                                val all = view.selectedMenuItemId == CatalogMenuIds.ALL && view.selectedLanguage == null
                                BlockingMessage(
                                    if (listOnly) "Ma liste est vide" else if (series) "Aucune série" else "Aucun film",
                                    if (listOnly) "Ajoute un titre à ta liste depuis sa fiche." else "Essaie une autre sélection.",
                                    if (all) "Actualiser" else "Voir tout",
                                    if (all) onRefresh else onSearchEverywhere, movie = true,
                                )
                            }
                        }
                    }
                } else Box(Modifier.fillMaxWidth().height(430.08.dp).then(page.cards).clipToBounds()) {
                    // Position by absolute rank so a page eviction cannot move the focused card.
                    val top = collectionTopRow(target.coerceIn(start, end - 1), topRow, start, end)
                    if (top != topRow) SideEffect { topRow = top }
                    val cardHeight = 143.36.dp
                    val cardWidth = 296.704.dp
                    val first = top * Columns
                    val motion = rememberMovieCollectionMotion(top, view.browseOptions, toolsFocused, reduced)
                    val departing = if (toolsFocused || reduced) top else motion.departingRow(top)
                    val from = maxOf(start, minOf(top, departing) * Columns)
                    val limit = minOf(end, (maxOf(top, departing) + COLLECTION_ROWS) * Columns)
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        translationY = motion.offset(top) * cardHeight.toPx() + (1f - motion.preview.value) * 8.32.dp.toPx()
                        alpha = .5f + .5f * motion.preview.value
                    }) {
                        for (position in from until limit) {
                            val inView = position in first until first + COLLECTION_ROWS * Columns
                            val i = position - start
                            key(cardKey(i)) {
                                val resume = if (resumeArea) resumes[i] else null
                                val item = if (resumeArea) null else posters[i]
                                val id = item?.id ?: resume?.resumeKey?.toIntOrNull()
                                val itemKind = item?.kind ?: resume?.collectionKey?.first ?: kind
                                val itemKey = id?.let { itemKind to it }
                                val loaded = if (item?.posterUrl != null || (navigation != null && item != null)) {
                                    item
                                } else {
                                    rememberLoadedMediaCard(itemKind, id, revision).item ?: item
                                }
                                val opensVersions = !listOnly && item != null && item.id in view.movieVersions
                                val progress = when {
                                    opensVersions -> null
                                    resume != null -> resume
                                    exact != null -> exactProgress?.get(itemKey)
                                    else -> progressByPoster[id.toString()]
                                }
                                val duration = movieRuntimeMillis(
                                    progress, exact?.durations?.get(itemKey) ?: view.browseFacets?.durationById?.get(id),
                                )
                                val timeFilter = view.browseOptions.maximumMinutes != null
                                val finish = remember(timeFilter, duration, now / 60_000L) {
                                    if (timeFilter && duration != null) programmeClockLabel(now + duration) else null
                                }
                                MovieCollectionCard(
                                    item = loaded, resume = resumeArea, opensVersions = opensVersions,
                                    progress = progress,
                                    favorite = !resumeArea && if (exact != null) itemKey in exact.favorites else id in view.favoriteItemIds,
                                    duration = duration, finish = finish,
                                    onSelect = { bounds ->
                                        when {
                                            resume != null -> onResumeSelected(resume)
                                            loaded != null && exact != null -> exact.onItemSelected(loaded)
                                            loaded != null && listOnly -> onListItemSelected(loaded, bounds)
                                            loaded != null -> onItemSelected(loaded, bounds)
                                        }
                                    },
                                    onFavoriteToggled = if (opensVersions || resumeArea || loaded == null) null else ({
                                        if (listOnly) removing = loaded.id
                                        if (exact != null) exact.onFavoriteToggled(loaded) else onFavoriteToggled(loaded)
                                    }),
                                    loadFocusDetails = if (itemKind == kind) loadFocusDetails else ({ null }),
                                    reveal = if (inView) reveal else null, slot = position - first, reduced = reduced,
                                    visible = !covered && inView,
                                    modifier = Modifier.offset(
                                        cardWidth * (position % Columns) + 8.192.dp,
                                        cardHeight * (position / Columns - top) + 8.192.dp,
                                    ).size(cardWidth - 16.384.dp, cardHeight - 16.384.dp)
                                        .then(when {
                                            !inView -> Modifier.focusProperties { canFocus = false }.clearAndSetSemantics { }
                                            position == target -> Modifier.focusRequester(posterFocus)
                                            else -> Modifier
                                        })
                                        .onFocusChanged {
                                            if (it.isFocused && !covered) {
                                                posterId = cardKey(i)
                                                posterIndex = position
                                                navigation?.select(i, 0)
                                            }
                                        }
                                        .onPreviewKeyEvent { event ->
                                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                            val rowPosition = pending ?: position
                                            val destination = when (event.key) {
                                                Key.DirectionLeft -> if (rowPosition % Columns == 0) {
                                                    pending = null
                                                    filters.requestFocus()
                                                    return@onPreviewKeyEvent true
                                                } else rowPosition - 1
                                                Key.DirectionRight -> rowPosition + 1
                                                Key.DirectionUp -> rowPosition - Columns
                                                Key.DirectionDown -> rowPosition + Columns
                                                else -> return@onPreviewKeyEvent false
                                            }
                                            when {
                                                destination < 0 -> {
                                                    pending = null
                                                    filters.requestFocus()
                                                    true
                                                }
                                                destination >= total -> {
                                                    if (rowPosition / Columns < (total - 1) / Columns) pending = total - 1
                                                    true
                                                }
                                                pending != null || event.key == Key.DirectionDown || event.key == Key.DirectionUp ||
                                                    destination !in start until end || destination / Columns != position / Columns -> {
                                                    pending = destination
                                                    true
                                                }
                                                else -> false
                                            }
                                        },
                                )
                            }
                        }
                    }
                }
                if (!covered && search != null) {
                    Spacer(Modifier.weight(1f))
                    CatalogSearchShortcutHint(Modifier.align(Alignment.End).padding(bottom = 12.dp, top = 5.dp, end = 8.dp))
                }
            }
        }
    }
}

@Composable
internal fun MovieProgressLine(progress: PlaybackProgress, modifier: Modifier = Modifier) {
    if (progress.durationMillis < 120_000L || progress.positionMillis !in 1L..progress.durationMillis) return
    val fraction = progress.positionMillis.toFloat() / progress.durationMillis
    Box(modifier.height(4.dp).background(Color.White.copy(alpha = .35f), CircleShape)) {
        Box(Modifier.fillMaxWidth(fraction).height(4.dp).background(CinemaFocus, CircleShape))
    }
}
