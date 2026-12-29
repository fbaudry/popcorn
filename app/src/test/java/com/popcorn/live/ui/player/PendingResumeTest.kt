package com.popcorn.live.ui.player

import androidx.media3.common.C
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingResumeTest {
    @Test
    fun shorterReplacementRestartsOnceWhenItsDurationBecomesKnown() {
        val resume = PendingResume(46_583L)

        assertFalse(resume.shouldRestart(C.TIME_UNSET))
        assertFalse(resume.shouldRestart(0L))
        assertTrue(resume.shouldRestart(12_010L))
        assertFalse(resume.shouldRestart(12_010L))
    }

    @Test
    fun validResumeIsNotReappliedOnLaterTimelineChanges() {
        val resume = PendingResume(46_583L)

        assertFalse(resume.shouldRestart(120_000L))
        assertFalse(resume.shouldRestart(12_010L))
    }

    @Test
    fun onlyPositionsAtOrBeyondTheEndRestart() {
        assertFalse(PendingResume(12_009L).shouldRestart(12_010L))
        assertTrue(PendingResume(12_010L).shouldRestart(12_010L))
    }
}
