package com.popcorn.live.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

@Composable
internal fun CatalogSearchButton(
    title: String,
    searchQuery: String,
    suggestions: List<String>,
    scopeLabel: String,
    onSearchChanged: (String) -> Unit,
    onSearchEverywhere: (() -> Unit)?,
    requestFocusOnOpen: Boolean,
) {
    val route = LocalCatalogSearch.current
    if (route != null) {
        LaunchedEffect(route.focus, requestFocusOnOpen) {
            if (requestFocusOnOpen) {
                withFrameNanos { }
                route.focus.requestFocus()
            }
        }
        return
    }
    val searchFocus = remember { FocusRequester() }
    var showKeyboard by remember { mutableStateOf(false) }
    var restoreFocus by remember { mutableStateOf(false) }
    LaunchedEffect(showKeyboard) {
        if (!showKeyboard && (restoreFocus || requestFocusOnOpen)) {
            withFrameNanos { }
            searchFocus.requestFocus()
            restoreFocus = false
        }
    }
    CatalogIconButton(
        icon = Icons.Rounded.Search,
        description = title,
        onClick = {
            showKeyboard = true
            restoreFocus = true
        },
        modifier = Modifier.focusRequester(searchFocus),
    )
    if (showKeyboard) {
        CatalogSearchDialog(
            title = title,
            initialQuery = searchQuery,
            scopeLabel = scopeLabel,
            suggestions = suggestions,
            onSearchChanged = onSearchChanged,
            onSearchEverywhere = onSearchEverywhere,
            onClose = { showKeyboard = false },
        )
    }
}

@Composable
private fun CatalogSearchDialog(
    title: String,
    initialQuery: String,
    scopeLabel: String,
    suggestions: List<String>,
    onSearchChanged: (String) -> Unit,
    onSearchEverywhere: (() -> Unit)?,
    onClose: () -> Unit,
) {
    var query by remember { mutableStateOf(initialQuery) }
    val firstKey = remember { FocusRequester() }
    val changeQuery: (String) -> Unit = {
        query = it
        onSearchChanged(it)
    }
    val eraseLastCharacter: () -> Unit = {
        if (query.isNotEmpty()) changeQuery(query.substring(0, query.offsetByCodePoints(query.length, -1)))
    }
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
    ) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            firstKey.requestFocus()
        }
        Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.widthIn(max = 880.dp)
                    .fillMaxWidth()
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        if (event.key == Key.Backspace) {
                            eraseLastCharacter()
                            return@onPreviewKeyEvent true
                        }
                        val codePoint = event.nativeKeyEvent.unicodeChar
                        if (codePoint <= 0 || !Character.isValidCodePoint(codePoint) || Character.isISOControl(codePoint)) {
                            return@onPreviewKeyEvent false
                        }
                        changeQuery(query + String(Character.toChars(codePoint)))
                        true
                    }
                    .background(SurfaceLow, RoundedCornerShape(20.dp))
                    .border(1.dp, OutlineGhost, RoundedCornerShape(20.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(title, color = TextPrimary, style = MaterialTheme.typography.headlineLarge)
                    Text(scopeLabel, color = TextSecondary, style = MaterialTheme.typography.labelLarge)
                }
                Text(
                    text = query.ifEmpty { "Saisir une recherche" },
                    color = if (query.isEmpty()) TextSecondary else TextPrimary,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                        .background(SurfaceHigh, RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1.25f),
                    ) {
                        for (row in SEARCH_KEYBOARD_ROWS) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (character in row) {
                                    val keyModifier = Modifier.weight(1f)
                                    TvActionButton(
                                        label = character.toString(),
                                        onClick = { changeQuery(query + character) },
                                        modifier = if (character == 'A') keyModifier.focusRequester(firstKey) else keyModifier,
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TvActionButton("Espace", { changeQuery("$query ") }, Modifier.weight(1f))
                            TvActionButton("⌫", eraseLastCharacter, description = "Effacer le dernier caractère")
                            TvActionButton("Tout effacer", { changeQuery("") })
                        }
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f).height(250.dp),
                    ) {
                        TvActionButton("Voir les résultats", onClose, Modifier.fillMaxWidth(), primary = true)
                        if (onSearchEverywhere != null && query.isNotBlank()) {
                            TvActionButton("Chercher partout", {
                                onSearchEverywhere()
                                onClose()
                            }, Modifier.fillMaxWidth())
                        }
                        if (query.isNotBlank() && suggestions.isNotEmpty()) {
                            Text(
                                "Suggestions",
                                color = TextSecondary,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(start = 2.dp, top = 4.dp),
                            )
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                items(suggestions.take(6), key = { it }) { suggestion ->
                                    TvActionButton(suggestion, {
                                        changeQuery(suggestion)
                                        onClose()
                                    }, Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val SEARCH_KEYBOARD_ROWS = listOf("ABCDEFGH", "IJKLMNOP", "QRSTUVWX", "YZ012345", "6789-+'&")
