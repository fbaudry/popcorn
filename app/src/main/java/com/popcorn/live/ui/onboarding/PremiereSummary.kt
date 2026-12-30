package com.popcorn.live.ui.onboarding

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.popcorn.live.ui.navigation.catalogDisplayTitle

@Composable
internal fun PremiereControls.Pace(draft: Premiere) {
    Row(Modifier.fillMaxWidth().premiereEnter(2), Arrangement.spacedBy(17.28.dp)) {
        PremiereOptions.paces.forEachIndexed { index, pace ->
            val selected = draft.pace == pace
            Frame("pace:$index", Modifier.weight(1f).height(58.88.dp), picked = selected) {
                Row(
                    Modifier.fillMaxSize().background(if (selected) Color(0x16FFD68B) else Color(0x12FFFFFF)),
                    Arrangement.spacedBy(7.68.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
                ) {
                    if (selected) PremiereIcon("check", 23.46.dp, PremiereGold)
                    PremiereText(pace, 19.71f, color = if (selected) PremiereGold else PremiereInk)
                }
            }
        }
    }
    Discovery(draft.surprise.coerceIn(0, 100))
    Row(
        Modifier.fillMaxWidth().premiereEnter(4).background(Color(0x0CFFFFFF)).padding(22.dp, 15.36.dp),
        Arrangement.spacedBy(17.92.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.35.dp)) {
            PremiereText("Apprendre de mes habitudes", 24.45f, tracking = -.036f, height = 1.26f)
            PremiereText(
                if (draft.learning) "Tes consultations affinent tes suggestions sur ce profil."
                else "Seuls tes choix explicites et tes avis orientent les suggestions.",
                17.15f, color = PremiereSoft, weight = FontWeight.Normal, height = 1.26f,
            )
        }
        Frame("learning", picked = draft.learning) {
            val color = if (draft.learning) PremiereGold else PremiereInk
            Row(
                Modifier.background(Color(0x16FFFFFF)).padding(18.56.dp, 12.8.dp),
                Arrangement.spacedBy(9.6.dp), Alignment.CenterVertically,
            ) {
                PremiereIcon(if (draft.learning) "check" else "cross", 23.8.dp, color)
                PremiereText(if (draft.learning) "Activé" else "Désactivé", 19.97f, color = color)
            }
        }
    }
}

@Composable
private fun PremiereControls.Discovery(value: Int) {
    val label = when {
        value == 0 -> "Valeurs sûres"
        value <= 20 -> "Un peu de nouveauté"
        value <= 40 -> "Un bon équilibre"
        value <= 70 -> "Envie d’explorer"
        else -> "Grand dépaysement"
    }
    val amount = animateFloatAsState(value / 100f, tween(150), label = "discovery")
    Frame(
        "range",
        Modifier.fillMaxWidth().premiereEnter(3).semantics {
            progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..100f, 9)
        },
        PremiereStyle.Slider,
    ) {
        Column(
            Modifier.fillMaxWidth().background(Color(0x0CFFFFFF)).padding(23.dp, 20.22.dp),
            Arrangement.spacedBy(16.64.dp),
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                PremiereText("Part de découverte", 24.45f, tracking = -.036f, height = 1.26f)
                PremiereText("$label · $value %", 18.82f, color = PremiereGold)
            }
            Canvas(Modifier.fillMaxWidth().height(23.04.dp)) {
                val radius = 11.33.dp.toPx()
                val track = 5.89.dp.toPx()
                val thumb = Offset(radius + (size.width - 2 * radius) * amount.value, center.y)
                drawLine(Color(0x36FFFFFF), Offset(0f, center.y), Offset(size.width, center.y), track)
                drawLine(PremiereGold, Offset(0f, center.y), thumb, track)
                val glow = Brush.radialGradient(listOf(Color(0x88FFBB64), Color.Transparent), thumb, radius * 2.2f)
                drawCircle(glow, radius * 2.2f, thumb)
                drawCircle(Color(0xFFFFDEA0), radius, thumb)
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                PremiereText("Mes valeurs sûres", 16.77f, color = PremiereSoft, weight = FontWeight.Normal)
                PremiereText("Surprends-moi", 16.77f, color = PremiereSoft, weight = FontWeight.Normal)
            }
        }
    }
}

private fun discoveryLabel(mystery: Boolean) = if (mystery) "Séance mystère" else "Affiches à découvrir"

@Composable
internal fun PremiereControls.DiscoveryChoices(draft: Premiere) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(26.dp)) {
        DiscoveryChoice(false, draft, Modifier.weight(1f).premiereEnter(2))
        DiscoveryChoice(true, draft, Modifier.weight(1f).premiereEnter(3))
    }
}

@Composable
private fun PremiereControls.DiscoveryChoice(mystery: Boolean, draft: Premiere, modifier: Modifier) {
    val selected = mystery == draft.mysteryEnabled
    val command = if (mystery) "mystery" else "posters"
    Frame(command, modifier.height(318.dp), picked = selected) {
        Column(Modifier.fillMaxSize().background(if (selected) Color(0x16FFD68B) else Color(0x12FFFFFF))) {
            // Reuse the local illustrations, even with no catalog or poster artwork yet.
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                if (mystery) {
                    PremiereDecor(0, Modifier.fillMaxSize())
                    Spacer(Modifier.matchParentSize().background(Color(0x700A0C19)))
                    PremiereIcon("spark", 62.dp, PremiereGold)
                } else {
                    Row(Modifier.fillMaxSize(), Arrangement.spacedBy(5.dp)) {
                        for (theme in 2..5) PremiereDecor(theme, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
            Column(Modifier.padding(24.dp, 20.dp), Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PremiereText(
                        discoveryLabel(mystery), 29f, Modifier.weight(1f),
                        color = if (selected) PremiereGold else PremiereInk, tracking = -.04f,
                    )
                    if (selected) PremiereIcon("check", 28.dp, PremiereGold)
                }
                PremiereText(
                    if (mystery) "Lis un indice. Appuie sur OK pour révéler le titre, puis de nouveau pour ouvrir sa fiche."
                    else "Choisis ton film ou ta série parmi une à quatre affiches des rangées « À découvrir ».",
                    20f, color = PremiereSoft, weight = FontWeight.Normal, height = 1.3f, lines = 3,
                )
            }
        }
    }
}

private val ticketInk = Color(0xFF291C12)

private fun PremierePage.receipt(): List<Pair<String, String>> {
    val genres = draft.genres.filterValues { it > 0 }.entries.sortedByDescending { it.value }.map { it.key }
    val titles = selected.take(2).joinToString(" · ") { catalogDisplayTitle(it.name) }
    val teams = draft.followedTeams().take(2).joinToString(" · ")
    val channel = channels.firstOrNull()?.let { catalogDisplayTitle(it.name) }
    return buildList {
        add("sound" to "${draft.preference(0)} · ${draft.preference(2)}")
        add("spark" to genres.ifEmpty { draft.interests }.take(3).joinToString(" · ").ifBlank { "Toutes les envies" })
        if (titles.isNotBlank()) add("heart" to titles)
        if (teams.isNotBlank()) add("trophy" to teams)
        add("tv" to listOfNotNull(channel, draft.pace).joinToString(" · "))
        add("sliders" to "${draft.surprise} % de découverte · ${discoveryLabel(draft.mysteryEnabled)}")
    }
}

@Composable
internal fun Ticket(page: PremierePage) {
    val lines = page.receipt()
    val theme = page.draft.theme.coerceIn(PremiereOptions.themeNames.indices)
    // Keep every line visible, including both optional lines (films and teams).
    val height = maxOf(343f, 151f + lines.size * 36.4f)
    Row(
        Modifier.fillMaxWidth().height(height.dp).premiereEnter(2).clipToBounds()
            .background(Color(0xFFFFE5B1)),
    ) {
        Box(Modifier.weight(.31f).fillMaxHeight().clipToBounds()) {
            PremiereDecor(theme, Modifier.fillMaxSize())
            val shade = Brush.verticalGradient(
                0f to Color(0x8C0B0C1A), .38f to Color.Transparent, 1f to Color(0xE60A0C19),
            )
            Column(
                Modifier.fillMaxSize().background(shade).padding(22.4.dp), Arrangement.SpaceBetween,
            ) {
                PremiereBrand(Modifier.width(157.44.dp))
                PremiereText(PremiereOptions.themeNames[theme], 35.84f, color = Color(0xFFFFF4D8), tracking = -.043f)
            }
        }
        Column(
            Modifier.weight(.53f).fillMaxHeight().padding(horizontal = 35.84.dp),
            Arrangement.spacedBy(15.1.dp, Alignment.CenterVertically),
        ) {
            PremiereText(
                "PREMIÈRE SÉANCE · ENTRÉE INDIVIDUELLE", 15.74f,
                color = Color(0xFF785029), tracking = .1f, height = 1.26f,
            )
            PremiereText(
                page.draft.name, 53.12f, color = ticketInk, weight = FontWeight.Bold,
                height = .98f, tracking = -.06f, minSize = 29.12f,
            )
            Column(verticalArrangement = Arrangement.spacedBy(11.26.dp)) {
                Spacer(Modifier.fillMaxWidth().height(1.dp).background(Color(0x42392514)))
                lines.forEach { (icon, text) ->
                    Row(
                        Modifier.fillMaxWidth().height(25.16.dp),
                        Arrangement.spacedBy(10.88.dp), Alignment.CenterVertically,
                    ) {
                        PremiereIcon(icon, 23.76.dp, ticketInk)
                        PremiereText(
                            text, 19.97f, color = ticketInk, weight = FontWeight.Normal, tracking = -.016f,
                            minSize = 16.47f,
                        )
                    }
                }
            }
        }
        Stub(Modifier.weight(.16f).fillMaxHeight())
    }
}

@Composable
private fun Stub(modifier: Modifier) {
    Column(
        modifier.drawWithContent {
            drawContent()
            val dash = 8.dp.toPx()
            drawLine(
                Color(0x6560442B), Offset.Zero, Offset(0f, size.height), 2.69.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)),
            )
            drawCircle(Color(0xFF0E101D), 13.44.dp.toPx(), Offset.Zero)
            drawCircle(Color(0xFF0E101D), 13.44.dp.toPx(), Offset(0f, size.height))
        },
        Arrangement.spacedBy(15.36.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(72.96.dp, 217.6.dp).clipToBounds()) {
            val stops = floatArrayOf(0f, .11f, .47f, .65f, .77f, 1.26f, 1.57f, 1.82f)
            val unit = 12.8.dp.toPx()
            var y = 0f
            while (y < size.height) {
                for (i in stops.indices step 2) {
                    drawRect(
                        ticketInk, Offset(0f, y + stops[i] * unit),
                        Size(size.width, (stops[i + 1] - stops[i]) * unit),
                    )
                }
                y += 2.18f * unit
            }
        }
        PremiereText("POP · 01", 16.64f, color = ticketInk, tracking = .1f)
    }
}
