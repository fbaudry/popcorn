package com.popcorn.live.ui.onboarding

import androidx.compose.ui.geometry.Rect
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.player.PremiereAudio
import com.popcorn.live.ui.player.choosePremiereTrack
import com.popcorn.live.user.ProfileTheme
import com.popcorn.live.user.ViewerProfile
import org.junit.Assert.*
import org.junit.Test

class PremiereFlowTest {
    private val defaults = Premiere(name = "Lou")
    private val channels = (51..55).map { LiveChannel(it, "Station", "1", null, "live", null, it) }
    private val sample = MediaItem(1, MediaKind.Series, "Titre A", "a", null, null, null, null, null, null, 0)
    private fun PremiereFlow.keys(vararg commands: String) {
        commands.forEach { action(it, channels) { error("Unexpected exit after $it") } }
    }

    @Test fun adaptivePathClearsOnlyIrrelevantAnswers() {
        val f = PremiereFlow(defaults)
        f.keys("next", "next", "next", "like:0", "like:2", "like:4", "next")
        assertEquals("genres", f.step)
        f.keys("genre:0", "genre:0", "hide", "genre:1", "back")
        assertEquals(mapOf("Science-fiction" to 2, "Action" to -1), f.draft.genres)
        f.keys("next", "sport:0", "team:1", "back", "sport:0")
        assertTrue(f.teamChoices.isEmpty())
        f.keys("team:4", "addSport", "next", "channel:2", "channel:1", "channel:0", "channel:3", "channel:4")
        assertEquals(listOf(53, 52, 51, 54), f.draft.channels)
        assertTrue(f.notice.isNotBlank())
        f.keys("back", "back", "back", "like:2", "like:0")
        assertEquals(listOf("Télévision"), f.draft.interests)
        assertEquals(4, f.draft.channels.size)
        assertTrue(f.draft.clubs.isEmpty() && f.draft.genres.isEmpty())
        f.keys("next", "next")
        assertEquals("pace", f.step)
    }

    @Test fun reviewReturnsToTicketThenPublishesOnlyOnce() {
        val f = PremiereFlow(defaults)
        f.keys("next", "theme:2", "name", "key:É", "key:V", "key:A", "applyName", "next",
            "pref:1", "setPref:2", "next", "like:0", "next", "next", "film:Movies:47", "rate:love")
        assertEquals("love", f.draft.ratings["Movies:47"])
        assertEquals(1, f.draft.prefs[4])
        f.keys("next", "pace:2")
        repeat(14) { f.moveRange(1) }
        assertEquals(100, f.draft.surprise)
        f.keys("next", "skip", "review", "edit:casting", "film:Movies:47", "rate:remove", "next")
        assertEquals("ticket", f.step)
        assertTrue(f.draft.ratings.isEmpty())
        f.keys("next")
        assertEquals("reveal", f.step)
        val results = mutableListOf<Premiere>()
        repeat(2) { f.action("finish", channels) { results += it } }
        assertEquals("Éva", results.single().name)
        assertTrue(results.single().completed)
    }

    @Test fun guestAndLibraryPreferencesRemainIsolatedAndLearningCanBeStopped() {
        var encoded: String? = null
        val viewer = ViewerProfile("a", "Lou", ProfileTheme.NEON)
        val session = PremiereSession(null) { encoded = it }
        session.open(viewer)
        val f = checkNotNull(session.flow)
        f.keys("later", "closeLater", "later")
        f.action("direct", channels, session::save)
        session.finish()
        assertFalse(checkNotNull(decodePremiere(encoded)).mysteryEnabled)
        session.visited(sample)
        assertEquals(listOf("Series:1"), decodePremiere(encoded)?.history)
        val second = PremiereSession(encoded) { encoded = it }
        second.open(viewer)
        assertNull(second.flow)
        second.open(viewer, review = true)
        val edit = checkNotNull(second.flow)
        edit.keys("edit:pace", "learning", "next")
        edit.action("direct", channels, second::save)
        second.visited(sample)
        assertTrue(checkNotNull(decodePremiere(encoded)).history.isEmpty())
        assertNull(decodePremiere("not a JSON object"))
        assertNull(decodePremiere("""{"completed":true,"prefs":[-1]}"""))
        assertNull(PremiereSession(null) {}.selection)
    }

    @Test fun changingTheWelcomeDisplayPreservesLegacyProfilesAndTheirOtherChoices() {
        var stored = """{"name":"Lou","completed":true,"surprise":80,"history":["Series:1"]}"""
        var expected = defaults.copy(completed = true, surprise = 80, history = listOf("Series:1"), mysteryEnabled = true)
        for ((command, enabled) in listOf("posters" to false, "mystery" to true)) {
            val session = PremiereSession(stored) { stored = it }
            session.open(null)
            assertNull(session.flow)
            assertEquals(expected, session.selection)
            session.open(null, review = true)
            val review = checkNotNull(session.flow)
            review.keys("edit:display", command, "next")
            assertEquals(expected, decodePremiere(stored))
            review.action("direct", channels, session::save)
            expected = expected.copy(mysteryEnabled = enabled)
            assertEquals(expected, decodePremiere(stored))
        }
    }

    @Test fun spatialMovesIgnoreZoomAndPreferContinueToSkip() {
        val map = mapOf(
            "left" to Rect(10f, 20f, 126f, 150f), "right" to Rect(160f, 18f, 290f, 151f),
            "skip" to Rect(20f, 180f, 110f, 220f), "next" to Rect(200f, 180f, 320f, 220f),
        )
        assertEquals("next", premiereNeighbor("left", map.getValue("left"), map, 0, 1))
        assertEquals("right", premiereNeighbor("left", map.getValue("left"), map, 1, 0))
        assertNull(premiereNeighbor("right", map.getValue("right"), map, 0, -1))
    }

    @Test fun explicitAudioAndFallbackRespectAvailableTracks() {
        val tracks = listOf(PremiereAudio("ja", "Original"), PremiereAudio("fr-CA", null), PremiereAudio("fr-FR", null))
        assertEquals(2, choosePremiereTrack(tracks, 0, 0).audio)
        assertEquals(1, choosePremiereTrack(tracks, 1, 0).audio)
        assertEquals(0, choosePremiereTrack(tracks, 2, 0).audio)
        assertNull(choosePremiereTrack(tracks.drop(1), 2, 2).audio)
        assertTrue(choosePremiereTrack(tracks, 3, 0).frenchText)
        assertTrue(choosePremiereTrack(tracks, 3, 3).ask)
        assertFalse(choosePremiereTrack(emptyList(), 3, 3).ask)
    }
}
