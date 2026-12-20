package com.snkb.chieftimer.core

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WinterVillageTest {
    private val zone = ZoneId.of("UTC")

    @Test
    fun windowRunsDecember20Through31() {
        assertFalse(WinterVillage.inWindow(ZonedDateTime.of(2026, 12, 19, 23, 59, 59, 0, zone)))
        assertTrue(WinterVillage.inWindow(ZonedDateTime.of(2026, 12, 20, 0, 0, 0, 0, zone)))
        assertTrue(WinterVillage.inWindow(ZonedDateTime.of(2026, 12, 27, 12, 0, 0, 0, zone)))
        assertTrue(WinterVillage.inWindow(ZonedDateTime.of(2026, 12, 31, 23, 59, 59, 0, zone)))
        assertFalse(WinterVillage.inWindow(ZonedDateTime.of(2027, 1, 1, 0, 0, 0, 0, zone)))
    }

    @Test
    fun closesAtRollsOverToNextYearJan1() {
        val dec31 = ZonedDateTime.of(2026, 12, 31, 18, 0, 0, 0, zone)
        assertEquals(ZonedDateTime.of(2027, 1, 1, 0, 0, 0, 0, zone), WinterVillage.closesAt(dec31))
        assertNull(WinterVillage.closesAt(ZonedDateTime.of(2027, 1, 1, 0, 0, 0, 0, zone)))
    }
}
