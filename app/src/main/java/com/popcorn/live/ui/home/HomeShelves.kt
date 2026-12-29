package com.popcorn.live.ui.home

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.ui.live.programmeTimeRange
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.TextSecondary

internal fun Modifier.onArrow(move: (Int, Int) -> Boolean) = onPreviewKeyEvent {
    if (it.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
    when (it.nativeKeyEvent.keyCode) {
        KeyEvent.KEYCODE_DPAD_DOWN -> move(0, 1)
        KeyEvent.KEYCODE_DPAD_UP -> move(0, -1)
        KeyEvent.KEYCODE_DPAD_LEFT -> move(-1, 0)
        KeyEvent.KEYCODE_DPAD_RIGHT -> move(1, 0)
        else -> false
    }
}

@Composable
internal fun ShelfPeek(
    guide: Boolean,
    shelves: List<HomeShelf>,
    channels: List<LiveChannel>,
    guides: Map<Int, LiveProgrammeGuide>,
    now: Long,
    modifier: Modifier,
) {
    val first = shelves.first()
    val caption = if (guide) "Grille des programmes" else first.title
    Column(modifier.clipToBounds().clearAndSetSemantics { }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Copy(caption, 21, Modifier.weight(1f, fill = false))
            Box(Modifier.weight(1f).height(1.dp).background(Color.White.copy(.24f)))
            Copy(if (guide) "↓  Voir le guide" else "↓  Explorer les ${shelves.size} rubriques", 17, color = Honey)
        }
        Box(Modifier.fillMaxSize()) {
            if (guide) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    channels.take(2).forEach { channel ->
                        val programme = guides[channel.streamId]?.now(now)
                        Row(
                            Modifier.fillMaxWidth().background(TileBase).padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Copy(catalogDisplayTitle(channel.name), 16, Modifier.fillMaxWidth(.19f))
                            if (programme != null) Copy(programmeTimeRange(programme), 15, color = TextSecondary)
                            Copy(programme?.title ?: "Programme indisponible", 16)
                        }
                    }
                    if (channels.isEmpty()) Copy("Voir les chaînes", 16)
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    first.cards.take(5).forEach { card ->
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            if (card.image != null) Artwork(card.image)
                            val door = card == HomeCard.Pairing || card is HomeCard.More
                            val background = if (door) Gold else Shade
                            Copy(card.title, 16, Modifier.fillMaxSize().background(background).padding(10.dp), if (door) FocusText else Color.White, 2)
                        }
                    }
                }
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE5050812)))))
        }
    }
}

@Composable
internal fun HomeShelves(
    shelves: List<HomeShelf>,
    visible: Boolean,
    row: Int,
    onRow: (Int) -> Unit,
    selected: String?,
    onSelect: (String) -> Unit,
    onBack: () -> Unit,
    onClick: (HomeCard) -> Unit,
) {
    val current = row.coerceIn(shelves.indices)
    val cards = shelves[current].cards
    var previousIndex by rememberSaveable { mutableIntStateOf(0) }
    val column = homeFocusIndex(cards, selected, previousIndex)
    Column(
        Modifier.fillMaxSize().onArrow { dx, dy ->
            if (dy < 0 && current == 0) {
                onBack()
            } else {
                val next = (current + dy).coerceIn(shelves.indices)
                val choices = shelves[next].cards
                onRow(next)
                onSelect(choices[(column + dx).coerceIn(choices.indices)].key)
            }
            true
        },
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Copy("↑  Accueil", 18, color = Honey)
            Copy("${current + 1} / ${shelves.size}", 17, color = TextSecondary)
        }
        for (index in current..minOf(current + 1, shelves.lastIndex)) key(index) {
            val shelf = shelves[index]
            Copy(shelf.title, 25)
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                // Request focus inside the subcomposition, once the row has attached its buttons.
                val focus = remember { FocusRequester() }
                val active = visible && index == current
                LaunchedEffect(active, column, cards[column].key) {
                    if (active) {
                        withFrameNanos { }
                        focus.requestFocus()
                    }
                }
                val tileWidth = maxWidth * .226f
                Row(
                    Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).padding(7.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    shelf.cards.forEachIndexed { x, card ->
                        val selectedTile = index == current && x == column
                        HomePoster(
                            card,
                            Modifier.width(tileWidth).fillMaxHeight()
                                .then(if (selectedTile) Modifier.focusRequester(focus) else Modifier)
                                .onFocusChanged {
                                    if (it.isFocused) {
                                        previousIndex = x
                                        onRow(index)
                                        onSelect(card.key)
                                    }
                                },
                            wide = true,
                        ) { onClick(card) }
                    }
                }
            }
        }
        if (current == shelves.lastIndex) Box(Modifier.weight(1f).fillMaxWidth())
    }
}
