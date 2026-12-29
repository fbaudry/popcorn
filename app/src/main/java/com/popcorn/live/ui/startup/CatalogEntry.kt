package com.popcorn.live.ui.startup

import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.popcorn.live.catalog.CatalogPreparation
import com.popcorn.live.catalog.InitialCatalogSync
import com.popcorn.live.ui.components.CinemaButton
import com.popcorn.live.ui.theme.CinemaStyle
import com.popcorn.live.ui.theme.TextPrimary

@Composable
internal fun CatalogEntry(
    sync: InitialCatalogSync,
    coldStart: Boolean,
    finished: Boolean,
    onRetry: () -> Unit,
    onFinished: () -> Unit,
    content: @Composable (StartupTransition?) -> Unit,
) {
    val phase by sync.state.collectAsStateWithLifecycle()
    if (phase == CatalogPreparation.Failed) {
        val retry = remember { FocusRequester() }
        LaunchedEffect(Unit) { retry.requestFocus() }
        StartupTheater(remember { mutableFloatStateOf(2.82f) }, Modifier.fillMaxSize())
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Préparation interrompue", color = TextPrimary, style = CinemaStyle.Title)
            Text("Vérifie ta connexion puis relance le chargement.", color = TextPrimary, style = CinemaStyle.Instruction)
            CinemaButton("Réessayer", onRetry, Modifier.focusRequester(retry))
        }
        return
    }

    // If the import finished while choosing a profile, go straight to the first card.
    val ready = phase == CatalogPreparation.Ready
    val transition = if (finished) null else remember(sync) {
        if (coldStart || !ready) StartupTransition() else null
    }
    Box(
        Modifier.fillMaxSize().onPreviewKeyEvent {
            transition != null && it.nativeKeyEvent.keyCode != KeyEvent.KEYCODE_BACK
        },
    ) {
        if (ready) content(transition)
        if (transition != null) {
            StartupSplash(transition, phase, onFinished)
        } else if (!finished) {
            SideEffect(onFinished)
        }
    }
}
