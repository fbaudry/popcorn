package com.popcorn.live.ui.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.ui.onboarding.PremiereOptions as Options

internal val stepLabels = linkedMapOf(
    "profile" to "Ton profil", "prefs" to "Langues et lecture", "interests" to "Tes univers",
    "genres" to "Tes genres", "sports" to "Tes sports", "channels" to "Tes chaînes",
    "casting" to "Le casting", "pace" to "Tes habitudes", "display" to "Ton accueil",
)

internal fun Premiere.steps(): List<String> = buildList {
    val fiction = interests.isEmpty() || interests.any { it in listOf("Cinéma", "Séries", "Animés", "Jeunesse", "Divertissement") }
    addAll(listOf("intro", "profile", "prefs", "interests"))
    if (fiction) add("genres")
    if ("Sport" in interests) add("sports")
    if (interests.isEmpty() || interests.any { it in listOf("Télévision", "Sport", "Musique") }) add("channels")
    if (fiction || "Documentaires" in interests) add("casting")
    addAll(listOf("pace", "display", "ticket", "reveal"))
}

private fun <T> List<T>.toggle(value: T) = if (value in this) this - value else this + value

private fun Premiere.toggleInterest(label: String): Premiere {
    val changed = copy(interests = interests.toggle(label))
    val steps = changed.steps()
    return changed.copy(
        sports = sports.takeIf { "sports" in steps }.orEmpty(),
        clubs = clubs.takeIf { "sports" in steps }.orEmpty(),
        channels = channels.takeIf { "channels" in steps }.orEmpty(),
        genres = genres.takeIf { "genres" in steps }.orEmpty(),
        ratings = ratings.takeIf { "casting" in steps }.orEmpty(),
    )
}

internal fun Premiere.withPreference(index: Int, choice: Int): Premiere {
    val values = prefs.toMutableList()
    values[index] = choice
    if (index == 1) {
        if (choice == 0) values[4] = 0 else if (values[4] == 0) values[4] = 1
    }
    return copy(prefs = values)
}

internal fun Premiere.withOpinion(id: String, opinion: String): Premiere {
    val updated = if (opinion == "remove") ratings - id else {
        ((ratings - id).entries.toList().takeLast(119).associate { it.toPair() }) + (id to opinion)
    }
    return copy(ratings = updated)
}

/** A draft belongs to this viewing session. Only an explicit exit publishes its changes. */
internal class PremiereFlow(initial: Premiere, val reviewing: Boolean = false) {
    var draft by mutableStateOf(initial)
        private set
    var step by mutableStateOf(if (reviewing) "ticket" else "intro")
        private set
    var modal by mutableStateOf(if (reviewing) "universe" else "")
        private set
    var focus by mutableStateOf(if (reviewing) "edit:profile" else "next")
    var editing by mutableStateOf(false)
        private set
    var hiding by mutableStateOf(false)
        private set
    var input by mutableStateOf("")
        private set
    var teamChoices by mutableStateOf(emptyList<String>())
        private set
    var batch by mutableIntStateOf(0)
        private set
    var notice by mutableStateOf("")
    var leaving by mutableStateOf(false)
        private set
    var lockedCast by mutableStateOf(emptyList<MediaItem>())
    val route get() = draft.steps()
    val section get() = modal.substringBefore(':')
    val arg get() = modal.substringAfter(':', "")
    private var beforeModal = "next"
    private val lastFocus = mutableMapOf<String, String>()
    private var replaceText = true

    private fun go(target: String) {
        if (step != "display") lastFocus[step] = focus
        modal = ""
        step = target
        hiding = false
        focus = lastFocus[target] ?: when (target) {
            "profile" -> "theme:${draft.theme}"
            "prefs" -> "pref:0"
            "interests" -> "like:0"
            "genres" -> "genre:0"
            "sports" -> "sport:0"
            "channels" -> "channel:0"
            "casting" -> lockedCast.firstOrNull()?.let { "film:${it.premiereId()}" } ?: "next"
            "pace" -> "pace:${Options.paces.indexOf(draft.pace)}"
            "display" -> if (draft.mysteryEnabled) "mystery" else "posters"
            "reveal" -> "finish"
            else -> "next"
        }
    }

    private fun open(request: String, selected: String) {
        if (modal.isEmpty()) beforeModal = focus
        modal = request
        focus = selected
    }

    private fun close() {
        modal = ""
        focus = beforeModal
    }

    private fun editDone() {
        val edited = step
        editing = false
        go("ticket")
        if (reviewing) open("universe", "edit:$edited")
    }

    fun moveRange(direction: Int) {
        draft = draft.copy(surprise = (draft.surprise + direction * 10).coerceIn(0, 100))
    }

    private fun resetCast() {
        batch = 0
        lockedCast = emptyList()
        lastFocus.remove("casting")
    }

    fun action(command: String, channels: List<LiveChannel>, complete: (Premiere) -> Unit) {
        if (leaving) return
        val op = command.substringBefore(':')
        val option = command.substringAfter(':', "")
        val i = option.toIntOrNull() ?: -1
        val old = draft
        fun end() {
            leaving = true
            complete(draft.copy(completed = true))
        }
        when (op) {
            "finish", "direct" -> end()
            "back" -> when {
                modal.isNotEmpty() -> close()
                step == "reveal" -> end()
                hiding -> { hiding = false; focus = "hide" }
                editing -> editDone()
                step == "intro" -> open("later", "direct")
                reviewing && step == "ticket" -> end()
                else -> go(route[route.indexOf(step) - 1])
            }
            "close", "closeLater" -> close()
            "next", "skip", "saveEdit" -> if (editing) editDone() else route.getOrNull(route.indexOf(step) + 1)?.let(::go)
            "review" -> open("review", "edit:profile")
            "later", "bypass" -> open("later", "direct")
            "edit" -> {
                close()
                editing = true
                if (option == "channels" && option !in route) draft = old.copy(interests = old.interests + "Télévision")
                go(option)
            }
            "replay" -> { close(); go("ticket"); focus = "next" }
            "restart" -> { close(); go("intro"); focus = "next" }
            "name" -> {
                input = old.name
                replaceText = true
                open("name", "key:A")
            }
            "key", "space" -> {
                val text = if (replaceText) "" else input
                val letter = when {
                    op == "space" -> " "
                    text.isBlank() || text.endsWith(' ') -> option
                    else -> option.lowercase()
                }
                input = (text + letter).take(15)
                replaceText = false
            }
            "erase", "clear" -> {
                input = if (op == "clear") "" else input.dropLast(1)
                replaceText = false
            }
            "applyName" -> {
                val name = input.trim().replace(Regex("\\s+"), " ")
                if (name.isBlank()) notice = "Entre un prénom pour continuer."
                else { draft = old.copy(name = name); close() }
            }
            "theme" -> draft = old.copy(theme = i)
            "pref" -> open(command, "setPref:${old.prefs[i]}")
            "setPref" -> { draft = old.withPreference(arg.toInt(), i); resetCast(); close() }
            "like" -> { draft = old.toggleInterest(Options.interests[i]); resetCast() }
            "hide" -> hiding = !hiding
            "genre" -> {
                val genre = Options.genres[i]
                val level = old.genres[genre] ?: 0
                val next = if (hiding) { if (level == -1) 0 else -1 } else (level + 1) % 3
                draft = old.copy(genres = if (next == 0) old.genres - genre else old.genres + (genre to next))
                resetCast()
            }
            "sport" -> {
                teamChoices = old.clubs[i].orEmpty()
                if (section == "follows") beforeModal = "sport:$i"
                open(command, "team:0")
            }
            "follows" -> open("follows", "sport:${old.sports.firstOrNull() ?: 0}")
            "team" -> teamChoices = teamChoices.toggle(Options.teams[arg.toInt()][i])
            "addSport", "removeSport" -> {
                val sport = arg.toInt()
                draft = if (op == "addSport") {
                    old.copy(sports = (old.sports + sport).distinct(), clubs = old.clubs + (sport to teamChoices))
                } else old.copy(sports = old.sports - sport, clubs = old.clubs - sport)
                close()
            }
            "channel" -> {
                val id = channels.getOrNull(i)?.streamId ?: return
                if (id !in old.channels && old.channels.size >= 4) {
                    notice = "Quatre chaînes déjà choisies. Retire-en une pour la remplacer."
                } else draft = old.copy(channels = old.channels.toggle(id))
            }
            "shuffle" -> { batch++; lockedCast = emptyList() }
            "film" -> open(command, "rate:love")
            "rate" -> { draft = old.withOpinion(arg, option); close() }
            "pace" -> draft = old.copy(pace = Options.paces[i])
            "posters", "mystery" -> draft = old.copy(mysteryEnabled = op == "mystery")
            "learning" -> draft = old.copy(learning = !old.learning, history = emptyList())
        }
    }
}
