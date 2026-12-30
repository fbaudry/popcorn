package com.popcorn.live.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.dp
import com.popcorn.live.catalog.MediaItem

internal fun posterGap(count: Int) = if (count == 3) 17.41.dp else HomeGap

// Use the very same lists as the D-pad grid, including after a failed cover
// has been replaced. One- and two-poster decks keep their own labels.
internal fun gallerySelection(
    target: HomeTarget,
    discovery: List<HomeCard.Title>?,
    cinema: List<HomeCard.Title>,
): HomeCard.Title? = when (target.column) {
    0 -> discovery?.takeIf { it.size >= 3 }?.getOrNull(discoveryTargets.indexOf(target))
    2 -> cinema.takeIf { it.size >= 3 }?.getOrNull(posters.indexOf(target))
    else -> null
}

/** Both poster columns use the focus grid as the source of their layout. */
@Composable
internal fun ColumnScope.PosterDeck(
    cards: List<HomeCard.Title>,
    rows: List<List<HomeTarget>>,
    target: TargetModifier,
    images: HomeImages,
    onDetails: (MediaItem) -> Unit,
    onOpinion: ((MediaItem) -> Unit)? = null,
    onBrowse: () -> Unit,
) {
    if (cards.isEmpty()) {
        HomeButton(
            target(rows.first().first()).weight(1f).fillMaxWidth(), onBrowse, zoom = 1.026f, pivot = BottomCenter,
        ) { drift ->
            Artwork(null, drift = drift, images = images)
            Copy("Explorer les rangées  ↓", 24, Modifier.align(Alignment.BottomStart).padding(14.dp))
        }
        return
    }
    rows.forEachIndexed { y, cells ->
        Row(
            Modifier.fillMaxWidth().weight(if (cards.size == 3 && y == 0) 1.28f else 1f),
            horizontalArrangement = Arrangement.spacedBy(posterGap(cards.size)),
        ) {
            cells.forEachIndexed { x, cell ->
                val card = cards[if (y == 0) x else rows.first().size + x]
                HomePoster(
                    card, target(cell).weight(1f).fillMaxHeight(), cells.size == 1, images = images,
                    fullHeight = rows.size == 1,
                    pivot = when {
                        y == 0 && cells.size == 2 -> TransformOrigin(.5f, 0f)
                        y != rows.lastIndex -> TransformOrigin.Center
                        cards.size == 3 -> TransformOrigin(x.toFloat(), 1f)
                        else -> BottomCenter
                    },
                    onLongClick = onOpinion?.let { giveOpinion -> { giveOpinion(card.item) } },
                ) { onDetails(card.item) }
            }
        }
    }
}
