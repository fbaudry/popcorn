package com.popcorn.live.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.sports.SportsPoster
import com.popcorn.live.ui.components.CatalogTopBar
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.theme.CatalogBackground
import com.popcorn.live.ui.theme.FocusSurface
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress

@Composable
internal fun HomeScreen(
    resumes: List<PlaybackProgress>,
    lastChannel: LiveChannel?,
    featured: SportsPoster?,
    channels: List<LiveChannel>,
    guides: Map<Int, LiveProgrammeGuide>,
    now: Long,
    visible: Boolean,
    onSectionSelected: (AppSection) -> Unit,
    onOpenSettings: () -> Unit,
    onPlayChannel: (LiveChannel) -> Unit,
    onResume: (PlaybackProgress) -> Unit,
) {
    val nowChannels = channels.filter { it.streamId != lastChannel?.streamId }.take(3)
    val readyFeature = featured?.takeIf { it.channel != null }
    val keys = resumes.map { "${it.kind.storageKey}/${it.itemId}" } +
        listOfNotNull("last", readyFeature?.event?.id) + nowChannels.map { "channel/${it.streamId}" }
    val requesters = remember(keys) { keys.associateWith { FocusRequester() } }
    var launchKey by rememberSaveable { mutableStateOf<String?>(null) }
    var entryFocused by remember { mutableStateOf(false) }
    LaunchedEffect(visible, keys) {
        if (!visible) entryFocused = false
        if (visible && !entryFocused) {
            val target = launchKey?.takeIf { it in keys } ?: keys.firstOrNull()
            withFrameNanos { }
            if (target != null) requesters[target]?.requestFocus()
            entryFocused = true
        }
    }

    Column(
        Modifier.fillMaxSize().background(CatalogBackground).padding(horizontal = 32.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CatalogTopBar(AppSection.Home, onSectionSelected, onOpenSettings)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (readyFeature != null) {
                val feature = readyFeature.event
                val channel = requireNotNull(readyFeature.channel)
                HomeTile(
                    feature.title,
                    feature.subtitle,
                    feature.imageUrl,
                    requesters.getValue(feature.id),
                    modifier = Modifier.fillMaxWidth().height(170.dp),
                    featured = true,
                ) {
                    launchKey = feature.id
                    onPlayChannel(channel)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(2f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HomeHeading("Reprendre")
                    if (resumes.isEmpty()) {
                        Box(
                            Modifier.fillMaxWidth().heightIn(min = 88.dp)
                                .background(SurfaceHigh, RoundedCornerShape(12.dp)).padding(16.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) { Text("Tes films et séries en cours apparaîtront ici.", color = TextSecondary) }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            resumes.forEach { item ->
                                val id = "${item.kind.storageKey}/${item.itemId}"
                                val progress = if (item.durationMillis > 0) {
                                    (item.positionMillis.toFloat() / item.durationMillis).coerceIn(0f, 1f)
                                } else null
                                HomeTile(
                                    item.title,
                                    if (item.kind.storageKey == "series") "Série · Reprendre" else "Film · Reprendre",
                                    item.imageUrl,
                                    requesters.getValue(id),
                                    Modifier.weight(1f),
                                    progress = progress,
                                ) {
                                    launchKey = id
                                    onResume(item)
                                }
                            }
                        }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HomeHeading("Direct")
                    HomeTile(
                        lastChannel?.name ?: "Regarder le Direct",
                        if (lastChannel != null) "Dernière chaîne" else null,
                        lastChannel?.streamIcon,
                        requesters.getValue("last"),
                        modifier = Modifier.fillMaxWidth(),
                        logo = lastChannel != null,
                    ) {
                        launchKey = "last"
                        if (lastChannel != null) onPlayChannel(lastChannel) else onSectionSelected(AppSection.Live)
                    }
                }
            }
            if (nowChannels.isNotEmpty()) {
                HomeHeading("En ce moment")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    nowChannels.forEach { channel ->
                        val id = "channel/${channel.streamId}"
                        HomeTile(
                            channel.name,
                            guides[channel.streamId]?.now(now)?.title,
                            channel.streamIcon,
                            requesters.getValue(id),
                            Modifier.weight(1f),
                            logo = true,
                        ) {
                            launchKey = id
                            onPlayChannel(channel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeading(title: String) {
    Text(title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
}

@Composable
private fun HomeTile(
    title: String,
    subtitle: String?,
    image: String?,
    requester: FocusRequester,
    modifier: Modifier = Modifier,
    logo: Boolean = false,
    featured: Boolean = false,
    progress: Float? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier.heightIn(min = 88.dp)
            .focusRequester(requester)
            .onFocusChanged { focused = it.hasFocus }
            .clip(shape)
            .background(if (focused) SurfaceHighest else SurfaceHigh)
            .border(if (focused) 2.dp else 1.dp, if (focused) FocusSurface else OutlineGhost, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (logo) {
            ChannelLogo(title, image, Modifier.size(width = 52.dp, height = 32.dp))
        } else if (image != null && !featured) {
            AsyncImage(
                model = image,
                contentDescription = null,
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(7.dp)),
                contentScale = ContentScale.Crop,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                title,
                color = TextPrimary,
                style = if (featured) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) Text(subtitle, color = TextSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (progress != null) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
        if (featured && image != null) {
            AsyncImage(
                model = image,
                contentDescription = null,
                modifier = Modifier.weight(1.2f).fillMaxHeight().clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop,
            )
        }
    }
}
