package com.popcorn.live.ui.components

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.popcorn.live.ui.navigation.catalogMenuLabel
import com.popcorn.live.ui.theme.CyanDeep
import com.popcorn.live.ui.theme.ElectricCyan
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

@Composable
fun CatalogSidebar(
    section: AppSection,
    menuItems: List<CatalogMenuItem>,
    selectedMenuItemId: String,
    selectedSection: AppSection,
    onSectionSelected: (AppSection) -> Unit,
    onMenuItemSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    menuListState: LazyListState = rememberLazyListState(),
) {
    val libraryItems = remember(menuItems) { menuItems.filter { it.type != CatalogMenuItemType.Category } }
    val categories = remember(menuItems) { menuItems.filter { it.type == CatalogMenuItemType.Category } }

    Column(
        modifier = modifier
            .width(208.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(20.dp))
            .background(SurfaceLow.copy(alpha = 0.86f))
            .semantics { contentDescription = "Navigation ${section.title}" }
            .padding(12.dp),
    ) {
        Text(
            text = "POPCORN",
            color = TextPrimary,
            fontSize = 23.sp,
            letterSpacing = 1.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            modifier = Modifier.padding(start = 7.dp, top = 4.dp, bottom = 16.dp),
        )
        SectionSelector(selectedSection = selectedSection, onSectionSelected = onSectionSelected)
        Spacer(Modifier.height(16.dp))
        libraryItems.forEach { item ->
            CatalogSidebarItem(
                label = CatalogMenuLabel(item.title),
                selected = item.id == selectedMenuItemId,
                icon = when (item.type) {
                    CatalogMenuItemType.Favorites -> Icons.Rounded.Star
                    CatalogMenuItemType.Resume -> Icons.Rounded.PlayArrow
                    else -> Icons.Rounded.Menu
                },
                onClick = { onMenuItemSelected(item.id) },
            )
            Spacer(Modifier.height(4.dp))
        }
        Spacer(Modifier.height(13.dp))
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        ) {
            Text("CATÉGORIES", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            if (categories.isNotEmpty()) {
                Text("${categories.size}", color = TextSecondary, fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (categories.isEmpty()) {
            Text(
                text = "Chargement des catégories…",
                color = TextSecondary,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(8.dp),
            )
        } else {
            LazyColumn(
                state = menuListState,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(categories, key = { it.id }) { item ->
                    CatalogSidebarItem(
                        label = remember(item.title) { catalogMenuLabel(item.title) },
                        selected = item.id == selectedMenuItemId,
                        onClick = { onMenuItemSelected(item.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CatalogSidebarItem(
    label: CatalogMenuLabel,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(12.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clip(shape)
            .background(when { focused -> SurfaceHighest; selected -> ElectricCyan.copy(alpha = 0.10f); else -> Color.Transparent })
            .border(BorderStroke(2.dp, if (focused) ElectricCyan else Color.Transparent), shape)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .focusable(interactionSource = interactionSource)
            .semantics { this.selected = selected }
            .padding(horizontal = 9.dp, vertical = 8.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (selected || focused) ElectricCyan else TextSecondary, modifier = Modifier.size(18.dp))
        } else {
            Box(Modifier.width(3.dp).height(18.dp).clip(RoundedCornerShape(2.dp)).background(if (selected) ElectricCyan else Color.Transparent))
        }
        Text(
            text = label.title,
            color = if (focused || selected) TextPrimary else TextSecondary,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        label.qualifier?.let { qualifier ->
            Text(qualifier, color = TextSecondary, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 43.dp))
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
    resultCount: Int,
    isRefreshing: Boolean,
    refreshError: String?,
    hasCachedCatalog: Boolean,
    onSearchChanged: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    requestSearchFocusOnOpen: Boolean = true,
    isApproximateSearch: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = TextPrimary, fontSize = 29.sp, lineHeight = 36.sp, fontWeight = FontWeight.Black, maxLines = 1)
                val status = when {
                    isRefreshing -> "Mise à jour du catalogue…"
                    refreshError != null && hasCachedCatalog -> "Connexion indisponible · catalogue conservé"
                    refreshError != null -> "Impossible de charger le catalogue"
                    !hasCachedCatalog -> "Chargement du catalogue…"
                    else -> null
                }
                status?.let {
                    Text(it, color = TextSecondary, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            actions()
            CatalogRefreshButton(isRefreshing = isRefreshing, onRefresh = onRefresh)
        }
        Spacer(Modifier.height(10.dp))
        CatalogSearchField(
            searchQuery = searchQuery,
            placeholder = searchPlaceholder,
            suggestions = searchSuggestions,
            scopeLabel = searchScope,
            resultCount = resultCount,
            onSearchChanged = onSearchChanged,
            requestFocusOnOpen = requestSearchFocusOnOpen,
            isApproximateSearch = isApproximateSearch,
        )
    }
}

@Composable
private fun CatalogRefreshButton(isRefreshing: Boolean, onRefresh: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(14.dp)
    val contentColor = if (focused) Color.Black else TextSecondary
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(42.dp)
            .clip(shape)
            .background(if (focused) Brush.linearGradient(listOf(ElectricCyan, CyanDeep)) else Brush.linearGradient(listOf(SurfaceHigh, SurfaceHigh)))
            .border(BorderStroke(2.dp, if (focused) ElectricCyan else Color.Transparent), shape)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = { if (!isRefreshing) onRefresh() })
            .focusable(interactionSource = interactionSource)
            .semantics { contentDescription = if (isRefreshing) "Actualisation en cours" else "Actualiser le catalogue" },
    ) {
        if (isRefreshing) CircularProgressIndicator(color = contentColor, strokeWidth = 2.dp, modifier = Modifier.size(19.dp))
        else Icon(Icons.Rounded.Refresh, contentDescription = null, tint = contentColor, modifier = Modifier.size(22.dp))
    }
}
