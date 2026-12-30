package com.popcorn.live.ui.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.media.mediaTitlePresentation
import com.popcorn.live.ui.navigation.catalogReleaseYear
import com.popcorn.live.ui.onboarding.PremiereOptions as Options

private val cream = Color(0xFFFFF1CF)
private val amber = Color(0xFFFFDB93)

@Composable
private fun Copy(label: String, modifier: Modifier = Modifier, size: Int = 20, color: Color = Color(0xFFE2E2EB), lines: Int = 2) {
    Text(
        label, modifier, style = MaterialTheme.typography.titleLarge,
        color = color, fontSize = size.sp, lineHeight = (size * 1.16f).sp, letterSpacing = (-size * .032f).sp,
        maxLines = lines, overflow = TextOverflow.Ellipsis,
        fontWeight = if (size >= 22) FontWeight.SemiBold else FontWeight.Medium,
    )
}

private class Panel(val flow: PremiereFlow, val action: (String) -> Unit) {
    @Composable
    fun Option(
        id: String,
        label: String,
        modifier: Modifier = Modifier,
        icon: String = "",
        chosen: Boolean = false,
        main: Boolean = false,
        centered: Boolean = false,
        size: Int = 21,
    ) {
        val hot = flow.focus == id
        val scale = animateFloatAsState(if (hot) 1.034f else 1f, tween(245), label = "Choix")
        val color = when {
            hot || main -> Color(0xFF201518)
            chosen -> amber
            else -> Color(0xFFF8F7FA)
        }
        val fill = when {
            hot -> cream
            main -> amber
            chosen -> Color(0x1CFFD78B)
            else -> Color(0x0CFFFFFF)
        }
        Row(
            modifier.fillMaxWidth().height(53.dp).premiereTarget(id, action)
                .graphicsLayer { scaleX = scale.value; scaleY = scaleX }
                .background(fill).border(if (hot) 2.dp else 1.dp, if (hot) Color.White else Color(0x22FFFFFF))
                .padding(horizontal = if (centered) 6.dp else 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp, if (centered) Alignment.CenterHorizontally else Alignment.Start),
        ) {
            if (icon.isNotEmpty()) PremiereIcon(icon, 22.dp, color)
            if (label.isNotEmpty()) Copy(label, Modifier.weight(1f, fill = !centered), size, color)
            if (chosen) PremiereIcon("check", 20.dp, color)
        }
    }

    @Composable
    fun Title(label: String) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Copy(label, Modifier.weight(1f).padding(end = 14.dp), 34, Color.White)
            Option("close", "", Modifier.size(46.dp).semantics { contentDescription = "Fermer" }, icon = "cross", centered = true)
        }
    }

    @Composable
    fun Name() {
        Title("Ton prénom")
        Copy(flow.input.ifBlank { " " }, Modifier.fillMaxWidth().background(Color(0xFF0D0F1B)).padding(14.dp), 30, cream)
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            "AZERTYUIOPQSDFGHJKLMWXCVBNÉÈÀÇ".chunked(10).forEach { letters ->
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    letters.forEach { Option("key:$it", it.toString(), Modifier.weight(1f), centered = true, size = 23) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Option("space", "Espace", Modifier.weight(1f), centered = true)
                Option("erase", "", Modifier.weight(1f).semantics { contentDescription = "Effacer une lettre" }, "drop", centered = true)
                Option("clear", "Effacer", Modifier.weight(1f), centered = true)
                Option("applyName", "Valider", Modifier.weight(2f), main = true, centered = true)
            }
        }
    }

    @Composable
    fun Review() {
        val universe = flow.section == "universe"
        Title(if (universe) "Mon univers · ${flow.draft.name}" else "Modifier mes choix")
        val items = stepLabels.filterKeys { it in flow.route || (universe && it == "channels") }
        items.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                pair.forEach { (id, name) ->
                    Option("edit:$id", name, Modifier.weight(1f), "next", size = 19)
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (universe) {
            Copy(if (flow.draft.learning) "Tes consultations font évoluer les suggestions sur ce profil."
                else "Tes consultations n’influencent pas les suggestions.")
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Option("restart", "Revoir le début", Modifier.weight(1f), "refresh", size = 19)
                Option("replay", "Revoir mon billet", Modifier.weight(1f), "right", main = true, size = 19)
            }
            Option("direct", "Retrouver l’accueil", icon = "check")
        }
    }

    @Composable
    fun Sport(index: Int) {
        Title(Options.sports[index])
        Copy("Le sport entier ou seulement certains rendez-vous ?")
        Options.teams[index].withIndex().chunked(3).forEach { teams ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                teams.forEach { (n, team) ->
                    Option("team:$n", team, Modifier.weight(1f), chosen = team in flow.teamChoices, centered = true, size = 18)
                }
                repeat(3 - teams.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Option("removeSport", "Ne plus suivre", Modifier.width(211.dp), centered = true)
            Option("addSport", if (flow.teamChoices.isEmpty()) "Suivre ce sport" else "Valider ma sélection",
                Modifier.width(266.dp), main = true, centered = true)
        }
    }

    @Composable
    fun Content(page: PremierePage) {
        val draft = flow.draft
        when (flow.section) {
            "name" -> Name()
            "later" -> {
                Title("Accéder à l’accueil ?")
                Copy("Tes choix actuels seront conservés. Tu pourras compléter ton profil depuis « Mon univers ».")
                Option("direct", "Voir mon accueil", icon = "right")
                Option("closeLater", "Continuer la personnalisation", icon = "pen")
            }
            "review", "universe" -> Review()
            "sport" -> Sport(flow.arg.toInt())
            "follows" -> {
                Title("Mes rendez-vous")
                draft.sports.ifEmpty { Options.sports.indices.toList() }.forEach { i ->
                    val clubs = draft.clubs[i].orEmpty().take(2)
                    Option("sport:$i", (listOf(Options.sports[i]) + clubs).joinToString(" · "), icon = "trophy")
                }
            }
            "pref" -> {
                val pref = flow.arg.toInt()
                Title(Options.prefNames[pref])
                Options.prefChoices[pref].forEachIndexed { index, choice ->
                    Option("setPref:$index", choice, chosen = index == draft.prefs[pref])
                }
            }
            "film" -> {
                val item = page.titles.find { it.premiereId() == flow.arg }
                if (item == null) {
                    Title("Titre indisponible")
                    Option("closeLater", "Retour au casting")
                } else {
                    val opinion = draft.ratings[flow.arg]
                    Title(mediaTitlePresentation(item.name, item.releaseDate).title)
                    Copy(listOfNotNull(if (item.kind == MediaKind.Movies) "Film" else "Série",
                        catalogReleaseYear(item.releaseDate), item.genre?.takeIf { it.isNotBlank() })
                        .joinToString(" · "), size = 18, color = amber, lines = 1)
                    if (page.reason != null) {
                        Copy(page.reason)
                        Option("rate:more", "Plus de titres comme ça", icon = "heart", chosen = opinion == "more")
                        Option("rate:less", "Moins souvent", icon = "down", chosen = opinion == "less")
                        Option("rate:seen", "Déjà vu", icon = "check", chosen = opinion == "seen")
                    } else {
                        Copy("Qu’en penses-tu ?")
                        Option("rate:love", "J’adore", icon = "heart", chosen = opinion == "love")
                        Option("rate:wish", "Ça me tente", icon = "more", chosen = opinion == "wish")
                    }
                    Option("rate:no", "Pas pour moi", icon = "hide", chosen = opinion == "no")
                    if (opinion != null) Option("rate:remove", "Retirer mon avis", icon = "back")
                }
            }
        }
    }
}

@Composable
internal fun PremiereDialog(flow: PremiereFlow, page: PremierePage, action: (String) -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(295, easing = CubicBezierEasing(.2f, .8f, .25f, 1f))) }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = progress.value }.background(Color(0xBF050610)),
        contentAlignment = Alignment.Center,
    ) {
        val width = when (flow.section) { "film" -> 922; "name" -> 870; else -> 678 }
        Row(
            Modifier.width(width.dp).graphicsLayer {
                scaleX = .962f + .038f * progress.value
                scaleY = scaleX
                translationY = 16.dp.toPx() * (1f - progress.value)
            }.background(Brush.linearGradient(listOf(Color(0xFF24232F), Color(0xFF151726))))
                .border(1.dp, Color(0x20FFFFFF)).padding(32.dp).semantics { dialog() },
            horizontalArrangement = Arrangement.spacedBy(27.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (flow.section == "film") {
                val item = page.titles.find { it.premiereId() == flow.arg }
                Box(Modifier.size(287.dp, 398.dp).background(Color(0xFF10121C))) {
                    PremiereDecor(page.draft.theme, Modifier.fillMaxSize())
                    AsyncImage(item?.posterUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                Panel(flow, action).Content(page)
            }
        }
    }
}
