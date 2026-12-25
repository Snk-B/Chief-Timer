package com.snkb.chieftimer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoldPassTest {
    private val day = 86_400L

    @Test fun twentyPercentOffTenDaysIsEightDays() {
        assertEquals(8 * day, GoldPassReduction(builderPercent = 20).reduce(10 * day, JobCategory.BUILDER))
    }

    @Test fun builderAndResearchPercentsAreSeparate() {
        val gp = GoldPassReduction(builderPercent = 10, researchPercent = 15)
        assertEquals(90L, gp.reduce(100, JobCategory.BUILDER))
        assertEquals(85L, gp.reduce(100, JobCategory.LAB))
    }

    @Test fun petsAndBuilderBaseAreNotReduced() {
        val gp = GoldPassReduction(20, 20)
        for (c in listOf(JobCategory.PET, JobCategory.BB_BUILDER, JobCategory.STAR_LAB)) assertEquals(1000L, gp.reduce(1000, c))
    }

    @Test fun noGoldPassChangesNothing() {
        assertEquals(12345L, GoldPassReduction.NONE.reduce(12345, JobCategory.BUILDER))
    }

    @Test fun monthKeyIsUtcCalendarMonth() {
        assertEquals("2026-11", GoldPassLogic.monthKey(1_794_000_000L)) // 2026-11-xx
        assertEquals("2026-12", GoldPassLogic.monthKey(java.time.LocalDate.of(2026, 12, 1).atStartOfDay(java.time.ZoneOffset.UTC).toEpochSecond()))
        assertEquals("2026-11", GoldPassLogic.monthKey(java.time.LocalDate.of(2026, 12, 1).atStartOfDay(java.time.ZoneOffset.UTC).toEpochSecond() - 1))
    }

    @Test fun askedOnceAMonth() {
        assertTrue(GoldPassLogic.needsAsk(null, "2026-11", true))
        assertTrue(GoldPassLogic.needsAsk("2026-10", "2026-11", true))
        assertFalse(GoldPassLogic.needsAsk("2026-11", "2026-11", true))
        assertFalse(GoldPassLogic.needsAsk("2026-10", "2026-11", false))
    }

    @Test fun bannerAsksAtDay4And8OnlyForGoldBelowTarget() {
        assertEquals(null, GoldPassLogic.bannerTarget(3, true, 10))
        assertEquals(15, GoldPassLogic.bannerTarget(4, true, 10))
        assertEquals(15, GoldPassLogic.bannerTarget(7, true, 10))
        assertEquals(null, GoldPassLogic.bannerTarget(5, true, 15))
        assertEquals(20, GoldPassLogic.bannerTarget(8, true, 15))
        assertEquals(20, GoldPassLogic.bannerTarget(31, true, 10))
        assertEquals(null, GoldPassLogic.bannerTarget(9, true, 20))
        assertEquals(null, GoldPassLogic.bannerTarget(9, false, 0))
    }

    @Test fun dayOfSeasonIsUtcCalendarDay() {
        assertEquals(1, GoldPassLogic.dayOfSeason(java.time.LocalDate.of(2026, 11, 1).atStartOfDay(java.time.ZoneOffset.UTC).toEpochSecond()))
        assertEquals(30, GoldPassLogic.dayOfSeason(java.time.LocalDate.of(2026, 11, 30).atTime(23, 59).toEpochSecond(java.time.ZoneOffset.UTC)))
    }

    @Test fun guardiansUseBuilderDiscountNotResearch() {
        val gp = GoldPassReduction(builderPercent = 20, researchPercent = 0)
        assertEquals(0.8, gp.factorForGroup('g'), 1e-9)
        assertEquals(1.0, gp.factorForGroup('l'), 1e-9)
        val base = RoadToMax(
            townHall = 18,
            buildings = RoadTotals(),
            heroes = RoadTotals(),
            lab = RoadTotals(),
            pets = RoadTotals(),
            walls = RoadTotals(),
            guardians = RoadTotals(seconds = 1000L, elixir = 10_000L),
        )
        val scaled = base.withGoldPass(gp)
        assertEquals(800L, scaled.guardians.seconds)
        assertEquals(8_000L, scaled.guardians.elixir)
    }
}
