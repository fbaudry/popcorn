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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import com.popcorn.live.ui.home.HomeTravel
import com.popcorn.live.ui.home.PeekTop
import com.popcorn.live.ui.home.moveHomePanel
import com.popcorn.live.ui.live.GuideHeadingTop
import com.popcorn.live.ui.theme.PopcornMotion

internal val LocalCatalogPage = compositionLocalOf { CatalogPage(active = true) }

internal class CatalogPage(
    val active: Boolean,
    val pill: State<Float>? = null,
    private val elapsed: State<Float>? = null,
    val reveal: State<Float>? = null,
    retainVisuals: Boolean = false,
    val guideTravel: HomeTravel? = null,
) {
    // Keep only the old scenery behind the new controls during a change of section.
    val controls = if (active || retainVisuals) Modifier else Modifier.drawWithContent { }
    val backdrop = Modifier.fade(0f, PopcornMotion.CONTROLS_MILLIS, CompositingStrategy.Auto)
    val title = Modifier.fade(.2f, PopcornMotion.CONTEXT_MILLIS)
    val cards = if (active || retainVisuals) Modifier.fade(.1f, PopcornMotion.CONTROLS_MILLIS) else controls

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
    homeGuideOpen: Boolean = false,
    fromShelf: Boolean = false,
    shelfOrigin: Rect? = null,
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
    val media = selected == AppSection.Movies || selected == AppSection.Series
    val inShelf = fromShelf && media
    val reveal = remember { Animatable(if (inShelf) 1f else 0f) }
    val openingShelf = remember(selected) { inShelf && previous == AppSection.Home }
    val closingShelf = remember(selected) {
        selected == AppSection.Home && (previous == AppSection.Movies || previous == AppSection.Series) &&
            (fromShelf || reveal.value > 0f)
    }
    val movingShelf = !reduced && (openingShelf || closingShelf)
    val guideSelected = selected == AppSection.Live && homeGuideOpen
    val guideClock = remember { Animatable(if (guideSelected) 1f else 0f) }
    // Align the guide heading with the home preview throughout the shared slide.
    val guideTravel = remember { HomeTravel(guideClock.asState(), PeekTop - GuideHeadingTop) }
    // A guide opened inside the Live grid has no mosaic journey to reverse.
    val movingGuide = remember(selected) {
        (guideSelected && previous == AppSection.Home) ||
            (selected == AppSection.Home && previous == AppSection.Live && guideClock.value > 0f)
    }
    val elapsed = remember(selected) {
        if (previous == null || movingShelf || movingGuide) null else Animatable(0f)
    }
    LaunchedEffect(selected, reduced, guideSelected) {
        guideClock.moveHomePanel(if (guideSelected) 1f else 0f, reduced || !movingGuide)
        if (movingShelf) {
            val duration = if (openingShelf) SHELF_OPEN_MILLIS else SHELF_CLOSE_MILLIS
            reveal.animateTo(if (openingShelf) 1f else 0f, tween(duration, easing = LinearEasing))
        } else {
            reveal.snapTo(if (inShelf) 1f else 0f)
            if (elapsed != null && !reduced) {
                val duration = PopcornMotion.CONTROLS_MILLIS
                elapsed.animateTo(duration.toFloat(), tween(duration, easing = LinearEasing))
            }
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
                val inFlight = movingShelf && (active || section == previous)
                val grid = inFlight && section != AppSection.Home
                val phase = if (grid) reveal.asState() else null
                val guide = guideTravel.takeIf {
                    movingGuide && !reduced && outgoing != null && (active || section == previous)
                }
                val page = remember(active, clock, reduced, phase, inFlight, guide) {
                    CatalogPage(active, pill.takeUnless { reduced }, clock, phase,
                        retainVisuals = inFlight || guide != null, guideTravel = guide)
                }
                val above = when {
                    guide != null -> section == AppSection.Live
                    active -> !closingShelf
                    else -> grid
                }
                val zOrder = Modifier.zIndex(if (above) 1f else 0f)
                val layer = if (active) zOrder else zOrder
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
                    val entrance = when {
                        phase != null -> Modifier.shelfTransition(shelfOrigin, phase, openingShelf)
                        inFlight && section == AppSection.Home -> Modifier.behindShelf(reveal.asState(), openingShelf)
                        else -> Modifier
                    }
                    Box(layer.fillMaxSize().then(entrance)) {
                        states.SaveableStateProvider(section.name) { content(section, active) }
                    }
                }
            }
        }
    }
}
