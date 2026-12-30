package com.popcorn.live.ui.onboarding

import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import kotlinx.serialization.Serializable

@Serializable
internal data class Premiere(
    val name: String = "",
    val theme: Int = 0,
    val prefs: List<Int> = listOf(0, 0, 0, 0, 0, 0),
    val interests: List<String> = emptyList(),
    val genres: Map<String, Int> = emptyMap(),
    val sports: List<Int> = emptyList(),
    val clubs: Map<Int, List<String>> = emptyMap(),
    val channels: List<Int> = emptyList(),
    val ratings: Map<String, String> = emptyMap(),
    val surprise: Int = 30,
    val pace: String = "Au feeling",
    val learning: Boolean = true,
    val history: List<String> = emptyList(),
    val completed: Boolean = false,
    // Profiles saved before this choice was introduced already use the mystery ticket.
    val mysteryEnabled: Boolean = true,
)

internal fun MediaItem.premiereId() = "$kind:$id"

internal data class PremierePage(
    val step: String,
    val route: List<String>,
    val draft: Premiere,
    val editing: Boolean = false,
    val hideMode: Boolean = false,
    val channels: List<LiveChannel> = emptyList(),
    val titles: List<MediaItem> = emptyList(),
    val selected: List<MediaItem> = emptyList(),
    val canShuffle: Boolean = false,
    val loading: Boolean = false,
    val categories: Map<Pair<MediaKind, String>, String> = emptyMap(),
    val reason: String? = null,
)

internal object PremiereOptions {
    val themeNames = listOf("Première", "Néon", "Art déco", "Cosmos", "Western", "Givre")
    val interests = listOf("Cinéma", "Séries", "Sport", "Documentaires", "Télévision", "Jeunesse", "Animés", "Divertissement", "Musique")
    val genres = listOf("Science-fiction", "Action", "Comédie", "Thriller", "Aventure", "Drame", "Fantastique", "Policier", "Animation", "Romance", "Horreur", "Histoire")
    val sports = listOf("Football", "Tennis", "Rugby", "Formule 1", "Basket", "Cyclisme")
    val teams = listOf(
        listOf("Ligue 1", "Ligue des champions", "Équipe de France", "PSG", "Marseille", "Lyon", "Lille", "Monaco", "Lens"),
        listOf("Roland-Garros", "Wimbledon", "US Open", "Open d’Australie", "ATP Tour", "WTA Tour"),
        listOf("Top 14", "Six Nations", "XV de France", "Toulouse", "La Rochelle", "Bordeaux-Bègles"),
        listOf("Grands Prix", "Qualifications", "Alpine", "Ferrari", "McLaren", "Mercedes"),
        listOf("NBA", "Euroligue", "Équipe de France", "Bulls", "Lakers", "Celtics"),
        listOf("Tour de France", "Giro", "Vuelta", "Paris-Roubaix"),
    )
    val prefNames = listOf("Pays", "Langue des contenus", "Audio en priorité", "Si cette piste manque", "Titres internationaux", "Qualité vidéo")
    val prefChoices = listOf(
        listOf("France", "Belgique", "Suisse", "Canada", "Luxembourg", "Autre pays"),
        listOf("Français", "Anglais", "Espagnol", "Allemand", "Italien", "Toutes les langues"),
        listOf("Français de France", "Français du Québec", "Version originale", "Anglais", "Selon le programme"),
        listOf("VO sous-titrée en français", "Autre piste française", "Version originale", "Toujours me demander"),
        listOf("Avec le français en tête", "Toutes les langues à égalité", "Priorité aux productions locales"),
        listOf("Meilleure disponible", "4K si disponible", "Full HD", "HD · Débit réduit", "Automatique"),
    )
    val paces = listOf("Un épisode", "En série", "Un film", "Le direct", "Au feeling")
}
