package com.snkb.chieftimer.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JankMeterTest {
    @Test
    fun doesNotSuggestBeforeMinSessions() {
        val meter = JankMeter()
        repeat(2) {
            repeat(25) { meter.frame(dtMs = 40f, refreshMs = 16.67f) }
            meter.endSession()
        }
        assertFalse(meter.shouldSuggest())
    }

    @Test
    fun suggestsAfterRepeatedChoppySessions() {
        val meter = JankMeter()
        repeat(3) {
            repeat(25) { meter.frame(dtMs = 40f, refreshMs = 16.67f) }
            meter.endSession()
        }
        assertTrue(meter.shouldSuggest())
    }

    @Test
    fun ignoresShortSessionsAndSmoothScrolls() {
        val meter = JankMeter()
        repeat(5) {
            repeat(10) { meter.frame(dtMs = 40f, refreshMs = 16.67f) }
            meter.endSession()
        }
        assertFalse(meter.shouldSuggest())

        repeat(4) {
            repeat(30) { meter.frame(dtMs = 16.6f, refreshMs = 16.67f) }
            meter.endSession()
        }
        assertFalse(meter.shouldSuggest())
    }
}
