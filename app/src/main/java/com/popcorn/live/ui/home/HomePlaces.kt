package com.popcorn.live.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue

internal const val SHELF_CAPACITY = 4

internal data class ShelfPosition(val key: String, val column: Int, val left: Int)

/** One instance per section. The stable shelf ID survives insertion of a new resume or sport row. */
internal class HomePlaces {
    private var selected by mutableStateOf("")
    private val saved = mutableStateMapOf<String, ShelfPosition>()

    fun row(shelves: List<HomeShelf>) = shelves.indexOfFirst { it.id == selected }.coerceAtLeast(0)

    fun position(shelf: HomeShelf): ShelfPosition {
        val old = saved[shelf.id]
        val column = homeFocusIndex(shelf.cards, old?.key, old?.column ?: 0)
        return resolve(shelf, column, old?.left ?: 0)
    }

    fun reset() {
        selected = ""
        saved.clear()
    }

    fun selectDuoResult() {
        selected = "duo"
        // A new intersection can reorder titles. Always go to its first recommendation.
        saved[selected] = ShelfPosition("", 1, 0)
    }

    fun select(shelf: HomeShelf, column: Int) {
        selected = shelf.id
        saved[shelf.id] = resolve(shelf, column, saved[shelf.id]?.left ?: 0)
    }

    private fun resolve(shelf: HomeShelf, column: Int, oldLeft: Int): ShelfPosition {
        val x = column.coerceIn(shelf.cards.indices)
        val left = oldLeft.coerceIn(x - SHELF_CAPACITY + 1, x)
            .coerceIn(0, (shelf.cards.size - SHELF_CAPACITY).coerceAtLeast(0))
        return ShelfPosition(shelf.cards[x].key, x, left)
    }

    companion object {
        val Saver = listSaver<HomePlaces, Any>(
            save = { places ->
                buildList {
                    add(places.selected)
                    places.saved.forEach { (id, position) ->
                        add(id)
                        add(position.key)
                        add(position.column)
                        add(position.left)
                    }
                }
            },
            restore = { values ->
                HomePlaces().apply {
                    selected = values.first() as String
                    for (i in 1 until values.size step 4) {
                        saved[values[i] as String] = ShelfPosition(
                            values[i + 1] as String, values[i + 2] as Int, values[i + 3] as Int,
                        )
                    }
                }
            },
        )
    }
}

internal fun firstVisibleShelf(row: Int, count: Int) = row.coerceIn(0, (count - 2).coerceAtLeast(0))
