package com.popcorn.live.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.CatalogMenuItem
import com.popcorn.live.ui.navigation.CatalogMenuItemType
import com.popcorn.live.ui.navigation.CatalogMenuLabel
import com.popcorn.live.ui.navigation.SectionSelector
import com.popcorn.live.ui.navigation.catalogCategoryEmoji
import com.popcorn.live.ui.navigation.catalogMenuLabel
import com.popcorn.live.ui.profile.LocalCatalogProfile
import com.popcorn.live.ui.profile.profileAvatar
import com.popcorn.live.ui.profile.profileLabel
import com.popcorn.live.ui.theme.FocusSurface
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import java.text.NumberFormat
import java.util.Locale

private val CollapsedSidebarWidth = 46.dp
private val ExpandedSidebarWidth = 206.dp
private val SidebarHeadingHeight = 28.dp

@Composable
fun CatalogTopBar(
    selectedSection: AppSection,
    onSectionSelected: (AppSection) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val profile = LocalCatalogProfile.current
    val search = LocalCatalogSearch.current
    Row(
        modifier = Modifier.fillMaxWidth().height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PopcornBrand(Modifier.weight(1f).height(44.dp))
        SectionSelector(selectedSection, onSectionSelected)
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (search != null) {
                LaunchedEffect(search.restoreFocus) {
                    if (search.restoreFocus) {
                        search.focus.requestFocus()
                        search.onFocusRestored()
                    }
                }
                CatalogIconButton(
                    icon = Icons.Rounded.Search,
                    description = "Rechercher",
                    onClick = search.open,
                    modifier = Modifier.focusRequester(search.focus),
                )
            }
            CatalogIconButton(Icons.Rounded.Settings, "Paramètres", onOpenSettings)
            if (profile != null) {
                val viewer = profile.profile
                if (viewer == null) {
                    TvActionButton(
                        label = "Profils",
                        onClick = profile.open,
                        modifier = Modifier.focusRequester(profile.focus),
                        textStyle = MaterialTheme.typography.labelLarge,
                    )
                } else {
                    var focused by remember { mutableStateOf(false) }
                    val shape = RoundedCornerShape(8.dp)
                    val label = profileLabel(viewer)
                    Row(
                        modifier = Modifier
                            .focusRequester(profile.focus)
                            .onFocusChanged { focused = it.hasFocus }
                            .heightIn(min = 40.dp)
                            .background(if (focused) SurfaceHighest else Color.Transparent, shape)
                            .border(1.5.dp, if (focused) FocusSurface else OutlineGhost, shape)
                            .clickable(role = Role.Button, onClickLabel = "Changer de profil", onClick = profile.open)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            painterResource(profileAvatar(viewer)),
                            contentDescription = null,
                            modifier = Modifier.size(26.dp).clip(RoundedCornerShape(4.dp)),
                        )
                        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
internal fun CatalogBody(
    modifier: Modifier,
    sidebar: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    Layout(
        modifier = modifier.fillMaxWidth().clipToBounds(),
        content = {
            Box { sidebar() }
            Box { content() }
        },
    ) { (rail, catalog), constraints ->
        val gap = 12.dp.roundToPx()
        val width = constraints.maxWidth
        val railPlaceable = rail.measure(constraints.copy(minWidth = 0))
        // The catalog uses the viewport width available with the rail collapsed.
        val catalogWidth = (width - CollapsedSidebarWidth.roundToPx() - gap).coerceAtLeast(0)
        val catalogPlaceable = catalog.measure(constraints.copy(minWidth = catalogWidth, maxWidth = catalogWidth))

        layout(width, maxOf(railPlaceable.height, catalogPlaceable.height)) {
            railPlaceable.placeRelative(0, 0)
            catalogPlaceable.placeRelative(railPlaceable.width + gap, 0)
        }
    }
}

@Composable
internal fun CatalogSidebar(
    section: AppSection,
    menuItems: List<CatalogMenuItem>,
    selectedMenuItemId: String,
    onMenuItemSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    menuListState: LazyListState = rememberLazyListState(),
    selectedItemFocusRequester: FocusRequester? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val panelWidth by animateDpAsState(
        targetValue = if (expanded) ExpandedSidebarWidth else CollapsedSidebarWidth,
        animationSpec = tween(durationMillis = 180),
        label = "Catalog sidebar width",
    )
    val showLabels = expanded && panelWidth >= ExpandedSidebarWidth - 8.dp
    val allChannels = if (section == AppSection.Live) menuItems.find { it.type == CatalogMenuItemType.All } else null
    val (categories, libraryItems) = remember(menuItems, allChannels) {
        menuItems.filterNot { it == allChannels }.partition { it.type == CatalogMenuItemType.Category }
    }
    val providerGroupStart = remember(section, categories) {
        if (section == AppSection.Live && categories.any { it.categoryId == null }) {
            categories.firstOrNull { it.categoryId != null }?.id
        } else {
            null
        }
    }
    val selectedCategoryIndex = remember(categories, selectedMenuItemId) {
        categories.indexOfFirst { it.id == selectedMenuItemId }
    }
    val selectedCategoryHeadingSize = if (selectedMenuItemId == providerGroupStart) {
        with(LocalDensity.current) { SidebarHeadingHeight.roundToPx() }
    } else {
        0
    }
    KeepSelectedCatalogCategoryVisible(
        listState = menuListState,
        selectedId = selectedMenuItemId,
        selectedIndex = selectedCategoryIndex,
        railHasFocus = expanded,
        leadingContentSize = selectedCategoryHeadingSize,
    )
    fun itemFocusModifier(item: CatalogMenuItem): Modifier =
        if (item.id == selectedMenuItemId && selectedItemFocusRequester != null) {
            Modifier.focusRequester(selectedItemFocusRequester)
        } else {
            Modifier
        }

    Column(
        modifier = modifier
            .width(panelWidth)
            .fillMaxHeight()
            .onFocusChanged { expanded = it.hasFocus }
            .focusGroup()
            .semantics { contentDescription = "Catégories ${section.title}" }
            .padding(4.dp),
    ) {
        libraryItems.forEach { item ->
            CatalogSidebarItem(
                label = CatalogMenuLabel(item.title),
                selected = item.id == selectedMenuItemId,
                showLabel = showLabels,
                modifier = itemFocusModifier(item),
                icon = when (item.type) {
                    CatalogMenuItemType.Favorites -> Icons.Rounded.Star
                    CatalogMenuItemType.Resume -> Icons.Rounded.PlayArrow
                    else -> Icons.Rounded.Menu
                },
                onClick = { onMenuItemSelected(item.id) },
            )
        }
        if (categories.isEmpty()) {
            Spacer(Modifier.weight(1f))
        } else {
            CatalogSidebarHeading("Catégories", showLabels)
            LazyColumn(
                state = menuListState,
                contentPadding = PaddingValues(bottom = 4.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(categories, key = { it.id }) { item ->
                    val label = remember(item.title) { catalogMenuLabel(item.title) }
                    Column {
                        if (item.id == providerGroupStart) {
                            CatalogSidebarHeading("Catégories du bouquet", showLabels)
                        }
                        CatalogSidebarItem(
                            label = label,
                            emoji = remember(label.title) { catalogCategoryEmoji(label.title) },
                            selected = item.id == selectedMenuItemId,
                            showLabel = showLabels,
                            modifier = itemFocusModifier(item),
                            onClick = { onMenuItemSelected(item.id) },
                        )
                    }
                }
            }
        }
        if (allChannels != null) {
            CatalogSidebarItem(
                label = CatalogMenuLabel(allChannels.title),
                selected = allChannels.id == selectedMenuItemId,
                showLabel = showLabels,
                modifier = itemFocusModifier(allChannels),
                icon = Icons.Rounded.Menu,
                onClick = { onMenuItemSelected(allChannels.id) },
            )
        }
    }
}

@Composable
private fun CatalogSidebarHeading(title: String, showLabel: Boolean) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier.fillMaxWidth().height(SidebarHeadingHeight).padding(start = 9.dp),
    ) {
        if (showLabel) {
            Text(title, color = TextSecondary, style = MaterialTheme.typography.titleSmall, fontSize = 15.sp, maxLines = 1)
        } else {
            Box(Modifier.width(18.dp).height(1.dp).background(OutlineGhost))
        }
    }
}

@Composable
private fun CatalogSidebarItem(
    label: CatalogMenuLabel,
    selected: Boolean,
    showLabel: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    emoji: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(9.dp)
    val contentColor = if (focused || selected) TextPrimary else TextSecondary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .background(when {
                focused -> SurfaceHighest
                selected -> SurfaceHighest.copy(alpha = 0.64f)
                else -> Color.Transparent
            }, shape)
            .border(1.5.dp, if (focused) FocusSurface else Color.Transparent, shape)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .focusable(interactionSource = interactionSource)
            .semantics {
                this.selected = selected
                if (!showLabel) contentDescription = label.scopeTitle
            }
            .padding(horizontal = 9.dp, vertical = 6.dp),
    ) {
        Box(Modifier.width(20.dp), contentAlignment = Alignment.Center) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
            } else if (emoji != null) {
                Text(emoji, fontSize = 16.sp, modifier = Modifier.clearAndSetSemantics { })
            }
        }
        if (showLabel) {
            Text(
                text = label.title,
                color = contentColor,
                style = MaterialTheme.typography.bodyLarge,
                fontSize = 16.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            label.qualifier?.let { qualifier ->
                Text(
                    qualifier,
                    color = contentColor.copy(alpha = 0.84f),
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 50.dp),
                )
            }
        }
    }
}

@Composable
fun CatalogHeader(
    title: String,
    searchPlaceholder: String,
    searchQuery: String,
    searchSuggestions: List<String>,
    searchScope: String,
    resultCount: Int?,
    isRefreshing: Boolean,
    refreshError: String?,
    hasCachedCatalog: Boolean,
    onSearchChanged: (String) -> Unit,
    onRefresh: () -> Unit,
    onSearchEverywhere: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    requestSearchFocusOnOpen: Boolean = true,
    isApproximateSearch: Boolean = false,
    catalogReadFailed: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val formattedResultCount = remember(resultCount) {
        resultCount?.let { NumberFormat.getIntegerInstance(Locale.FRANCE).format(it) }
    }
    val resultLabel = when {
        resultCount == 1 && isApproximateSearch -> "résultat proche"
        resultCount == 1 -> "résultat"
        isApproximateSearch -> "résultats proches"
        else -> "résultats"
    }
    val scopeText = buildString {
        append(searchScope)
        if (hasCachedCatalog && formattedResultCount != null) append(" · $formattedResultCount $resultLabel")
        if (searchQuery.isNotBlank()) append(" · « $searchQuery »")
    }
    Column(modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = TextPrimary, style = MaterialTheme.typography.displaySmall, maxLines = 1)
                val status = when {
                    isRefreshing && hasCachedCatalog -> "Mise à jour du catalogue…"
                    catalogReadFailed -> "Lecture du catalogue interrompue · actualise pour réessayer"
                    refreshError != null && hasCachedCatalog -> "Connexion indisponible · catalogue conservé"
                    else -> null
                }
                status?.let {
                    Text(it, color = TextSecondary, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            actions()
            CatalogSearchButton(
                title = searchPlaceholder,
                searchQuery = searchQuery,
                suggestions = searchSuggestions,
                scopeLabel = searchScope,
                onSearchChanged = onSearchChanged,
                onSearchEverywhere = onSearchEverywhere,
                requestFocusOnOpen = requestSearchFocusOnOpen,
            )
            CatalogIconButton(
                icon = Icons.Rounded.Refresh,
                description = if (isRefreshing) "Actualisation en cours" else "Actualiser le catalogue",
                onClick = onRefresh,
                isLoading = isRefreshing,
            )
        }
        Text(
            text = scopeText,
            color = TextSecondary,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
internal fun CatalogIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val contentColor = if (focused) TextPrimary else TextSecondary
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(40.dp)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = { if (!isLoading) onClick() })
            .focusable(interactionSource = interactionSource)
            .semantics { contentDescription = description }
            .padding(3.dp)
            .background(if (focused) SurfaceHighest else Color.Transparent, CircleShape)
            .border(1.5.dp, if (focused) FocusSurface else Color.Transparent, CircleShape),
    ) {
        if (isLoading) CircularProgressIndicator(color = contentColor, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        else Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(20.dp))
    }
}
