package com.snkb.chieftimer.core

import com.snkb.chieftimer.online.WarView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WarWidgetModelTest {
    @Test
    fun unusedLineFormatsOverflow() {
        assertEquals("", WarWidgetLogic.unusedLine(emptyList()))
        assertEquals("Alice, Bob", WarWidgetLogic.unusedLine(listOf("Alice", "Bob")))
        assertEquals("Alice, Bob, Cara +2", WarWidgetLogic.unusedLine(listOf("Alice", "Bob", "Cara", "Dan", "Eve")))
    }

    @Test
    fun buildSeparatesMyAttacksAndComputesStarShare() {
        val myAtk = WarView.AttackLine(true, "Me", "Opp1", 3, 100.0, 1)
        val otherAtk = WarView.AttackLine(true, "Mate", "Opp2", 2, 85.0, 2)
        val defAtk = WarView.AttackLine(false, "Opp1", "Me", 1, 55.0, 3)
        val stats = WarView.Stats(
            warId = "w1",
            cwl = false,
            day = 0,
            days = 0,
            phase = WarView.Phase.IN_WAR,
            startAt = 100L,
            endAt = 200L,
            outcome = null,
            us = WarView.Side("Us", 5, 92.5, 2),
            them = WarView.Side("Them", 1, 55.0, 1),
            teamSize = 5,
            attacksPerMember = 2,
            inLineup = true,
            myAttacks = listOf(myAtk),
            seasonStars = null,
            attacks = listOf(defAtk, otherAtk, myAtk),
            unusedMembers = listOf("Me", "Mate", "Third"),
        )
        val info = WarWidgetLogic.build(stats)
        assertTrue(info.hasMe)
        assertEquals(1, info.myUsed)
        assertEquals(1, info.myLeft)
        assertEquals(3, info.myBestStars)
        assertEquals(100, info.myBestPercent)
        assertEquals(5f / 6f, info.starShare, 0.001f)
        assertEquals(listOf(myAtk), info.myAttacks)
        assertEquals(listOf(defAtk, otherAtk), info.others)
        assertEquals(listOf("Me", "Mate", "Third"), info.unused)
    }
}
