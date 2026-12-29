package com.popcorn.live.ui.media

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusRequesterModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.requestFocus
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyInputModifierNode
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.TraversableNode.Companion.TraverseDescendantsAction
import androidx.compose.ui.node.findNearestAncestor
import androidx.compose.ui.node.traverseDescendants
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal fun Modifier.mediaGridNavigation(state: LazyGridState): Modifier = then(GridElement(state))

internal fun Modifier.mediaGridCell(index: Int): Modifier = then(CellElement(index))

private data class GridElement(val state: LazyGridState) : ModifierNodeElement<GridNode>() {
    override fun create() = GridNode(state)
    override fun update(node: GridNode) { node.state = state }
}

private data class CellElement(val index: Int) : ModifierNodeElement<CellNode>() {
    override fun create() = CellNode(index)
    override fun update(node: CellNode) { node.index = index }
}

private class GridNode(var state: LazyGridState) : Modifier.Node(), TraversableNode {
    override val traverseKey = GridNode::class

    fun cell(index: Int): CellNode? {
        var match: CellNode? = null
        traverseDescendants(CellNode::class) { node ->
            if (node is CellNode && node.index == index) {
                match = node
                TraverseDescendantsAction.CancelTraversal
            } else {
                TraverseDescendantsAction.SkipSubtreeAndContinueTraversal
            }
        }
        return match
    }
}

private class CellNode(var index: Int) : Modifier.Node(), TraversableNode,
    FocusRequesterModifierNode, FocusEventModifierNode, KeyInputModifierNode {
    override val traverseKey = CellNode::class
    private var pending: Int? = null
    private var movement: Job? = null

    override fun onFocusEvent(focusState: FocusState) {
        if (!focusState.hasFocus) cancelMovement()
    }

    private fun cancelMovement() {
        movement?.cancel()
        movement = null
        pending = null
    }

    override fun onKeyEvent(event: KeyEvent) = false

    override fun onPreKeyEvent(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val down = when (event.key) {
            Key.DirectionUp -> false
            Key.DirectionDown -> true
            else -> {
                cancelMovement()
                return false
            }
        }
        val grid = findNearestAncestor(GridNode::class) as? GridNode ?: return false
        val layout = grid.state.layoutInfo
        // A scroll can suspend while cancelling an animation. Count repeats
        // from the requested row even if focus is still on the previous card.
        val target = verticalGridTarget(pending ?: index, layout.maxSpan, layout.totalItemsCount, down)
            ?: return pending != null
        cancelMovement()
        // Prefetched nodes may already be attached, but focusing one outside the
        // viewport lets the next key search from stale coordinates.
        val destination = layout.visibleItemsInfo.firstOrNull { it.index == target }
        val bottom = layout.viewportEndOffset - layout.afterContentPadding
        if (destination != null && destination.offset.y >= 0 &&
            destination.offset.y + destination.size.height <= bottom
        ) {
            return grid.cell(target)?.requestFocus() == true
        }

        // Compose the target row at the nearer edge before requesting focus.
        val height = layout.visibleItemsInfo.firstOrNull()?.size?.height
            ?: return false
        val offset = if (down) (height - bottom).coerceAtMost(0) else 0
        pending = target
        movement = coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                grid.state.scrollToItem(target, offset)
                grid.cell(target)?.requestFocus()
            } finally {
                if (pending == target) pending = null
            }
        }
        return true
    }
}

internal fun verticalGridTarget(index: Int, columns: Int, count: Int, down: Boolean): Int? {
    if (columns <= 0 || index !in 0 until count) return null
    if (!down) return (index - columns).takeIf { it >= 0 }
    val nextRow = index - index % columns + columns
    if (nextRow >= count) return null
    return minOf(index + columns, count - 1)
}
