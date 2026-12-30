package com.popcorn.live.ui.onboarding

import android.view.KeyEvent
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.toSize
import kotlin.math.abs
import kotlin.math.max

/** Only the foreground page participates. Position changes never invalidate composition. */
internal class PremiereTargets(val flow: PremiereFlow) {
    val positions = linkedMapOf<String, Rect>()

    fun move(dx: Int, dy: Int) {
        if (flow.focus == "range" && dx != 0) {
            flow.moveRange(dx)
            return
        }
        // A slow catalog must still allow skipping the step.
        val origin = positions[flow.focus] ?: run {
            if (flow.step == "channels" && "next" in positions) flow.focus = "next"
            return
        }
        val next = premiereNeighbor(flow.focus, origin, positions, dx, dy) ?: return
        flow.focus = next
    }
}

internal fun premiereNeighbor(
    from: String,
    origin: Rect,
    positions: Map<String, Rect>,
    dx: Int,
    dy: Int,
): String? {
    val center = origin.center
    val vertical = dy != 0
    var best: String? = null
    var score = Float.MAX_VALUE
    for ((id, rect) in positions) {
        if (id == from) continue
        val x = rect.center.x - center.x
        val y = rect.center.y - center.y
        val distance = dx * x + dy * y
        val minExtent = if (vertical) minOf(origin.height, rect.height) else minOf(origin.width, rect.width)
        if (distance < minExtent * .45f) continue
        val side = abs(if (vertical) x else y)
        val gap = max(0f, side - (if (vertical) rect.width else rect.height) / 2)
        val cost = distance + gap * (if (vertical) 3.7f else 5.8f) + side * .34f
        if (cost < score) { best = id; score = cost }
    }
    val footer = setOf("back", "next", "skip", "review")
    if (dy > 0 && from !in footer && best in footer && "next" in positions) return "next"
    return best
}

internal val LocalPremiereTargets = staticCompositionLocalOf<PremiereTargets?> { null }

@Composable
internal fun Modifier.premiereTarget(command: String, onAction: (String) -> Unit): Modifier {
    val targets = LocalPremiereTargets.current ?: return this
    DisposableEffect(targets, command) {
        onDispose { targets.positions.remove(command) }
    }
    val active = targets.flow.focus == command
    return onGloballyPositioned { node ->
        targets.positions[command] = Rect(node.positionInRoot(), node.size.toSize())
    }.semantics { focused = active }.focusProperties { canFocus = false }
        .clickable(interactionSource = null, indication = null, role = Role.Button) {
            targets.flow.focus = command
            onAction(command)
        }
}

internal fun Modifier.premiereInput(targets: PremiereTargets, action: (String) -> Unit) = onPreviewKeyEvent {
    val event = it.nativeKeyEvent
    val key = event.keyCode
    val flow = targets.flow
    if (key == KeyEvent.KEYCODE_BACK) return@onPreviewKeyEvent false
    if (event.action != KeyEvent.ACTION_DOWN || flow.leaving) return@onPreviewKeyEvent true
    when (key) {
        KeyEvent.KEYCODE_DPAD_LEFT -> targets.move(-1, 0)
        KeyEvent.KEYCODE_DPAD_RIGHT -> targets.move(1, 0)
        KeyEvent.KEYCODE_DPAD_UP -> targets.move(0, -1)
        KeyEvent.KEYCODE_DPAD_DOWN -> targets.move(0, 1)
        KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_SPACE -> if (event.repeatCount == 0) {
            if (flow.focus == "range") targets.move(0, 1)
            else if (flow.focus in targets.positions || flow.step == "reveal") action(flow.focus)
        }
        KeyEvent.KEYCODE_ESCAPE -> if (event.repeatCount == 0) action("back")
        KeyEvent.KEYCODE_DEL -> if (flow.section == "name") action("erase")
        else -> return@onPreviewKeyEvent false
    }
    true
}
