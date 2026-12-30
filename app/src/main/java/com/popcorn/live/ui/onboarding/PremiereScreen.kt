package com.popcorn.live.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.layout.BoxWithConstraints
import kotlinx.coroutines.delay

@Composable
internal fun PremiereScreen(
    flow: PremiereFlow,
    page: PremierePage,
    ready: Boolean,
    onSave: (Premiere) -> Unit,
    onExit: () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val scale = Density(constraints.maxWidth.coerceAtLeast(1) / 1280f, LocalConfiguration.current.fontScale)
    CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides scale) {
        PremiereStage(flow, page, ready, onSave, onExit)
    }
}

@Composable
private fun PremiereStage(
    flow: PremiereFlow,
    page: PremierePage,
    ready: Boolean,
    onSave: (Premiere) -> Unit,
    onExit: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val alpha = remember(flow) { Animatable(1f) }
    val targets = remember(flow, flow.step, flow.modal) { PremiereTargets(flow) }
    val action: (String) -> Unit = { command ->
        if (ready && flow.step == page.step) flow.action(command, page.channels, onSave)
    }
    BackHandler { action("back") }
    val windowFocused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(flow, ready, windowFocused) {
        if (ready && windowFocused) {
            withFrameNanos { }
            focus.requestFocus()
        }
    }
    LaunchedEffect(flow.leaving) {
        if (!flow.leaving) return@LaunchedEffect
        alpha.animateTo(0f, tween(if (flow.step == "reveal") 680 else 410, easing = CubicBezierEasing(.2f, .8f, .3f, 1f)))
        onExit()
    }
    // The sample may arrive after the initial layout. Never keep focus on a title that disappeared.
    LaunchedEffect(page.step, page.titles, page.channels, page.loading, flow.batch, flow.modal) {
        if (flow.modal.isNotEmpty() || flow.leaving) return@LaunchedEffect
        if (page.step == "casting") {
            val titles = page.titles.map { "film:${it.premiereId()}" }
            if (flow.lockedCast.isEmpty() || (flow.focus.startsWith("film:") && flow.focus !in titles)) {
                flow.focus = titles.firstOrNull() ?: "next"
            }
            flow.lockedCast = page.titles
        }
        if (page.step == "channels" && flow.focus.startsWith("channel:")) {
            if (page.channels.isEmpty()) {
                if (!page.loading) flow.focus = "next"
            } else if (flow.focus.substringAfter(':').toInt() !in page.channels.indices) flow.focus = "channel:0"
        }
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value }
            .background(Color(0xFF0C0E18)).focusRequester(focus).premiereInput(targets, action).focusable(),
    ) {
        PremiereTransition(page) { displayed ->
            val active = displayed.step == page.step && flow.modal.isEmpty() && !flow.leaving
            CompositionLocalProvider(LocalPremiereTargets provides targets.takeIf { active }) {
                if (displayed.step == "reveal") {
                    PremiereReel(displayed) { if (active) action("finish") }
                } else {
                    PremiereContent(displayed, if (active) flow.focus else "", action)
                }
            }
        }
        if (flow.modal.isNotEmpty()) key(flow.modal) {
            CompositionLocalProvider(LocalPremiereTargets provides targets) {
                PremiereDialog(flow, page, action)
            }
        }
        if (flow.notice.isNotBlank()) {
            LaunchedEffect(flow.notice) { delay(2100); flow.notice = "" }
            Text(flow.notice, color = Color(0xFFFFE6B0), fontSize = 21.sp,
                modifier = Modifier.align(Alignment.BottomCenter).offset(y = (-94).dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .background(Color(0xFA11121B)).padding(horizontal = 24.dp, vertical = 13.dp))
        }
    }
}
