package com.snkb.chieftimer.core

import org.junit.Assert.assertEquals
import org.junit.Test

class GemCostTest {
    @Test fun matchesAllSixObservedClashNinjaActiveUpgrades() {
        assertEquals(821, GemCost.forSeconds(479_880L)) // 5d 13h 18m
        assertEquals(548, GemCost.forSeconds(288_420L)) // 3d 8h 7m
        assertEquals(308, GemCost.forSeconds(120_480L)) // 1d 9h 28m
        assertEquals(519, GemCost.forSeconds(268_020L)) // 3d 2h 27m
        assertEquals(798, GemCost.forSeconds(463_860L)) // 5d 8h 51m
        assertEquals(924, GemCost.forSeconds(552_120L)) // 6d 9h 22m
    }

    @Test fun handlesZeroAndShortDurations() {
        assertEquals(0, GemCost.forSeconds(0L))
        assertEquals(1, GemCost.forSeconds(45L))
        assertEquals(20, GemCost.forSeconds(3600L))
        assertEquals(260, GemCost.forSeconds(86_400L))
        assertEquals(1000, GemCost.forSeconds(604_800L))
    }
}
