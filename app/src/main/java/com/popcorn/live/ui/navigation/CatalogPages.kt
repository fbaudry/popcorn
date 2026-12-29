package com.popcorn.live.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import com.popcorn.live.ui.theme.PopcornMotion

private const val SHELF_OPEN_MILLIS = 365

internal val LocalCatalogPage = compositionLocalOf { CatalogPage(active = true) }

internal class CatalogPage(
    val active: Boolean,
    val pill: State<Float>? = null,
    private val elapsed: State<Float>? = null,
) {
    // Keep only the old scenery behind the new controls during a change of section.
    val controls = if (active) Modifier else Modifier.drawWithContent { }
    val backdrop = Modifier.fade(0f, PopcornMotion.CONTROLS_MILLIS, CompositingStrategy.Auto)
    val title = Modifier.fade(.2f, PopcornMotion.CONTEXT_MILLIS)
    val cards = if (active) Modifier.fade(.1f, PopcornMotion.CONTROLS_MILLIS) else controls

    private fun Modifier.fade(
        initial: Float,
        duration: Int,
        strategy: CompositingStrategy = CompositingStrategy.ModulateAlpha,
    ): Modifier {
        val clock = elapsed ?: return this
        return graphicsLayer {
            compositingStrategy = strategy
            val progress = PopcornMotion.Easing.transform((clock.value / duration).coerceAtMost(1f))
            alpha = initial + (1f - initial) * progress
        }
    }
}

@Composable
internal fun CatalogPages(
    selected: AppSection,
    states: SaveableStateHolder,
    prepareLive: Boolean,
    fromShelf: Boolean = false,
    content: @Composable (section: AppSection, active: Boolean) -> Unit,
) {
    val reduced = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    val pill = animateFloatAsState(
        selected.ordinal.toFloat(),
        tween(if (reduced) 0 else PopcornMotion.TAB_MILLIS, easing = PopcornMotion.Easing),
        label = "Catalog tab",
    )
    // Track the last committed selection, including when a second input interrupts the fade.
    val visited = remember { linkedSetOf(selected) }
    val previous = remember(selected) { visited.last().takeUnless { it == selected || reduced } }
    var outgoing by remember(selected) { mutableStateOf(previous) }
    val warmLive = prepareLive && selected == AppSection.Home
    if (selected != visited.last() || (warmLive && AppSection.Live !in visited)) {
        SideEffect {
            if (warmLive) visited.add(AppSection.Live)
            visited.remove(selected)
            visited.add(selected)
        }
    }
    val openingShelf = remember(selected) { fromShelf && previous == AppSection.Home }
    val elapsed = remember(selected) { if (previous == null) null else Animatable(0f) }
    LaunchedEffect(elapsed, reduced) {
        if (elapsed != null && !reduced) {
            val duration = if (openingShelf) SHELF_OPEN_MILLIS else PopcornMotion.CONTROLS_MILLIS
            elapsed.animateTo(duration.toFloat(), tween(duration, easing = LinearEasing))
        }
        outgoing = null
    }

    // Keep visited roots only while browsing. Unplaced pages do not take part in layout or input.
    Box(Modifier.fillMaxSize()) {
        AppSection.entries.forEach { section ->
            val active = section == selected
            val preparing = warmLive && section == AppSection.Live
            if (!active && !preparing && section !in visited) return@forEach
            key(section) {
                val clock = if (active && !reduced) elapsed?.asState() else null
                val page = remember(active, clock, reduced) { CatalogPage(active, pill.takeUnless { reduced }, clock) }
                val layer = if (active) Modifier.zIndex(1f) else Modifier
                    .focusProperties { canFocus = false }
                    .clearAndSetSemantics { }
                    .layout { measurable, constraints ->
                        // End the overlap in layout without recomposing the incoming page.
                        if (section == outgoing) {
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                        } else {
                            // Lazy grids compose their visible cells during measurement. Leave the
                            // page unplaced so it cannot draw or take focus from Home.
                            if (preparing) measurable.measure(constraints)
                            layout(constraints.maxWidth, constraints.maxHeight) { }
                        }
                    }
                CompositionLocalProvider(LocalCatalogPage provides page) {
                    // Expand the collection from the trailing tile. Keep all motion in the
                    // render layer so that the lazy grid is not measured on each frame.
                    val entrance = if (openingShelf && clock != null) Modifier.graphicsLayer {
                        val t = PopcornMotion.Easing.transform((clock.value / SHELF_OPEN_MILLIS).coerceIn(0f, 1f))
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.86f, 0.53f)
                        scaleX = 0.91f + 0.09f * t
                        scaleY = scaleX
                        translationY = size.height * .042f * (1f - t)
                        alpha = (.08f + t * 1.12f).coerceAtMost(1f)
                    } else Modifier
                    Box(layer.fillMaxSize().then(entrance)) {
                        states.SaveableStateProvider(section.name) { content(section, active) }
                    }
                }
            }
        }
    }
}
