package com.popcorn.live.ui.live

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RemoteHoldGestureTest {
    @Test
    fun quickReleasePerformsOnlyTheShortAction() = runTest {
        val actions = mutableListOf<String>()
        val hold = RemoteHoldGesture(this, 500L) { testScheduler.currentTime }

        hold.down { actions += "longue" }
        advanceTimeBy(120L)
        hold.up(cancelled = false, onShortPress = { actions += "courte" }, onLongPress = { actions += "longue" })
        advanceTimeBy(500L)

        assertEquals(listOf("courte"), actions)
    }

    @Test
    fun heldKeyPerformsOneLongActionEvenWithRepeatedDownAndRelease() = runTest {
        val actions = mutableListOf<String>()
        val hold = RemoteHoldGesture(this, 500L) { testScheduler.currentTime }

        hold.down { actions += "longue" }
        advanceTimeBy(500L)
        runCurrent()
        hold.longPress { actions += "répétée" }
        hold.down { actions += "répétée" }
        hold.up(cancelled = false, onShortPress = { actions += "courte" }, onLongPress = { actions += "longue" })
        advanceTimeBy(500L)

        assertEquals(listOf("longue"), actions)
    }

    @Test
    fun markedRepeatConsumesThePressBeforeTheTimerRuns() = runTest {
        val actions = mutableListOf<String>()
        val hold = RemoteHoldGesture(this, 500L) { testScheduler.currentTime }

        hold.down { actions += "minuterie" }
        hold.longPress { actions += "longue" }
        hold.longPress { actions += "répétée" }
        assertEquals(listOf("longue"), actions)
        hold.up(cancelled = false, onShortPress = { actions += "courte" }, onLongPress = { actions += "relâchée" })
        advanceTimeBy(600L)

        assertEquals(listOf("longue"), actions)
    }

    @Test
    fun cancelledPressOrDisposedFocusPerformsNoAction() = runTest {
        val actions = mutableListOf<String>()
        val hold = RemoteHoldGesture(this, 500L) { testScheduler.currentTime }

        hold.down { actions += "longue" }
        hold.up(cancelled = true, onShortPress = { actions += "courte" }, onLongPress = { actions += "longue" })
        hold.down { actions += "longue" }
        hold.cancel()
        hold.longPress { actions += "répétée" }
        hold.up(cancelled = false, onShortPress = { actions += "courte" }, onLongPress = { actions += "longue" })
        advanceTimeBy(500L)

        assertEquals(emptyList<String>(), actions)
    }
}
