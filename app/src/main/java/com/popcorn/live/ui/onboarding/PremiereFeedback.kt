package com.popcorn.live.ui.onboarding

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.ui.home.HomeMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reuse the casting panel. The separate window returns focus to the ticket on dismissal. */
@Composable
internal fun PremiereFeedback(
    item: MediaItem,
    viewer: Premiere,
    sample: HomeMedia,
    categories: CategoryNames,
    save: (Premiere) -> Unit,
    dismiss: () -> Unit,
) {
    val flow = remember(item, viewer) {
        PremiereFlow(viewer).apply {
            action("film:${item.premiereId()}", emptyList()) {}
            focus = "rate:more"
        }
    }
    val reason by produceState("Pourquoi ce titre ?", item, viewer, sample, categories) {
        value = withContext(Dispatchers.Default) {
            premiereReason(item, viewer, relatedItems = sample.mixed.map { it.item }, categories = categories)
        }
    }
    val action: (String) -> Unit = { command ->
        if (command.startsWith("rate:")) save(viewer.withOpinion(item.premiereId(), command.substringAfter(':')))
        dismiss()
    }
    Dialog(dismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        val targets = remember(flow) { PremiereTargets(flow) }
        val focus = remember { FocusRequester() }
        BoxWithConstraints(Modifier.fillMaxSize().focusRequester(focus).premiereInput(targets, action).focusable()) {
            LaunchedEffect(focus) { focus.requestFocus() }
            CompositionLocalProvider(
                LocalPremiereTargets provides targets,
                LocalDensity provides Density(constraints.maxWidth / 1280f, LocalDensity.current.fontScale),
            ) {
                PremiereDialog(flow, PremierePage("home", emptyList(), viewer, titles = listOf(item), reason = reason), action)
            }
        }
    }
}
