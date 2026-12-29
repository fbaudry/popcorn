package com.popcorn.live.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.sports.SportsPoster
import com.popcorn.live.ui.components.CatalogTopBar
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.live.ChannelCard
import com.popcorn.live.ui.live.programmeClockLabel
import com.popcorn.live.ui.media.playbackTimeLabel
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.LocalCatalogPage
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.LiveRed
import com.popcorn.live.ui.startup.StartupTransition
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress

@Composable
internal fun HomeScreen(
    startup: StartupTransition?,
    resumes: List<PlaybackProgress>?,
    lastChannel: LiveChannel?,
    featured: SportsPoster?,
    channels: List<LiveChannel>,
    sourcesByStreamId: Map<Int, List<LiveChannelVariant>>,
    guides: Map<Int, LiveProgrammeGuide>,
    now: Long,
    visible: Boolean,
    onSectionSelected: (AppSection) -> Unit,
    onOpenSettings: () -> Unit,
    onPlayChannel: (LiveChannel) -> Unit,
    onResume: (PlaybackProgress) -> Unit,
) {
    val page = LocalCatalogPage.current
    val cards = remember(lastChannel, channels, resumes, featured, sourcesByStreamId) {
        homeCards(lastChannel, channels, resumes.orEmpty(), featured, sourcesByStreamId)
    }
    val keys = cards.map { it.key }
    val requesters = remember(keys) { keys.associateWith { FocusRequester() } }
    val homeTab = remember { FocusRequester() }
    var selectedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var previousIndex by rememberSaveable { mutableIntStateOf(0) }
    val selection = cards[homeFocusIndex(cards, selectedKey, previousIndex)]
    val restoringSearch = LocalCatalogSearch.current?.restoreFocus == true
    var focusAtEntry by remember(visible) { mutableStateOf(!restoringSearch) }
    var inHeader by remember(visible) { mutableStateOf(restoringSearch) }

    // Removing the focused tile can move focus to the header during the next layout pass.
    val restoreNeighbour = !inHeader && selectedKey != null && selectedKey !in keys
    LaunchedEffect(visible, keys, resumes != null) {
        if (!visible) return@LaunchedEffect
        // Room can still be reading the exact resume we are returning to.
        if (selectedKey != null && selectedKey !in keys && resumes == null) return@LaunchedEffect
        withFrameNanos { }
        if (focusAtEntry || restoreNeighbour) {
            requesters.getValue(selection.key).requestFocus()
            focusAtEntry = false
        }
    }

    val channel = selection as? HomeCard.Channel
    val guide = channel?.takeIf { it.sport == null }?.let { guides[it.channel.streamId] }
    val programme = guide?.now(now)
    val reduced = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    val reveal = remember(selection.key, reduced) { Animatable(if (reduced || channel != null) 1f else 0f) }
    if (!reduced && channel == null) LaunchedEffect(reveal) {
        reveal.animateTo(1f, tween(PopcornMotion.CONTEXT_MILLIS, easing = PopcornMotion.Easing))
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().onPreviewKeyEvent {
            if (it.type == KeyEventType.KeyDown) focusAtEntry = false
            false
        },
    ) {
        val inset = maxWidth * .06f
        val gap = maxWidth * .01f
        val width = (maxWidth - inset * 2 - gap * 3) / 4
        Box(Modifier.matchParentSize().then(page.backdrop).background(Color.Black)) {
            HomePanorama(selection, programme?.backdropUrl, reduced)
        }
        Column(
            Modifier.fillMaxSize().padding(start = inset, end = inset, top = 32.dp, bottom = maxHeight * .07f),
        ) {
            Box(Modifier.onFocusChanged { inHeader = it.hasFocus }.focusGroup()) {
                CatalogTopBar(
                    AppSection.Home,
                    onSectionSelected,
                    onOpenSettings,
                    modifier = startup?.navigation ?: Modifier,
                    selectedSectionFocus = homeTab,
                    downFocus = requesters.getValue(selection.key),
                    brandModifier = startup?.logoTarget ?: Modifier,
                )
            }
            Column(
                Modifier.weight(1f).fillMaxWidth(.6f).then(page.controls).then(page.title)
                    .then(startup?.information ?: Modifier).graphicsLayer {
                        alpha = .72f + .28f * reveal.value
                        translationY = (1f - reveal.value) * PopcornMotion.CONTROLS_OFFSET_DP.dp.toPx()
                    },
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            ) {
                when (selection) {
                    is HomeCard.Channel -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            HomeCaption(selection, TextPrimary, large = true)
                            if (programme != null || selection.sport != null) {
                                Spacer(Modifier.size(1.dp, 18.dp).background(TextSecondary.copy(alpha = .6f)))
                                Text(
                                    selection.station,
                                    Modifier.weight(1f, fill = false),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        HomeTitle(programme?.title ?: selection.title)
                        if (programme != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                HomeInfo(programmeClockLabel(programme.startAtMillis))
                                HomeProgress(programme.progressAt(now))
                                HomeInfo(programmeClockLabel(programme.endAtMillis))
                            }
                            guide.next(now)?.takeIf { it.startAtMillis >= programme.endAtMillis }?.let {
                                Row(horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                                    HomeInfo("À suivre", TextSecondary)
                                    HomeInfo(it.title)
                                }
                            }
                        }
                        selection.sport?.event?.let { HomeInfo(it.subtitle) }
                    }
                    is HomeCard.Resume -> {
                        HomeInfo(selection.metadata)
                        HomeTitle(selection.title)
                        selection.episode?.let { HomeInfo(it, TextSecondary) }
                        val progress = selection.progress
                        val remaining = progress.durationMillis - progress.positionMillis
                        if (remaining > 0L) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                HomeProgress(progress.positionMillis.toFloat() / progress.durationMillis)
                                val minutes = (remaining + 59_999) / 60_000
                                HomeInfo(if (minutes == 1L) "1 min restante" else "$minutes min restantes")
                            }
                        } else {
                            HomeInfo("Reprendre à ${playbackTimeLabel(progress.positionMillis)}")
                        }
                    }
                    HomeCard.Browse -> HomeTitle("Regarder la TV")
                }
            }
            Row(
                Modifier.fillMaxWidth().then(page.cards).then(startup?.cards ?: Modifier).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                cards.forEachIndexed { index, card ->
                    key(card.key) {
                        val tile = Modifier.width(width).aspectRatio(2.42f)
                            .then(if (visible && index == 0 && startup != null) startup.firstCard else Modifier)
                            .focusRequester(requesters.getValue(card.key))
                            .focusProperties { up = homeTab }
                            .onFocusChanged {
                                if (it.isFocused) {
                                    selectedKey = card.key
                                    previousIndex = index
                                }
                            }
                        if (card is HomeCard.Channel && card.sport == null) {
                            ChannelCard(
                                channel = card.channel,
                                sources = sourcesByStreamId[card.channel.streamId].orEmpty(),
                                guide = guides[card.channel.streamId],
                                now = now,
                                onPlay = { onPlayChannel(card.channel) },
                                modifier = tile,
                            )
                        } else {
                            HomeTile(card, tile) {
                                when (card) {
                                    is HomeCard.Channel -> onPlayChannel(card.channel)
                                    is HomeCard.Resume -> onResume(card.progress)
                                    HomeCard.Browse -> onSectionSelected(AppSection.Live)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTitle(title: String) {
    val longTitle = title.length > 44
    val size = when {
        longTitle -> 32
        title.length > 17 -> 36
        else -> 42
    }
    Text(
        title,
        style = MaterialTheme.typography.displayLarge,
        color = TextPrimary,
        modifier = Modifier.semantics { heading() },
        fontSize = size.sp,
        lineHeight = (size + 6).sp,
        letterSpacing = (-.8).sp,
        maxLines = if (longTitle) 3 else 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun HomeInfo(text: String, color: Color = TextPrimary) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Medium,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun HomeProgress(progress: Float) {
    Box(Modifier.width(222.dp).height(5.dp).background(TextPrimary.copy(alpha = 0.32f), CircleShape)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(CinemaFocus, CircleShape))
    }
}

@Composable
private fun HomeCaption(card: HomeCard, color: Color, large: Boolean = false) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (large) 9.dp else 6.dp),
    ) {
        if (card is HomeCard.Channel && card.live) {
            Spacer(Modifier.size(if (large) 10.dp else 8.dp).background(LiveRed, CircleShape))
        }
        Text(
            card.caption,
            color = color,
            style = MaterialTheme.typography.titleLarge,
            fontSize = if (large) 20.sp else 16.sp,
            fontWeight = if (large) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HomeTile(card: HomeCard, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier.onFocusChanged { focused = it.isFocused }
            .border(2.dp, if (focused) CinemaFocus else Color.Transparent, RoundedCornerShape(20.dp))
            .padding(4.dp)
            .clip(shape)
            .background(if (focused) CinemaFocus else Color.White.copy(alpha = .09f))
            .border(1.dp, if (focused) Color.Transparent else Color.White.copy(alpha = .22f), shape)
            .clickable(
                role = Role.Button,
                interactionSource = null,
                indication = null,
                onClickLabel = when (card) {
                    is HomeCard.Channel -> "Regarder"
                    is HomeCard.Resume -> "Reprendre"
                    HomeCard.Browse -> "Ouvrir la TV"
                },
                onClick = onClick,
            )
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.fillMaxHeight().aspectRatio(1f).clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF232123)).clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            if (card == HomeCard.Browse) {
                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(30.dp), tint = CinemaFocus)
            } else {
                val logo = card is HomeCard.Channel && card.sport?.event?.imageUrl == null
                val zoom = animateFloatAsState(
                    if (!focused) 1f else if (card is HomeCard.Channel) 1.02f else PopcornMotion.ARTWORK_FOCUS_SCALE,
                    tween(PopcornMotion.FOCUS_MILLIS, easing = PopcornMotion.Easing),
                    label = "Home tile artwork",
                )
                HomeImage(
                    title = card.title,
                    image = card.image,
                    scale = if (logo) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().padding(if (logo) 6.dp else 0.dp).graphicsLayer {
                        scaleX = zoom.value
                        scaleY = zoom.value
                    },
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                card.title,
                color = if (focused) FocusText else TextPrimary,
                style = MaterialTheme.typography.titleLarge,
                fontSize = if (card.title.length >= 11) 18.sp else 20.sp,
                letterSpacing = (-0.4).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            HomeCaption(card, if (focused) FocusText else TextSecondary)
        }
    }
}

@Composable
private fun HomeImage(
    title: String,
    image: String?,
    scale: ContentScale,
    modifier: Modifier,
) {
    val initials = remember(title) {
        if (title.length <= 3) title else {
            title.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.uppercase()
        }
    }
    val fallback: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                initials,
                color = TextPrimary,
                style = MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                lineHeight = 30.sp,
                letterSpacing = (-1).sp,
                maxLines = 1,
            )
        }
    }
    if (image.isNullOrBlank()) {
        Box(modifier) { fallback() }
    } else {
        SubcomposeAsyncImage(
            model = image,
            contentDescription = null,
            modifier = modifier,
            contentScale = scale,
            loading = { fallback() },
            error = { fallback() },
        )
    }
}
