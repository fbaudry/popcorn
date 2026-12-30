package com.popcorn.live.ui.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.user.ViewerProfile
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private val storedFormat = Json { ignoreUnknownKeys = true }

internal fun decodePremiere(text: String?): Premiere? {
    if (text == null || text.length > 32768) return null
    val p = try {
        storedFormat.decodeFromString<Premiere>(text)
    } catch (_: SerializationException) {
        return null
    } catch (_: IllegalArgumentException) {
        return null
    }
    return p.takeIf {
        p.completed && p.theme in PremiereOptions.themeNames.indices &&
            p.prefs.size == PremiereOptions.prefNames.size &&
            p.prefs.indices.all { i -> p.prefs[i] in PremiereOptions.prefChoices[i].indices } &&
            p.channels.distinct().size == p.channels.size && p.channels.size <= 4 &&
            p.sports.all { i -> i in PremiereOptions.sports.indices } &&
            p.clubs.keys.all { i -> i in p.sports } && p.genres.values.all { level -> level in -1..2 } &&
            p.pace in PremiereOptions.paces && p.surprise in 0..100 && p.history.size <= 12 && p.ratings.size <= 120
    }
}

/** Scoped to a single account and library. A draft can outlive Activity recreation, never a profile switch. */
internal class PremiereSession(
    saved: String?,
    private val persist: (String) -> Unit,
) {
    var selection by mutableStateOf(decodePremiere(saved))
        private set
    var flow by mutableStateOf<PremiereFlow?>(null)
        private set

    fun open(profile: ViewerProfile?, review: Boolean = false) {
        if (flow != null || (!review && selection != null)) return
        val current = selection ?: Premiere(name = "Invité", mysteryEnabled = false)
        flow = PremiereFlow(
            profile?.let { current.copy(name = it.name, theme = it.theme.ordinal) } ?: current,
            reviewing = review && selection != null,
        )
    }

    fun save(choice: Premiere) {
        if (choice == selection) return
        persist(storedFormat.encodeToString(choice))
        selection = choice
    }

    fun finish() { flow = null }

    fun visited(item: MediaItem) {
        val choice = selection?.takeIf { it.learning } ?: return
        val id = item.premiereId()
        save(choice.copy(history = ((choice.history - id) + id).takeLast(12)))
    }
}
