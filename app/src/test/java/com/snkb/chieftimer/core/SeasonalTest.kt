package com.snkb.chieftimer.core

import com.snkb.chieftimer.widget.ClashmasTree
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeasonalTest {
    @Test
    fun winterVillageWindowMatchesDec20To31() {
        assertFalse(WinterVillage.inWindow(LocalDateTime.of(2026, 12, 19, 23, 59)))
        assertTrue(WinterVillage.inWindow(LocalDateTime.of(2026, 12, 20, 0, 0)))
        assertTrue(WinterVillage.inWindow(LocalDateTime.of(2026, 12, 26, 23, 59)))
        assertTrue(WinterVillage.inWindow(LocalDateTime.of(2026, 12, 31, 23, 59)))
        assertFalse(WinterVillage.inWindow(LocalDateTime.of(2027, 1, 1, 0, 0)))

        val zone = ZoneId.of("UTC")
        val inside = ZonedDateTime.of(2026, 12, 22, 12, 0, 0, 0, zone)
        assertEquals(ZonedDateTime.of(2027, 1, 1, 0, 0, 0, 0, zone), WinterVillage.closesAt(inside))
        assertNull(WinterVillage.closesAt(ZonedDateTime.of(2027, 1, 1, 0, 0, 0, 0, zone)))
    }

    @Test
    fun seasonDecorPicksExpectedHolidayDates() {
        assertEquals(Decor.SANTA_HAT, SeasonDecor.forDate(LocalDate.of(2026, 12, 24)))
        assertEquals(Decor.PARTY_HAT, SeasonDecor.forDate(LocalDate.of(2026, 12, 31)))
        assertEquals(Decor.PARTY_HAT, SeasonDecor.forDate(LocalDate.of(2027, 1, 1)))
        assertEquals(Decor.WITCH_HAT, SeasonDecor.forDate(LocalDate.of(2026, 10, 31)))
        assertEquals(Decor.DIYA, SeasonDecor.forDate(LocalDate.of(2026, 11, 8)))
        assertEquals(Decor.LANTERN, SeasonDecor.forDate(LocalDate.of(2026, 2, 17)))
        assertNull(SeasonDecor.forDate(LocalDate.of(2026, 6, 15)))
    }

    @Test
    fun clashmasTreePicksNewestAvailableUpToYear() {
        val years = listOf(2012, 2020, 2024, 2025)
        assertEquals(2025, ClashmasTree.pickYear(years, 2026))
        assertEquals(2024, ClashmasTree.pickYear(years, 2024))
        assertEquals(2020, ClashmasTree.pickYear(years, 2022))
        assertNull(ClashmasTree.pickYear(years, 2010))
    }
}
