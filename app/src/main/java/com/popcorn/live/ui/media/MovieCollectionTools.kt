package com.popcorn.live.ui.media

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.popcorn.live.ui.home.Copy
import com.popcorn.live.ui.home.Gold
import com.popcorn.live.ui.home.Honey
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.TextPrimary

@Composable
internal fun MovieCollectionTools(
    state: MediaUiState,
    series: Boolean,
    resume: Boolean,
    canBrowse: Boolean,
    open: (MovieFilterPage) -> Unit,
    choose: (String) -> Unit,
    onSectionSelected: (AppSection) -> Unit,
    onTargetChanged: (FocusRequester) -> Unit,
    modifier: Modifier,
) {
    val options = state.browseOptions
    val hasList = state.selectedMenuItemId == CatalogMenuIds.FAVORITES
    val count = options.filterCount + if (state.selectedLanguage == null) 0 else 1
    val other = if (series) AppSection.Movies else AppSection.Series
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (canBrowse && !resume) {
            val sorted = options.order != MediaBrowseOrder.Provider
            CollectionTool(if (sorted) options.order.label else "Trier", onTargetChanged, sorted, true) {
                open(MovieFilterPage.Order)
            }
            if (state.browseFacets?.letterPositions?.isNotEmpty() == true) {
                CollectionTool("Aller à…", onTargetChanged, expands = true) { open(MovieFilterPage.Letter) }
            }
        }
        CollectionTool(if (count > 0) "Filtres · $count" else "Filtres", onTargetChanged, count > 0, true) {
            open(MovieFilterPage.Main)
        }
        if (options.maximumMinutes != null && !resume) {
            CollectionTool("≤ ${options.maximumMinutes} min", onTargetChanged, true, true) { open(MovieFilterPage.Time) }
        }
        if (state.categories.isNotEmpty()) {
            CollectionTool("Catégories", onTargetChanged, state.selectedCategoryId != null && !resume, true) {
                open(MovieFilterPage.Categories)
            }
        }
        if (state.languageChoices.isNotEmpty()) {
            CollectionTool(state.selectedLanguage?.let(::mediaLanguageLabel) ?: "Langue", onTargetChanged,
                state.selectedLanguage != null, true) { open(MovieFilterPage.Languages) }
        }
        if (resume || hasList) {
            CollectionTool(if (series) "Toutes les séries" else "Tous les films", onTargetChanged) { choose(CatalogMenuIds.ALL) }
        }
        if (!hasList || resume) {
            CollectionTool("Ma liste", onTargetChanged) { choose(CatalogMenuIds.FAVORITES) }
        }
        if (state.resumeItems.isNotEmpty() && !resume) {
            CollectionTool("À reprendre", onTargetChanged) { choose(CatalogMenuIds.RESUME) }
        }
        CollectionTool(other.title, onTargetChanged) { onSectionSelected(other) }
        CollectionTool("Rubriques", onTargetChanged, expands = true) { open(MovieFilterPage.Sections) }
    }
}

@Composable
private fun CollectionTool(
    label: String,
    onTargetChanged: (FocusRequester) -> Unit,
    active: Boolean = false,
    expands: Boolean = false,
    action: () -> Unit,
) {
    val target = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val color = when {
        focused -> FocusText
        active -> Honey
        else -> TextPrimary
    }
    Row(
        Modifier.height(41.dp).focusRequester(target)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onTargetChanged(target)
            }
            .semantics { selected = active }
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = action)
            .then(if (focused) Modifier.background(Gold) else Modifier.background(Color.White.copy(.06f))
                .border(1.dp, if (active) Honey else Color.White.copy(.21f)))
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Copy(label, 17, Modifier.widthIn(max = 200.dp), color)
        if (expands) Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(19.dp), tint = color)
    }
}
