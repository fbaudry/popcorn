package com.popcorn.live.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveProgrammeTest {
    private val first = LiveProgramme("1", "First", null, 1_000, 2_000)
    private val following = LiveProgramme("2", "Following", null, 2_000, 3_000)
    private val guide = LiveProgrammeGuide(1, listOf(first, following))

    @Test
    fun exactTransitionAdvancesNowAndNeverOffersEndedProgrammes() {
        assertEquals(first, guide.now(1_999))
        assertEquals(following, guide.next(1_999))
        assertEquals(following, guide.now(2_000))
        assertNull(guide.next(2_000))
        assertEquals(listOf(following), guide.upcoming(2_000))
        assertNull(guide.now(3_000))
        assertEquals(emptyList<LiveProgramme>(), guide.upcoming(3_000))
    }

    @Test
    fun gapsDoNotPretendThatTheNextProgrammeIsAlreadyPlaying() {
        val gapped = guide.copy(programmes = listOf(first, following.copy(startAtMillis = 2_500)))
        assertNull(gapped.now(2_100))
        assertEquals("2", gapped.next(2_100)?.id)
    }

    @Test
    fun progressIsClampedAndInvalidDurationIsSafe() {
        assertEquals(0f, first.progressAt(0))
        assertEquals(0.5f, first.progressAt(1_500))
        assertEquals(1f, first.progressAt(4_000))
        assertEquals(0f, first.copy(endAtMillis = 1_000).progressAt(1_000))
        assertEquals(emptyList<LiveProgramme>(), guide.upcoming(0, limit = -1))
    }
}
