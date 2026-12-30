package com.popcorn.live.ui.onboarding

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.popcorn.live.R
import com.popcorn.live.ui.onboarding.PremiereStyle.Flat
import com.popcorn.live.ui.onboarding.PremiereStyle.Primary
import com.popcorn.live.ui.onboarding.PremiereStyle.Quiet
import com.popcorn.live.ui.onboarding.PremiereStyle.Small

// The parent maps the reference 1280 × 720 canvas to the screen. Header and
// footer keep their own space even if a catalog title needs ellipsizing.
@Composable
internal fun PremiereContent(page: PremierePage, focused: String, onAction: (String) -> Unit) {
    val controls = PremiereControls(focused, onAction)
    Column(
        Modifier.fillMaxSize().padding(start = 59.52.dp, top = 32.64.dp, end = 59.52.dp, bottom = 36.48.dp),
    ) {
        controls.Header(page)
        if (page.step == "intro") {
            controls.Welcome(Modifier.weight(1f))
            NavigationHint()
        } else {
            val gap = when (page.step) {
                "interests", "casting", "channels", "genres" -> 19.71.dp
                "pace" -> 24.32.dp
                else -> 27.39.dp
            }
            Column(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(gap, Alignment.CenterVertically)) {
                controls.Heading(page)
                with(controls) {
                    when (page.step) {
                        "profile" -> Profile(page.draft)
                        "prefs" -> Preferences(page.draft)
                        "interests", "genres" -> TasteGrid(page)
                        "sports" -> Sports(page.draft)
                        "channels" -> Channels(page)
                        "casting" -> Casting(page)
                        "pace" -> Pace(page.draft)
                        "display" -> DiscoveryChoices(page.draft)
                        "ticket" -> Ticket(page)
                    }
                }
            }
            controls.Footer(page)
        }
    }
}

@Composable
internal fun PremiereBrand(modifier: Modifier) {
    Image(painterResource(R.drawable.popcorn_brand), "Popcorn", modifier)
}

@Composable
private fun PremiereControls.Header(page: PremierePage) {
    Row(Modifier.fillMaxWidth().premiereEnter(0), verticalAlignment = Alignment.CenterVertically) {
        PremiereBrand(Modifier.width(182.4.dp))
        if (page.step == "intro") return@Row
        val steps = page.route.filter { it != "intro" && it != "reveal" && it != "home" }
        val index = steps.indexOf(page.step).coerceAtLeast(0)
        Row(
            Modifier.weight(1f).clearAndSetSemantics { contentDescription = "Étape ${index + 1} sur ${steps.size}" },
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            steps.forEachIndexed { i, step ->
                val width by animateDpAsState(if (step == page.step) 48.64.dp else 29.18.dp, tween(340))
                val color = when {
                    i == index -> PremiereGold
                    i < index -> Color(0x99E2C99B)
                    else -> Color(0x30FFFFFF)
                }
                Spacer(Modifier.size(width, 3.07.dp).background(color))
            }
            PremiereText(
                "${index + 1} / ${steps.size}", 16.38f, Modifier.padding(start = 9.22.dp),
                color = Color(0xFFDEDBE1), tracking = .08f,
            )
        }
        if (page.editing) Action("saveEdit", "Terminer", Quiet)
        else Action("bypass", "Plus tard", Quiet, trailing = "skip")
    }
}

@Composable
private fun PremiereControls.Welcome(modifier: Modifier) {
    Column(
        modifier.padding(start = 2.56.dp, bottom = 7.68.dp),
        verticalArrangement = Arrangement.spacedBy(25.6.dp, Alignment.CenterVertically),
    ) {
        Row(
            Modifier.premiereEnter(1), horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.size(44.16.dp, 1.5.dp).background(PremiereGold))
            PremiereText("BIENVENUE", 16.26f, color = PremiereGold, tracking = .21f, height = 1.26f)
        }
        Column(Modifier.premiereEnter(2).padding(bottom = 5.12.dp)) {
            // Match the reference line advance independently of Android's single-line font metrics.
            val advance = with(androidx.compose.ui.platform.LocalDensity.current) { 106.29f.dp * fontScale }
            for ((line, ink) in listOf("Ta première" to Color(0xFFFFFAF5), "séance." to PremiereGold)) {
                Box(Modifier.height(advance), contentAlignment = Alignment.CenterStart) {
                    PremiereText(line, 110.72f, Modifier.wrapContentHeight(unbounded = true), ink, tracking = -.072f, height = .96f)
                }
            }
        }
        PremiereText(
            "Choisis ce qui te fait vibrer. Popcorn prépare un accueil rien que pour toi.",
            24.19f, Modifier.width(563.2.dp).premiereEnter(3), Color(0xFFE0DFE4),
            FontWeight.Normal, tracking = -.018f, height = 1.37f, lines = 2,
        )
        Row(
            Modifier.padding(top = 16.13.dp).premiereEnter(4), Arrangement.spacedBy(24.32.dp),
            Alignment.CenterVertically,
        ) {
            Action("next", "Créer mon profil", Primary, trailing = "right")
            Action("later", "Plus tard", Flat)
        }
    }
}

@Composable
private fun NavigationHint() {
    val color = Color(0xFFD4D0D5)
    Row(Modifier.premiereEnter(5), verticalAlignment = Alignment.CenterVertically) {
        PremiereIcon("clock", 20.4.dp, Color(0xFFFFE0A2))
        PremiereText(
            "90 secondes environ", 17.15f, Modifier.padding(start = 7.3.dp, end = 33.28.dp),
            Color(0xFFE5DED4), FontWeight.Normal, tracking = .02f,
        )
        PremiereIcon("arrows", 21.dp, color)
        PremiereText("Naviguer", 17.66f, Modifier.padding(start = 8.32.dp, end = 19.2.dp), color, FontWeight.Medium)
        PremiereText(
            "OK", 14.84f,
            Modifier.border(1.dp, Color(0x72FFFFFF), RoundedCornerShape(4.dp)).padding(5.6.dp, 2.23.dp),
            Color(0xFFE9E9EE), FontWeight.Bold,
        )
        PremiereText("Valider", 17.66f, Modifier.padding(start = 8.32.dp), color, FontWeight.Medium)
    }
}

@Composable
private fun PremiereControls.Heading(page: PremierePage) {
    val (title, description) = when (page.step) {
        "profile" -> "Qui s’installe ?" to "Choisis ton prénom et le décor de ta première séance."
        "prefs" -> "Quelle version préfères-tu ?" to
            "Ces réglages s’appliquent à ton profil. Tu pourras les changer à tout moment."
        "interests" -> "Qu’est-ce qui te fait vibrer ?" to
            "Sélectionne tout ce qui te plaît. La suite s’adapte à tes choix."
        "genres" -> "Tes genres de prédilection" to
            if (page.hideMode) "Choisis les genres à écarter. Un autre appui les rétablit."
            else "Un appui pour aimer, deux pour adorer, trois pour effacer."
        "sports" -> "À chaque sport, ses rendez-vous" to
            "Choisis une discipline pour suivre des compétitions ou des équipes."
        "channels" -> "Tes chaînes en première ligne" to
            "Choisis jusqu’à quatre chaînes. La première ouvrira ton direct."
        "casting" -> "Le casting" to "Un coup de cœur, une envie ou un titre à écarter ? À toi de choisir."
        "pace" -> "À chacun son rythme" to
            "Ce que tu aimes reste ta base. Choisis la place que tu laisses à l’imprévu."
        "display" -> "Que veux-tu voir sur l’accueil ?" to
            "Choisis la présentation de l’espace « À découvrir ». Tu pourras la modifier dans « Mon univers »."
        "ticket" -> "Ton billet est prêt, ${page.draft.name}." to "Voici ce que Popcorn a retenu de tes choix."
        else -> return
    }
    Row(
        Modifier.fillMaxWidth().premiereEnter(1), Arrangement.spacedBy(12.8.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.96.dp)) {
            PremiereText(title, 48.64f, tracking = -.054f, height = 1.07f, minSize = 34.64f)
            PremiereText(
                description, 20.74f, color = Color(0xFFD2D3DF),
                weight = FontWeight.Normal, tracking = -.014f, height = 1.36f,
            )
        }
        if (page.step == "genres") {
            Action(
                "hide", if (page.hideMode) "Terminer" else "Masquer des genres", Small,
                leading = if (page.hideMode) "check" else "hide", picked = page.hideMode,
            )
        } else if (page.step == "casting" && page.canShuffle) {
            Action("shuffle", "Autres affiches", Small, leading = "refresh")
        }
    }
}

@Composable
private fun PremiereControls.Footer(page: PremierePage) {
    val draft = page.draft
    val hint = when (page.step) {
        "profile" -> "Ton univers visuel"
        "interests" -> if (draft.interests.isEmpty()) "Plusieurs choix possibles" else "${draft.interests.size} choix"
        "genres" -> "♡ J’aime　 ♥♥ J’adore"
        "sports" -> "Tes équipes et compétitions"
        "channels" -> "${draft.channels.size} / 4 chaînes"
        "casting" -> if (draft.ratings.isEmpty()) "Tous les avis sont modifiables" else "${draft.ratings.size} avis"
        "display" -> "Appuie sur OK pour choisir"
        else -> null
    }
    val cta = when {
        page.step == "ticket" -> "Lancer ma séance"
        page.editing -> "Enregistrer"
        page.step == "display" -> "Voir mon billet"
        else -> "Continuer"
    }
    val index = when (page.step) {
        "profile" -> 9
        "prefs", "sports" -> 8
        "interests" -> 11
        "casting" -> 2 + page.titles.size.coerceAtMost(12)
        "channels" -> 2 + page.channels.size.coerceAtMost(12)
        "genres" -> 14
        "pace" -> 5
        "display" -> 4
        else -> 3
    }
    Row(
        Modifier.fillMaxWidth().height(60.16.dp).premiereEnter(index),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Action("back", "Retour", Flat, leading = "back")
        if (hint != null) PremiereText(hint, 17.15f, color = PremiereSoft, weight = FontWeight.Normal)
        if (page.step == "ticket") Action("review", "Modifier mes choix", Quiet, leading = "pen")
        Spacer(Modifier.weight(1f))
        if (page.step != "ticket" && !page.editing) Action("skip", "Passer", Flat)
        Action("next", cta, Primary, trailing = "right")
    }
}
