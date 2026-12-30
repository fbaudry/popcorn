package com.popcorn.live.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import com.popcorn.live.R
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.sports.SportsPoster
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.components.catalogSearchShortcut
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.media.MediaCategories
import com.popcorn.live.ui.navigation.LocalCatalogPage
import com.popcorn.live.ui.profile.LocalCatalogProfile
import com.popcorn.live.ui.startup.StartupTransition
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress
import kotlinx.coroutines.delay

@Composable
internal fun HomeScreen(
    startup: StartupTransition?,
    resumes: List<PlaybackProgress>?,
    featured: SportsPoster?,
    channels: List<LiveChannel>,
    sourcesByStreamId: Map<Int, List<LiveChannelVariant>>,
    guideFor: (Int) -> LiveProgrammeGuide?,
    now: Long,
    visible: Boolean,
    media: HomeMedia,
    visit: Int,
    videoReady: Boolean,
    onOpenGuide: () -> Unit,
    onSectionSelected: (AppSection) -> Unit,
    onOpenSettings: () -> Unit,
    onPlayChannel: (LiveChannel) -> Unit,
    onResume: (PlaybackProgress) -> Unit,
    onDetails: (MediaItem) -> Unit,
    categories: List<HomeShelf> = emptyList(),
    categoryVisits: CategoryVisits = remember { CategoryVisits() },
    premiereOpen: Boolean = false,
    onOpinion: ((MediaItem) -> Unit)? = null,
    onShelfSearch: ((HomeShelf) -> Unit)? = null,
    onBrowseShelf: (HomeShelf, AppSection) -> Unit = { _, section -> onSectionSelected(section) },
    onPreviewBounds: (Rect?) -> Unit = {},
    loadTicketRuntime: (suspend (MediaItem) -> Long?)? = null,
) {
    val page = LocalCatalogPage.current
    val profile = LocalCatalogProfile.current
    val search = LocalCatalogSearch.current
    val previous = remember(channels, resumes, featured, sourcesByStreamId) {
        homeCards(channels.firstOrNull(), channels, resumes.orEmpty(), featured, sourcesByStreamId)
    }
    var mood by rememberSaveable { mutableStateOf(Mood.Any) }
    var first by rememberSaveable { mutableStateOf<Mood?>(null) }
    var second by rememberSaveable { mutableStateOf<Mood?>(null) }
    var choosing by remember { mutableStateOf(false) }
    var turn by rememberSaveable { mutableIntStateOf(0) }
    var rotations by rememberSaveable { mutableIntStateOf(0) }
    val profileId = profile?.profile?.id
    val context = LocalContext.current
    // Share a tile-sized local image across the deck, even when every remote URL fails.
    val fallback = rememberAsyncImagePainter(remember(context) {
        ImageRequest.Builder(context).data(R.drawable.connection_cinema).size(512, 288).build()
    })
    val images = remember(profileId, visit, fallback) { HomeImages(fallback) }
    val rejected = images.failed
    val shortcuts = remember(channels, sourcesByStreamId, images, rejected) {
        images.stations(channels, sourcesByStreamId)
    }
    var request by remember(profileId, media.movies, media.series) { mutableStateOf<HomeCard.Title?>(null) }
    var runtimes by remember(profileId, media.movies, media.series) { mutableStateOf<Map<String, Long?>>(emptyMap()) }
    LaunchedEffect(request, profileId) {
        val wanted = request ?: return@LaunchedEffect
        val load = loadTicketRuntime ?: return@LaunchedEffect
        val duration = load(wanted.item)
        runtimes = (runtimes.toList().takeLast(TICKET_CACHE_LIMIT - 1) + (wanted.key to duration)).toMap()
        request = null
    }
    val timed = remember(media, runtimes, previous) { media.withTicketRuntimes(runtimes, previous) }
    val illustrated = remember(timed.mixed) { timed.mixed.illustrated() }
    val choices = remember(timed, previous, mood, rejected) {
        if (mood == Mood.Short) timed.underMinutes(MediaKind.Series, 30, previous)
            .filter { images.available(it.image) != null }
        else illustrated.filterNot { it.image?.trim() in rejected }.suggestions(mood)
    }
    // Keep an already revealed ticket when an earlier image fails. A replacement stays hidden.
    var revealedKey by rememberSaveable(profileId) { mutableStateOf<String?>(null) }
    val ticketIndex = remember(choices, turn, revealedKey) {
        val index = revealedKey?.let { key -> choices.indexOfFirst { it.key == key } } ?: -1
        if (index >= 0) index else turn % choices.size.coerceAtLeast(1)
    }
    val ticket = choices.getOrNull(ticketIndex)
    val revealed = ticket != null && ticket.key == revealedKey
    val picks = remember(illustrated, visit, rotations, ticket?.key, rejected) {
        illustrated.mosaic(visit + rotations, ticket, rejected)
    }
    val navigation = remember(shortcuts.size, picks.size, profile != null) {
        HomeNavigation(shortcuts.size, picks.size, profile != null)
    }
    val target = rememberSaveable { mutableStateOf(HomeTarget.Broadcast) }
    val pendingTarget = remember { mutableStateOf<HomeTarget?>(null) }
    val column = rememberSaveable { mutableIntStateOf(1) }
    var open by rememberSaveable { mutableStateOf(false) }
    val discover = rememberSaveable(saver = HomePlaces.Saver) { HomePlaces() }
    val cinema = rememberSaveable(saver = HomePlaces.Saver) { HomePlaces() }
    val discoverShelves = remember(timed, previous, mood, first, second) {
        homeShelves(true, timed, previous, mood, first?.let { a -> second?.let { b -> a to b } })
    }
    val directory = LocalCategoryDirectory.current
    var browsing by remember { mutableStateOf(false) }
    val rows = categoryVisits.rows(categories)
    val cinemaShelves = remember(media, previous, rows) { homeShelves(false, media, previous, Mood.Any, null, rows) }
    val requesters = remember { HomeTarget.entries.associateWith { FocusRequester() } }
    val targetModifier: TargetModifier = { id ->
        val external = when (id) {
            HomeTarget.Search -> search?.focus
            HomeTarget.Profile -> profile?.focus
            else -> null
        }
        Modifier.focusRequester(requesters.getValue(id))
            .then(if (external != null && page.active) Modifier.focusRequester(external) else Modifier)
            .onFocusChanged {
                if (it.isFocused && !open && !choosing && pendingTarget.value == null) {
                    target.value = id
                    if (id !in navigation.tools) column.intValue = id.column
                }
            }
    }
    fun enter(index: Int) {
        if (index == 1) onOpenGuide()
        else {
            column.intValue = index
            if (index == 2) categoryVisits.enter(categories)
            open = true
        }
    }
    fun close() {
        // Android may assign a temporary sibling while the old row becomes unfocusable.
        pendingTarget.value = target.value
        open = false
        if (column.intValue == 2) categoryVisits.leave()
        rotations++
    }
    fun move(dx: Int, dy: Int): Boolean {
        if (choosing || open) return false
        val selected = navigation.resolve(target.value)
        val next = navigation.move(selected, dx, dy, column.intValue)
        if (next == null) enter(selected.column) else requesters.getValue(next).requestFocus()
        return true
    }
    // Capture the intended cell before removing a failed poster or logo. Android may
    // otherwise give focus to the first heading before the next frame.
    val beforeLayout = remember(visible, search?.restoreFocus, open, choosing, navigation, premiereOpen) { target.value }
    LaunchedEffect(visible, search?.restoreFocus, open, choosing, navigation, premiereOpen) {
        if (premiereOpen && !open && !choosing) pendingTarget.value = HomeTarget.Broadcast
        if (!visible || premiereOpen || choosing) return@LaunchedEffect
        if (search?.restoreFocus == true) {
            if (!open) pendingTarget.value = HomeTarget.Search
            search.onFocusRestored()
        }
        if (!open) {
            withFrameNanos { }
            val restore = navigation.resolve(pendingTarget.value ?: beforeLayout)
            pendingTarget.value = null
            requesters.getValue(restore).requestFocus()
        }
    }
    BackHandler(enabled = visible && startup == null && !choosing && (open || channels.isNotEmpty())) {
        if (open) close() else channels.firstOrNull()?.let(onPlayChannel)
    }
    BackHandler(enabled = choosing && !open && visible) {
        pendingTarget.value = HomeTarget.Mood
        choosing = false
    }
    fun chooseMood(choice: Mood) {
        if (mood != choice) discover.reset()
        mood = choice
        turn = if (choice == Mood.Any) ticketIndex + 1 else 0
        request = null
        revealedKey = null
        pendingTarget.value = HomeTarget.Ticket
        choosing = false
    }
    val searchShelf: (() -> Unit)? = if (open && onShelfSearch != null) {
        {
            val left = column.intValue == 0
            val shelves = if (left) discoverShelves else cinemaShelves
            onShelfSearch(shelves[(if (left) discover else cinema).row(shelves)])
        }
    } else null
    val shelvesTravel = rememberHomeTravel(open)
    val travel = page.guideTravel ?: shelvesTravel
    val chrome = page.guideTravel?.layer(HomeLayer.Chrome) ?: Modifier
    val motion = rememberUpdatedState(onPreviewBounds)
    val preview = visible && !open && channels.isNotEmpty()
    // Let the player prepare on return, but uncover its fixed surface only when the tile has arrived.
    val canWatch = videoReady && preview && travel.decksAligned
    BoxWithConstraints(Modifier.fillMaxSize().catalogSearchShortcut(
        enabled = visible && startup == null && !choosing, onOpen = searchShelf,
    )) {
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val bounds = remember(width, height, shortcuts.isEmpty()) {
            val frame = homePreviewBounds(width, height)
            // Without station shortcuts the broadcast tile takes over their full row.
            if (shortcuts.isEmpty()) frame.copy(bottom = frame.bottom + StationRowHeight.value * width / 1280f)
            else frame
        }
        DisposableEffect(bounds, preview) {
            if (preview) motion.value(bounds)
            onDispose { if (preview) motion.value(null) }
        }
        // The native mockup expresses controls in fractions of a 1280 × 720 TV canvas.
        val density = Density(width.coerceAtLeast(1) / 1280f, LocalConfiguration.current.fontScale)
        CompositionLocalProvider(LocalDensity provides density) {
            // Four opaque bands keep the video surface visible without a full-screen stencil.
            Box(Modifier.fillMaxSize().then(page.backdrop).drawBehind {
                if (!canWatch) {
                    drawRect(HomeShade)
                } else {
                    drawRect(HomeShade, size = Size(size.width, bounds.top))
                    drawRect(HomeShade, Offset(0f, bounds.bottom), Size(size.width, size.height - bounds.bottom))
                    drawRect(HomeShade, Offset(0f, bounds.top), Size(bounds.left, bounds.height))
                    drawRect(HomeShade, Offset(bounds.right, bounds.top), Size(size.width - bounds.right, bounds.height))
                }
            })
            Box(Modifier.fillMaxSize().then(page.controls)) {
                HomeHeader(
                    now, startup, targetModifier, onOpenSettings, searchShelf,
                    Modifier.then(chrome).offset(y = 18.14.dp).padding(horizontal = HomeInset).fillMaxWidth().height(52.5.dp)
                        .focusProperties { canFocus = !open }.onArrow(::move),
                )
                Box(Modifier.fillMaxSize().then(page.cards).then(startup?.cards ?: Modifier)) {
                    Row(
                        Modifier.offset(y = DeckTop).fillMaxWidth().height(DeckHeight).padding(horizontal = HomeInset)
                            .then(travel.layer(HomeLayer.Decks)).then(inactiveHomeLayer(open)).onArrow(::move),
                        horizontalArrangement = Arrangement.spacedBy(25.71.dp),
                    ) {
                        headings.forEachIndexed { index, id ->
                            Column(
                                Modifier.weight(if (index == 1) 35.6f else 30f).fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(
                                    if (index == 1) 0.dp else if (index == 2 && picks.size == 3) 17.41.dp else HomeGap,
                                ),
                            ) {
                                HomeHeading(id, targetModifier(id), target, column) { enter(index) }
                                when (index) {
                                    0 -> if (choosing && !open) {
                                        MoodGrid(mood, ::chooseMood)
                                    } else DiscoveryDeck(
                                        ticket, revealed, mood, now, targetModifier, images,
                                        onOpinion = if (ticket is HomeCard.Title && onOpinion != null) {
                                            { onOpinion(ticket.item) }
                                        } else null,
                                        onTicket = {
                                            when {
                                                ticket == null -> enter(0)
                                                revealed && ticket is HomeCard.Title -> onDetails(ticket.item)
                                                revealed && ticket is HomeCard.Resume -> onResume(ticket.progress)
                                                else -> {
                                                    revealedKey = ticket.key
                                                    if (ticket is HomeCard.Title && ticket.runtime() == null &&
                                                        ticket.key !in runtimes && loadTicketRuntime != null
                                                    ) request = ticket
                                                }
                                            }
                                        },
                                        onChoose = { choosing = true },
                                        onSwap = {
                                            if (choices.size <= 1) enter(0)
                                            else {
                                                request = null
                                                turn = ticketIndex + 1
                                                revealedKey = null
                                                requesters.getValue(HomeTarget.Ticket).requestFocus()
                                            }
                                        },
                                    )
                                    1 -> GuideDeck(
                                        channels.firstOrNull(), shortcuts, images, guideFor, now, target, canWatch, visible && !open,
                                        startup, targetModifier, onPlayChannel,
                                    ) { onSectionSelected(AppSection.Live) }
                                    2 -> navigation.columns[2].forEachIndexed { y, cells ->
                                        Row(
                                            Modifier.fillMaxWidth().weight(if (picks.size == 3 && y == 0) 1.28f else 1f),
                                            horizontalArrangement = Arrangement.spacedBy(if (picks.size == 3) 17.41.dp else HomeGap),
                                        ) {
                                            cells.forEachIndexed { x, cell ->
                                                val card = picks.getOrNull(posters.indexOf(cell))
                                                HomePoster(
                                                    card ?: HomeCard.More(AppSection.Movies),
                                                    targetModifier(cell).weight(1f).fillMaxHeight(),
                                                    cells.size == 1, images = images,
                                                    fullHeight = navigation.columns[2].size == 1,
                                                    pivot = when {
                                                        y != navigation.columns[2].lastIndex -> TransformOrigin.Center
                                                        picks.size == 3 -> TransformOrigin(x.toFloat(), 1f)
                                                        else -> BottomCenter
                                                    },
                                                ) { if (card != null) onDetails(card.item) else enter(2) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    HomeSections(
                        column, open, visible && !choosing, startup == null && !premiereOpen,
                        travel, discoverShelves, cinemaShelves,
                        discover, cinema, channels, guideFor, now, images, ::close,
                        if (directory.choices.isEmpty()) null else ({ browsing = true }),
                    ) { shelf, card ->
                        when (card) {
                            HomeCard.Pairing -> choosing = true
                            is HomeCard.Resume -> onResume(card.progress)
                            is HomeCard.Channel -> onPlayChannel(card.channel)
                            is HomeCard.More -> onBrowseShelf(shelf, card.section)
                            is HomeCard.Title -> onDetails(card.item)
                            HomeCard.Browse -> onSectionSelected(AppSection.Live)
                        }
                    }
                }
                if (browsing && open && visible) {
                    val current = cinemaShelves[cinema.row(cinemaShelves)]
                    val kind = if (current.section == AppSection.Series) MediaKind.Series else MediaKind.Movies
                    MediaCategories(kind, current.menu, onDismiss = { browsing = false }) { choice ->
                        browsing = false
                        val shelf = choice.shelf()
                        onBrowseShelf(shelf, shelf.section)
                    }
                }
                if (choosing && open && visible) {
                    PairPicker(onDismiss = { choosing = false }) { a, b ->
                        first = a
                        second = b
                        discover.selectDuoResult()
                        choosing = false
                    }
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).then(chrome).fillMaxWidth().padding(horizontal = HomeInset)
                        .padding(bottom = 15.dp).then(startup?.information ?: Modifier),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Copy("↑ maintenu   Rechercher", 17, color = TextSecondary)
                    if (open && column.intValue == 2 && directory.choices.isNotEmpty()) {
                        CategoryHint(cinema, cinemaShelves)
                    }
                    Copy(if (open) "Retour   Accueil" else if (channels.isEmpty()) "Retour   Quitter" else "Retour   Plein écran", 17)
                }
            }
        }
    }
}

@Composable
private fun CategoryHint(cinema: HomePlaces, shelves: List<HomeShelf>) {
    val atStart by remember(cinema, shelves) {
        derivedStateOf { cinema.position(shelves[cinema.row(shelves)]).column == 0 }
    }
    Copy(if (atStart) "←   Toutes les catégories" else "←   Catégories en début de rangée", 17, color = Honey)
}

private val HomeShade = Color(0xFF10131E)

private fun inactiveHomeLayer(inactive: Boolean) =
    if (inactive) Modifier.focusProperties { canFocus = false }.clearAndSetSemantics { } else Modifier

@Composable
private fun HomeHeading(
    id: HomeTarget,
    modifier: Modifier,
    selected: State<HomeTarget>,
    column: MutableIntState,
    onClick: () -> Unit,
) {
    val index = id.column
    val title = when (index) {
        0 -> "À découvrir"
        1 -> "Guide TV"
        else -> "Ciné & séries"
    }
    Row(
        modifier.fillMaxWidth().height(if (index == 1) 49.54.dp else 36.74.dp).semantics { heading() }
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Copy(title, 30, Modifier.weight(1f, fill = false), if (id == selected.value) Honey else TextPrimary)
        Copy("⌄", 26, color = if (column.intValue == index) Honey else TextSecondary)
    }
}

@Composable
private fun HomeSections(
    column: MutableIntState,
    open: Boolean,
    visible: Boolean,
    ready: Boolean,
    travel: HomeTravel,
    discoverShelves: List<HomeShelf>,
    cinemaShelves: List<HomeShelf>,
    discover: HomePlaces,
    cinema: HomePlaces,
    channels: List<LiveChannel>,
    guideFor: (Int) -> LiveProgrammeGuide?,
    now: Long,
    images: HomeImages,
    onBack: () -> Unit,
    onCategories: (() -> Unit)?,
    onClick: (HomeShelf, HomeCard) -> Unit,
) {
    val side = column.intValue
    val idle = visible && ready
    // Preview and guide updates must not rebuild each poster's click handler.
    val latestClick = rememberUpdatedState(onClick)
    val latestBack = rememberUpdatedState(onBack)
    val select: (HomeShelf, HomeCard) -> Unit = { shelf, card -> latestClick.value(shelf, card) }
    val back: () -> Unit = { latestBack.value() }
    val cinemaDepth = rememberShelfDepth(2, side, open, idle, cinemaShelves.size > 1)
    val discoverDepth = rememberShelfDepth(0, side, open, idle, discoverShelves.size > 1)
    Box(
        Modifier.offset(y = PeekTop).fillMaxWidth().height(134.dp).padding(horizontal = HomeInset)
            .then(travel.layer(HomeLayer.Peek)),
    ) {
        GuidePeek(channels, guideFor, now, shown = side == 1)
        if (side == 0 || discoverDepth > 0) ShelfPeek(discoverShelves, discover, side == 0, open, images)
        if (side == 2 || cinemaDepth > 0) ShelfPeek(cinemaShelves, cinema, side == 2, open, images)
    }
    fun panel(index: Int) = Modifier.fillMaxSize()
        .then(inactiveHomeLayer(!open || side != index))
        .drawWithContent { if (side == index) drawContent() }

    if (discoverDepth >= 2) {
        Box(panel(0)) {
            HomeShelves(discoverShelves, discover, visible && open && side == 0, travel, back, select,
                rowLimit = discoverDepth - 1)
        }
    }
    if (cinemaDepth >= 2) {
        Box(panel(2)) {
            HomeShelves(cinemaShelves, cinema, visible && open && side == 2, travel, back, select,
                onCategories, rowLimit = cinemaDepth - 1)
        }
    }
}

// Stagger the preview and the two visible rows while the dashboard is idle.
// An early visit always opens both rows immediately. Once prepared, they survive a
// trip through the middle column without remounting painters or requesting focus.
@Composable
private fun rememberShelfDepth(index: Int, side: Int, open: Boolean, idle: Boolean, hasContent: Boolean): Int {
    var depth by remember { mutableIntStateOf(0) }
    LaunchedEffect(side, open, idle, hasContent) {
        if (open) {
            if (side == index) depth = 3
            return@LaunchedEffect
        }
        if (!idle || !hasContent || depth == 3) return@LaunchedEffect
        if (side == index) {
            depth = maxOf(1, depth)
            delay(240)
        } else {
            if (side != 1) return@LaunchedEffect
            delay(if (index == 2) 400 else 1_200)
        }
        while (depth < 3) {
            withFrameNanos { }
            depth++
            if (depth < 3) delay(180)
        }
    }
    return if (open && side == index) 3 else depth
}
