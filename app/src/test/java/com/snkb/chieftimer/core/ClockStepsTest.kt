package com.snkb.chieftimer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClockStepsTest {
    @Test
    fun stepMapsEachTwelfth() {
        assertEquals(1, ClockSteps.step(0f))
        assertEquals(1, ClockSteps.step(0.08f))
        assertEquals(2, ClockSteps.step(1f / 12f))
        assertEquals(7, ClockSteps.step(0.5f))
        assertEquals(12, ClockSteps.step(0.99f))
        assertEquals(12, ClockSteps.step(1f))
        assertEquals("clock_step_01", ClockSteps.assetName(0f))
        assertEquals("clock_step_12", ClockSteps.assetName(1f))
    }

    @Test
    fun secondsToNextTracksBoundaryAndStopsAtLastTwelfth() {
        assertEquals(102L, ClockSteps.secondsToNext(0f, 1200L))
        assertNull(ClockSteps.secondsToNext(11.5f / 12f, 50L))
        assertNull(ClockSteps.secondsToNext(0.5f, 0L))
    }
}
