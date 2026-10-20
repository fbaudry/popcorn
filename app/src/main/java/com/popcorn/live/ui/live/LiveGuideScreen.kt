package com.popcorn.live.ui.live

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgramme
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.navigation.catalogMenuLabel
import com.popcorn.live.ui.theme.ElectricCyan
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun LiveGuideScreen(
    channels: List<LiveChannel>,
    initialChannelId: Int?,
    scope: String,
    guides: Map<Int, LiveProgrammeGuide>,
    favoriteChannelIds: Set<Int>,
    onChannelFocused: (Int) -> Unit,
    onChannelSelected: (LiveChannel) -> Unit,
    onFavoriteToggled: (LiveChannel) -> Unit,
    onRefresh: (Int) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var selectedId by rememberSaveable { mutableIntStateOf(initialChannelId ?: channels.firstOrNull()?.streamId ?: -1) }
    var focusChannelId by remember { mutableStateOf<Int?>(selectedId) }
    val selected = channels.firstOrNull { it.streamId == selectedId } ?: channels.firstOrNull()
    val channelState = rememberLazyListState(initialFirstVisibleItemIndex = channels.indexOfFirst { it.streamId == selectedId }.coerceAtLeast(0))
    val scheduleState = rememberLazyListState()
    val now = rememberProgrammeClock()
    val guide = guides[selected?.streamId]
    val programmes = guide?.upcoming(now, 48).orEmpty()
    LaunchedEffect(channels, selectedId) {
        if (channels.none { it.streamId == selectedId }) {
            selectedId = selected?.streamId ?: -1
            channelState.scrollToItem(0)
            focusChannelId = selected?.streamId
        }
    }
    LaunchedEffect(selected?.streamId, now / 60_000) {
        selected?.let { onChannelFocused(it.streamId) }
    }
    LaunchedEffect(selected?.streamId) { scheduleState.scrollToItem(0) }
    Column(Modifier.fillMaxSize().background(Obsidian).padding(24.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Guide TV", color = TextPrimary, style = MaterialTheme.typography.displayLarge)
                Text("${catalogMenuLabel(scope).scopeTitle} · ${SimpleDateFormat("EEEE d MMMM · HH:mm", Locale.FRANCE).format(Date(now))}",
                    color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
            }
            TvActionButton("Retour aux chaînes", onBack)
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.weight(1f)) {
            LazyColumn(
                state = channelState,
                verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 12.dp),
                modifier = Modifier.width(250.dp).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(SurfaceLow).padding(10.dp),
            ) {
                items(channels, key = { it.streamId }) { channel ->
                    val requester = remember { FocusRequester() }
                    val interaction = remember { MutableInteractionSource() }
                    val focused by interaction.collectIsFocusedAsState()
                    LaunchedEffect(focusChannelId) {
                        if (channel.streamId == focusChannelId) {
                            withFrameNanos { }
                            requester.requestFocus()
                            focusChannelId = null
                        }
                    }
                    Text(
                        text = catalogDisplayTitle(channel.name), color = if (focused) Color.Black else TextPrimary,
                        style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .background(if (focused) ElectricCyan else if (channel.streamId == selected?.streamId) SurfaceHighest else Color.Transparent)
                            .focusRequester(requester).onFocusChanged { if (it.isFocused) selectedId = channel.streamId }
                            .clickable(interactionSource = interaction, indication = null, role = Role.Button) { onChannelSelected(channel) }
                            .focusable(interactionSource = interaction).padding(horizontal = 12.dp, vertical = 14.dp),
                    )
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                selected?.let { channel ->
                    Text(catalogDisplayTitle(channel.name), color = TextPrimary, style = MaterialTheme.typography.headlineLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvActionButton("Regarder", { onChannelSelected(channel) }, primary = true)
                        TvActionButton(if (channel.streamId in favoriteChannelIds) "Retirer des favoris" else "Ajouter aux favoris", { onFavoriteToggled(channel) })
                        TvActionButton("Actualiser", { onRefresh(channel.streamId) })
                    }
                }
                when {
                    programmes.isNotEmpty() -> LazyColumn(
                        state = scheduleState, verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 12.dp), modifier = Modifier.weight(1f),
                    ) {
                        items(programmes, key = { "${it.id}:${it.startAtMillis}:${it.endAtMillis}" }) { programme -> ProgrammeRow(programme, now) }
                    }
                    else -> Column(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp)).background(SurfaceLow).padding(24.dp), verticalArrangement = Arrangement.Center) {
                        Text(if (guide?.isLoading == true) "Chargement des programmes…" else "Programme non communiqué",
                            color = TextPrimary, style = MaterialTheme.typography.headlineLarge)
                        Spacer(Modifier.height(10.dp))
                        Text(guide?.errorMessage ?: "Les horaires ne sont pas disponibles pour cette chaîne. Tu peux toujours la regarder en direct.",
                            color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgrammeRow(programme: LiveProgramme, now: Long) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val current = programme.startAtMillis <= now && now < programme.endAtMillis
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (focused) SurfaceHighest else SurfaceLow)
            .border(2.dp, if (focused) ElectricCyan else Color.Transparent, RoundedCornerShape(12.dp))
            .focusable(interactionSource = interaction).padding(14.dp),
    ) {
        val day = SimpleDateFormat("EEE d MMM", Locale.FRANCE).format(Date(programme.startAtMillis))
        Text("$day · ${programmeTimeRange(programme)}${if (current) " · EN DIRECT" else ""}",
            color = if (current) ElectricCyan else TextSecondary, style = MaterialTheme.typography.labelLarge)
        Text(programme.title, color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        programme.description?.let {
            Text(it, color = TextSecondary, style = MaterialTheme.typography.bodyLarge,
                maxLines = if (focused) 8 else 2, overflow = TextOverflow.Ellipsis)
        }
        if (current) ProgrammeProgress(programme.progressAt(now))
    }
}
