package com.popcorn.live.ui.media

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.popcorn.live.R
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.CatalogMenuItem
import com.popcorn.live.ui.navigation.catalogMenuLabel
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

@Composable
internal fun MediaCategories(
    entries: List<CatalogMenuItem>,
    active: String,
    tab: FocusRequester,
    entering: Boolean,
    onEntered: () -> Unit,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val index = entries.indexOfFirst { it.id == active }.coerceAtLeast(0)
    val list = rememberLazyListState(index)
    val target = remember { FocusRequester() }
    LaunchedEffect(entering, index, entries.size) {
        if (!entering || entries.isEmpty()) return@LaunchedEffect
        if (list.layoutInfo.visibleItemsInfo.none { it.index == index }) list.scrollToItem(index)
        withFrameNanos { }
        target.requestFocus()
        onEntered()
    }
    Column(modifier) {
        Box(Modifier.height(40.dp), contentAlignment = Alignment.CenterStart) {
            Text("Catégories", color = TextPrimary, style = MaterialTheme.typography.headlineLarge)
        }
        Spacer(Modifier.height(9.dp))
        LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(entries.size, key = { entries[it].id }) { i ->
                val item = entries[i]
                val checked = item.id == active
                var focused by remember { mutableStateOf(false) }
                if (i == 2) {
                    Spacer(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(.14f)))
                }
                val ink = when {
                    focused -> FocusText
                    checked -> CinemaFocus
                    else -> TextSecondary
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 45.dp)
                        .then(if (i == index) Modifier.focusRequester(target) else Modifier)
                        .focusProperties {
                            left = FocusRequester.Cancel
                            if (i == 0) up = tab
                            if (i == entries.lastIndex) down = FocusRequester.Cancel
                        }
                        .onFocusChanged { focused = it.isFocused }
                        .onPreviewKeyEvent {
                            if (it.key != Key.DirectionRight || it.type != KeyEventType.KeyDown) false
                            else {
                                onSelected(item.id)
                                true
                            }
                        }
                        .clickable(interactionSource = null, indication = null, role = Role.Tab) { onSelected(item.id) }
                        .semantics { selected = checked }
                        .background(when {
                            focused -> CinemaFocus
                            checked -> Color.White.copy(.10f)
                            else -> Color.Transparent
                        }, RoundedCornerShape(12.dp))
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    if (item.id == CatalogMenuIds.ALL) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            repeat(2) {
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    repeat(2) { Box(Modifier.size(7.dp).background(ink, RoundedCornerShape(1.dp))) }
                                }
                            }
                        }
                    } else if (item.id == CatalogMenuIds.FAVORITES) {
                        Icon(painterResource(R.drawable.ic_list), null, Modifier.size(19.dp), tint = ink)
                    }
                    val label = remember(item) { catalogMenuLabel(item.title).scopeTitle }
                    Text(
                        label, Modifier.weight(1f), color = ink, style = MaterialTheme.typography.titleLarge,
                        fontWeight = if (checked || focused) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (checked) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(19.dp), tint = ink)
                }
            }
        }
    }
}
