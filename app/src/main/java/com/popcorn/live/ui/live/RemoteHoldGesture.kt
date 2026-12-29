package com.popcorn.live.ui.live

import android.os.SystemClock

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalViewConfiguration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class RemoteHoldGesture(
    private val scope: CoroutineScope,
    private val timeoutMillis: Long,
    private val uptimeMillis: () -> Long,
) {
    private var press: Job? = null
    private var pressedAtMillis = 0L

    fun down(onLongPress: () -> Unit) {
        if (press == null) {
            pressedAtMillis = uptimeMillis()
            press = scope.launch {
                delay(timeoutMillis)
                onLongPress()
            }
        }
    }

    fun longPress(onLongPress: () -> Unit) {
        val pending = press ?: return
        if (!pending.isActive) return
        pending.cancel()
        onLongPress()
    }

    fun up(cancelled: Boolean, onShortPress: () -> Unit, onLongPress: () -> Unit) {
        val pending = press ?: return
        press = null
        if (!pending.isActive) return
        pending.cancel()
        if (cancelled) return
        if (uptimeMillis() - pressedAtMillis >= timeoutMillis) onLongPress() else onShortPress()
    }

    fun cancel() {
        press?.cancel()
        press = null
    }
}

@Composable
internal fun Modifier.onRemoteHold(
    key: Key,
    enabled: Boolean,
    onShortPress: () -> Unit,
    onLongPress: () -> Unit,
): Modifier {
    val scope = rememberCoroutineScope()
    val timeoutMillis = LocalViewConfiguration.current.longPressTimeoutMillis
    val hold = remember(scope, timeoutMillis) { RemoteHoldGesture(scope, timeoutMillis, SystemClock::uptimeMillis) }
    val longPress by rememberUpdatedState(onLongPress)
    DisposableEffect(hold, enabled) { onDispose { hold.cancel() } }
    if (!enabled) return this
    return onPreviewKeyEvent { event ->
        if (event.key != key) return@onPreviewKeyEvent false
        when (event.type) {
            KeyEventType.KeyDown -> {
                val native = event.nativeKeyEvent
                when {
                    native.isCanceled -> hold.cancel()
                    native.repeatCount == 0 -> hold.down { longPress() }
                    native.isLongPress -> hold.longPress(longPress)
                }
                true
            }
            KeyEventType.KeyUp -> {
                hold.up(event.nativeKeyEvent.isCanceled, onShortPress, longPress)
                true
            }
            else -> false
        }
    }
}
