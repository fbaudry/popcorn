package com.popcorn.live.ui.components

import android.view.KeyEvent as AndroidKeyEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalView
import com.popcorn.live.ui.theme.TextSecondary

@Composable
internal fun CatalogSearchShortcutHint(modifier: Modifier = Modifier) {
    Text(
        "Maintenir ↑ pour rechercher",
        color = TextSecondary,
        style = MaterialTheme.typography.labelMedium,
        modifier = modifier,
    )
}

@Composable
internal fun Modifier.catalogSearchShortcut(enabled: Boolean = true, onOpen: (() -> Unit)? = null): Modifier {
    val action = LocalCatalogSearch.current
    if (!enabled || action == null) return this
    val currentAction by rememberUpdatedState(onOpen ?: action.openWithShortcut ?: action.open)
    val view = LocalView.current
    val timeout = ViewConfiguration.getLongPressTimeout().toLong()
    val press = remember(view) { SearchShortcutPress(view) }
    DisposableEffect(press) { onDispose { press.cancel() } }

    return onPreviewKeyEvent { event ->
        if (press.replaying) return@onPreviewKeyEvent false
        if (event.key != Key.DirectionUp) {
            if (event.type == KeyEventType.KeyDown) press.cancel()
            return@onPreviewKeyEvent false
        }
        val native = event.nativeKeyEvent
        when (event.type) {
            KeyEventType.KeyDown -> {
                when {
                    native.isCanceled -> press.cancel()
                    native.repeatCount == 0 -> {
                        press.cancel()
                        press.down = AndroidKeyEvent(native)
                        press.timer = Runnable { press.longPress(currentAction) }.also { view.postDelayed(it, timeout) }
                    }
                    native.isLongPress -> press.longPress(currentAction)
                }
                true
            }
            KeyEventType.KeyUp -> {
                val down = press.down ?: return@onPreviewKeyEvent false
                val canDispatch = press.timer != null && !native.isCanceled
                press.cancel()
                if (!canDispatch) return@onPreviewKeyEvent true
                if (native.eventTime - down.eventTime >= timeout) {
                    currentAction()
                } else {
                    // Replay the short press through the existing key handlers so their row/rail
                    // navigation keeps working, including movements across lazy page boundaries.
                    press.replaying = true
                    try {
                        view.dispatchKeyEvent(down)
                        view.dispatchKeyEvent(native)
                    } finally {
                        press.replaying = false
                    }
                }
                true
            }
            else -> false
        }
    }
}

private class SearchShortcutPress(private val view: View) {
    var down: AndroidKeyEvent? = null
    var timer: Runnable? = null
    var replaying = false

    fun longPress(action: () -> Unit) {
        val pending = timer ?: return
        view.removeCallbacks(pending)
        timer = null
        action()
    }

    fun cancel() {
        timer?.let(view::removeCallbacks)
        timer = null
        down = null
    }
}
