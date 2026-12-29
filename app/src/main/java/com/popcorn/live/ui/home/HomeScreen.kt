package com.popcorn.live.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.sports.SportsPoster
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.components.catalogSearchShortcut
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.LocalCatalogPage
import com.popcorn.live.ui.profile.LocalCatalogProfile
import com.popcorn.live.ui.startup.StartupTransition
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress

@Composable
internal fun HomeScreen(
    startup: StartupTransition?,
    resumes: List<PlaybackProgress>?,
    featured: SportsPoster?,
    channels: List<LiveChannel>,
    sourcesByStreamId: Map<Int, List<LiveChannelVariant>>,
    guides: Map<Int, LiveProgrammeGuide>,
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
    onShelfSearch: ((HomeShelf) -> Unit)? = null,
    onBrowseShelf: (HomeShelf, AppSection) -> Unit = { _, section -> onSectionSelected(section) },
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
    var revealed by rememberSaveable { mutableStateOf(false) }
    var rotations by rememberSaveable { mutableIntStateOf(0) }
    val choices = remember(media, mood) { media.mixed.suggestions(mood) }
    val ticket = choices.getOrNull(turn % choices.size.coerceAtLeast(1))
    val picks = remember(media, visit, rotations, ticket) { media.mosaic(visit + rotations, ticket) }
    val navigation = remember(channels.size, picks.size, profile != null) {
        HomeNavigation(channels.size, picks.size, profile != null)
    }
    var target by rememberSaveable { mutableStateOf(HomeTarget.Broadcast) }
    val selected = navigation.resolve(target)
    var column by rememberSaveable { mutableIntStateOf(1) }
    var open by rememberSaveable { mutableStateOf(false) }
    val discover = column == 0
    val shelves = remember(discover, media, previous, mood, first, second) {
        val pair = first?.let { a -> second?.let { b -> a to b } }
        homeShelves(discover, media, previous, mood, pair)
    }
    var row by rememberSaveable { mutableIntStateOf(0) }
    var cardKey by rememberSaveable { mutableStateOf<String?>(null) }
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
                if (it.isFocused) {
                    target = id
                    if (id !in navigation.tools) column = id.column
                }
            }
    }
    fun enter(index: Int) {
        if (index == 1) {
            onOpenGuide()
        } else {
            column = index
            row = 0
            cardKey = null
            open = true
        }
    }
    fun close() {
        open = false
        rotations++
    }
    fun move(dx: Int, dy: Int): Boolean {
        val next = navigation.move(selected, dx, dy, column)
        if (next == null) enter(selected.column) else requesters.getValue(next).requestFocus()
        return true
    }
    val resumeReady = resumes != null || cardKey?.substringBefore('/') !in listOf("series", "movies")
    LaunchedEffect(visible, search?.restoreFocus) {
        if (visible && search?.restoreFocus == true) {
            if (!open) target = HomeTarget.Search
            search.onFocusRestored()
        }
    }
    BackHandler(enabled = visible && startup == null && !choosing && (open || channels.isNotEmpty())) {
        if (open) close() else channels.firstOrNull()?.let(onPlayChannel)
    }
    if (choosing && visible) {
        MoodPicker(open, { choosing = false }) { a, b ->
            if (b == null) {
                mood = a
                turn = if (a == Mood.Any) turn + 1 else 0
                revealed = false
                target = HomeTarget.Ticket
            } else {
                first = a
                second = b
                row = 0
                val pool = media.movies.ifEmpty { media.series }
                cardKey = pool.suggestions(a, b).firstOrNull()?.key
            }
            choosing = false
        }
    }
    val shelf = shelves[row.coerceIn(shelves.indices)]
    val searchShelf: (() -> Unit)? = if (open && onShelfSearch != null) {
        { onShelfSearch(shelf) }
    } else null
    BoxWithConstraints(Modifier.fillMaxSize().catalogSearchShortcut(
        enabled = visible && startup == null && !choosing, onOpen = searchShelf,
    )) {
        val inset = maxWidth * .0435f
        val height = maxHeight
        Box(Modifier.fillMaxSize().then(page.backdrop)) {
            if (!videoReady) {
                val artwork = guides[channels.firstOrNull()?.streamId]?.now(now)?.backdropUrl
                CinemaPanorama(artwork, reducedMotion = false)
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xB7070B15), Color(0x8F080A15), Color(0xFA050813)))))
        }
        Column(
            Modifier.fillMaxSize().then(page.controls).padding(horizontal = inset, vertical = height * .028f),
            verticalArrangement = Arrangement.spacedBy(height * .025f),
        ) {
            HomeHeader(
                now, startup, targetModifier, onOpenSettings, searchShelf,
                Modifier.fillMaxWidth().height(height * .078f).focusProperties { canFocus = !open }.onArrow(::move),
            )
            AnimatedContent(
                targetState = open,
                transitionSpec = {
                    val direction = if (targetState) 1 else -1
                    val travel = tween<androidx.compose.ui.unit.IntOffset>(300, easing = PopcornMotion.Easing)
                    (slideInVertically(travel) { it * direction / 2 } + fadeIn(tween(190))) togetherWith
                        (slideOutVertically(travel) { -it * direction / 2 } + fadeOut(tween(170)))
                },
                modifier = Modifier.weight(1f).fillMaxWidth().then(page.cards).then(startup?.cards ?: Modifier),
                label = "Home shelves",
            ) { expanded ->
                if (expanded) {
                    HomeShelves(
                        shelves, visible && open && !choosing && resumeReady, row, { row = it }, cardKey, { cardKey = it }, ::close,
                    ) { card ->
                        when (card) {
                            HomeCard.Pairing -> choosing = true
                            is HomeCard.Resume -> onResume(card.progress)
                            is HomeCard.Channel -> onPlayChannel(card.channel)
                            is HomeCard.More -> onBrowseShelf(shelf, card.section)
                            is HomeCard.Title -> onDetails(card.item)
                            HomeCard.Browse -> onSectionSelected(AppSection.Live)
                        }
                    }
                } else {
                    LaunchedEffect(visible, selected, open, choosing) {
                        if (visible && !open && !choosing) {
                            withFrameNanos { }
                            requesters.getValue(selected).requestFocus()
                        }
                    }
                    Column(Modifier.fillMaxSize().onArrow(::move), verticalArrangement = Arrangement.spacedBy(height * .028f)) {
                        Row(
                            Modifier.fillMaxWidth().height(height * .60f),
                            horizontalArrangement = Arrangement.spacedBy(inset * .42f),
                        ) {
                            headings.forEachIndexed { index, id ->
                                Column(
                                    Modifier.weight(if (index == 1) 35.4f else 30.3f).fillMaxHeight(),
                                    verticalArrangement = Arrangement.spacedBy(13.dp),
                                ) {
                                    val title = listOf("À découvrir", "Guide TV", "Ciné & séries")[index]
                                    Row(
                                        targetModifier(id).fillMaxWidth().semantics { heading() }
                                            .clickable(role = Role.Button) { enter(index) },
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Copy(title, 26, Modifier.weight(1f, fill = false), if (id == selected) Honey else TextPrimary)
                                        Copy("↓", 19, color = if (column == index) Honey else TextSecondary)
                                    }
                                    when (index) {
                                        0 -> DiscoveryDeck(
                                            ticket, revealed, mood, ticket?.let { mood.matches(it.item) } == true, targetModifier,
                                            onTicket = {
                                                if (ticket == null) enter(0)
                                                else if (revealed) onDetails(ticket.item)
                                                else revealed = true
                                            },
                                            onChoose = { choosing = true },
                                            onSwap = {
                                                if (choices.size <= 1) enter(0)
                                                else {
                                                    turn++
                                                    revealed = false
                                                    target = HomeTarget.Ticket
                                                }
                                            },
                                        )
                                        1 -> GuideDeck(
                                            channels, sourcesByStreamId, guides, now, selected,
                                            startup, targetModifier, onPlayChannel,
                                        ) { onSectionSelected(AppSection.Live) }
                                        2 -> navigation.columns[2].forEachIndexed { y, cells ->
                                            Row(
                                                Modifier.fillMaxWidth().weight(if (picks.size == 3 && y == 0) 1.28f else 1f),
                                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                            ) {
                                                cells.forEach { cell ->
                                                    val card = picks.getOrNull(posters.indexOf(cell))
                                                    HomePoster(
                                                        card ?: HomeCard.More(AppSection.Movies),
                                                        targetModifier(cell).weight(1f).fillMaxHeight(),
                                                        cells.size == 1,
                                                    ) { if (card != null) onDetails(card.item) else enter(2) }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        ShelfPeek(column == 1, shelves, channels, guides, now, Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().then(startup?.information ?: Modifier),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Copy("↑ maintenu   Rechercher", 15, color = TextSecondary)
                Copy(if (open) "Retour   Accueil" else if (channels.isEmpty()) "Retour   Quitter" else "Retour   Plein écran", 15)
            }
        }
    }
}
