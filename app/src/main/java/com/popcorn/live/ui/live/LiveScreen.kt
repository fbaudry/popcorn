package com.popcorn.live.ui.live

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.ui.components.CatalogHeader
import com.popcorn.live.ui.components.CatalogSidebar
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.theme.ElectricCyan
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

@Composable
fun LiveScreen(
    state: LiveUiState,
    selectedSection: AppSection,
    onSectionSelected: (AppSection) -> Unit,
    onMenuItemSelected: (String) -> Unit,
    onSearchChanged: (String) -> Unit,
    onRefresh: () -> Unit,
    onChannelSelected: (LiveChannel) -> Unit,
    onFavoriteToggled: (LiveChannel) -> Unit,
    programmeGuides: Map<Int, LiveProgrammeGuide> = emptyMap(),
    onLoadProgrammes: (Int, Boolean) -> Unit = { _, _ -> },
) {
    val gridState = rememberLazyGridState()
    var focusedId by rememberSaveable { mutableStateOf<Int?>(null) }
    var restoreFocus by rememberSaveable { mutableStateOf(false) }
    var showGuide by rememberSaveable { mutableStateOf(false) }
    val currentId = focusedId?.takeIf { id -> state.visibleChannels.any { it.streamId == id } }
        ?: state.visibleChannels.firstOrNull()?.streamId
    val now = rememberProgrammeClock()
    LaunchedEffect(currentId, now / 60_000) {
        currentId?.let { onLoadProgrammes(it, false) }
    }
    if (showGuide) {
        LiveGuideScreen(
            channels = state.visibleChannels,
            initialChannelId = currentId,
            scope = state.menuItems.firstOrNull { it.id == state.selectedMenuItemId }?.title ?: "Toutes les chaînes",
            guides = programmeGuides,
            favoriteChannelIds = state.favoriteChannelIds,
            onChannelFocused = { focusedId = it },
            onChannelSelected = { restoreFocus = true; onChannelSelected(it) },
            onFavoriteToggled = onFavoriteToggled,
            onRefresh = { onLoadProgrammes(it, true) },
            onBack = { showGuide = false; restoreFocus = true },
        )
        return
    }
    Row(
        modifier = Modifier.fillMaxSize()
            .background(Brush.linearGradient(listOf(Obsidian, Color(0xFF101827), Obsidian)))
            .padding(horizontal = 22.dp, vertical = 18.dp),
    ) {
        CatalogSidebar(
            section = AppSection.Live,
            menuItems = state.menuItems,
            selectedMenuItemId = state.selectedMenuItemId,
            selectedSection = selectedSection,
            onSectionSelected = onSectionSelected,
            onMenuItemSelected = onMenuItemSelected,
        )
        Spacer(Modifier.width(18.dp))
        Column(Modifier.fillMaxSize()) {
            CatalogHeader(
                title = "En direct",
                searchPlaceholder = "Rechercher une chaîne",
                searchQuery = state.searchQuery,
                searchSuggestions = state.searchSuggestions,
                isApproximateSearch = state.isApproximateSearch,
                searchScope = state.menuItems.firstOrNull { it.id == state.selectedMenuItemId }?.title ?: "Toutes les chaînes",
                resultCount = state.visibleChannels.size,
                isRefreshing = state.isRefreshing,
                refreshError = state.metadata.lastRefreshError,
                hasCachedCatalog = state.categories.isNotEmpty() || state.visibleChannels.isNotEmpty(),
                onSearchChanged = onSearchChanged,
                onRefresh = onRefresh,
                requestSearchFocusOnOpen = !restoreFocus,
                actions = {
                    TvActionButton("Guide TV", onClick = { showGuide = true })
                },
            )
            Spacer(Modifier.height(12.dp))
            when {
                state.blockingError != null -> BlockingMessage(
                    "Catalogue indisponible", "Vérifie la connexion, puis réessaie.",
                    actionLabel = "Réessayer", onAction = onRefresh,
                )
                state.categories.isEmpty() && state.visibleChannels.isEmpty() && state.metadata.lastSuccessfulRefreshAt == null ->
                    BlockingMessage("Chargement du catalogue", "Tes chaînes seront disponibles dans un instant.", isLoading = true)
                state.visibleChannels.isEmpty() -> BlockingMessage(
                    liveEmptyTitle(state), liveEmptyMessage(state),
                    actionLabel = if (state.searchQuery.isNotBlank()) "Effacer la recherche" else "Toutes les chaînes",
                    onAction = { if (state.searchQuery.isNotBlank()) onSearchChanged("") else onMenuItemSelected(CatalogMenuIds.ALL) },
                )
                else -> {
                    LiveProgrammePreview(
                        channel = state.visibleChannels.firstOrNull { it.streamId == currentId },
                        guide = programmeGuides[currentId],
                        nowMillis = now,
                    )
                    Spacer(Modifier.height(12.dp))
                    ChannelGrid(
                        channels = state.visibleChannels,
                        favoriteChannelIds = state.favoriteChannelIds,
                        gridState = gridState,
                        restoreChannelId = currentId.takeIf { restoreFocus },
                        onFocusRestored = { restoreFocus = false },
                        onChannelFocused = { focusedId = it },
                        onChannelSelected = { restoreFocus = true; onChannelSelected(it) },
                        onFavoriteToggled = onFavoriteToggled,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelGrid(
    channels: List<LiveChannel>,
    favoriteChannelIds: Set<Int>,
    gridState: LazyGridState,
    restoreChannelId: Int?,
    onFocusRestored: () -> Unit,
    onChannelFocused: (Int) -> Unit,
    onChannelSelected: (LiveChannel) -> Unit,
    onFavoriteToggled: (LiveChannel) -> Unit,
) {
    val initialRestoreId = remember { restoreChannelId }
    LaunchedEffect(Unit) {
        initialRestoreId?.let { id ->
            val index = channels.indexOfFirst { it.streamId == id }
            if (index >= 0 && gridState.layoutInfo.visibleItemsInfo.none { it.key == id }) {
                gridState.scrollToItem(index)
            }
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 168.dp),
        state = gridState,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(channels, key = { it.streamId }) { channel ->
            val requester = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                if (initialRestoreId == channel.streamId) {
                    repeat(4) {
                        withFrameNanos { }
                        if (runCatching { requester.requestFocus() }.getOrDefault(false)) {
                            onFocusRestored()
                            return@LaunchedEffect
                        }
                    }
                }
            }
            ChannelCard(
                channel = channel,
                isFavorite = channel.streamId in favoriteChannelIds,
                modifier = Modifier.focusRequester(requester).onFocusChanged {
                    if (it.hasFocus) onChannelFocused(channel.streamId)
                },
                onChannelSelected = onChannelSelected,
                onFavoriteToggled = onFavoriteToggled,
            )
        }
    }
}

@Composable
private fun ChannelCard(
    channel: LiveChannel,
    modifier: Modifier = Modifier,
    isFavorite: Boolean,
    onChannelSelected: (LiveChannel) -> Unit,
    onFavoriteToggled: (LiveChannel) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(14.dp)
    val background = if (focused) {
        Brush.linearGradient(listOf(SurfaceHighest, Color(0xFF173A52)))
    } else {
        Brush.linearGradient(listOf(SurfaceHigh, Color(0xFF17202D)))
    }

    Column(
        modifier = modifier
            .height(132.dp)
            .clip(shape)
            .background(background)
            .border(
                BorderStroke(if (focused) 2.dp else 1.dp, if (focused) ElectricCyan else OutlineGhost),
                shape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = { onChannelSelected(channel) },
            )
            .focusable(interactionSource = interactionSource)
            .padding(0.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp),
        ) {
            ChannelLogo(
                name = channel.name,
                imageUrl = channel.streamIcon,
                modifier = Modifier
                    .width(190.dp)
                    .height(78.dp),
                cornerRadius = 12.dp,
                contentPadding = 0.dp,
                framed = false,
                fallbackStyle = MaterialTheme.typography.displayLarge,
            )
            FavoriteButton(
                isFavorite = isFavorite,
                onClick = { onFavoriteToggled(channel) },
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(Color.Black.copy(alpha = 0.28f))
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = catalogDisplayTitle(channel.name),
                color = TextPrimary,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FavoriteButton(
    isFavorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(12.dp)
    val backgroundColor = when {
        focused -> ElectricCyan
        isFavorite -> ElectricCyan.copy(alpha = 0.24f)
        else -> Color.Black.copy(alpha = 0.38f)
    }
    val contentColor = if (focused) Color.Black else ElectricCyan

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(34.dp)
            .clip(shape)
            .background(backgroundColor)
            .border(BorderStroke(if (focused) 2.dp else 1.dp, ElectricCyan.copy(alpha = 0.52f)), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .focusable(interactionSource = interactionSource)
            .semantics {
                contentDescription = if (isFavorite) "Retirer des favoris" else "Ajouter aux favoris"
            },
    ) {
        Icon(
            imageVector = Icons.Rounded.Star,
            contentDescription = null,
            tint = if (isFavorite || focused) contentColor else TextSecondary,
            modifier = Modifier.size(21.dp),
        )
    }
}

@Composable
private fun BlockingMessage(
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    isLoading: Boolean = false,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp))
            .background(SurfaceLow.copy(alpha = 0.74f))
            .border(BorderStroke(1.dp, OutlineGhost), RoundedCornerShape(22.dp))
            .padding(24.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (isLoading) {
                CircularProgressIndicator(color = ElectricCyan, strokeWidth = 3.dp, modifier = Modifier.size(30.dp))
                Spacer(Modifier.height(16.dp))
            }
            Text(
                text = title,
                color = TextPrimary,
                style = MaterialTheme.typography.headlineLarge,
                maxLines = 1,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = message,
                color = TextSecondary,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (actionLabel != null) {
                Spacer(Modifier.height(18.dp))
                TvActionButton(actionLabel, onAction)
            }
        }
    }
}

private fun liveEmptyTitle(state: LiveUiState): String = when {
    state.searchQuery.isNotBlank() -> "Aucun résultat"
    state.selectedMenuItemId == CatalogMenuIds.FAVORITES -> "Aucun favori"
    else -> "Aucune chaîne"
}

private fun liveEmptyMessage(state: LiveUiState): String = when {
    state.searchQuery.isNotBlank() && state.selectedMenuItemId != CatalogMenuIds.ALL ->
        "Aucun résultat dans cette sélection. Choisis « Toutes les chaînes » pour élargir la recherche."
    state.searchQuery.isNotBlank() -> "Aucune chaîne ne correspond à ta recherche dans le catalogue."
    state.selectedMenuItemId == CatalogMenuIds.FAVORITES -> "Ajoute des chaînes avec l'étoile pour les retrouver ici."
    else -> "Rafraîchis le catalogue Xtream ou choisis une autre catégorie."
}
