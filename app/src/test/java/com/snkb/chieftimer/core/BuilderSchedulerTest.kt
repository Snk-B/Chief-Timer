package com.snkb.chieftimer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuilderSchedulerTest {
    @Test fun greedyLptBalancesParallelChainsAndReportsBottleneck() {
        val chains = listOf(
            BuilderScheduler.UpgradeChain(1, "Minion Prince", 58, 100_000L),
            BuilderScheduler.UpgradeChain(2, "Barbarian King", 46, 80_000L),
            BuilderScheduler.UpgradeChain(3, "Archer Queen", 42, 60_000L),
            BuilderScheduler.UpgradeChain(4, "Grand Warden", 34, 40_000L),
            BuilderScheduler.UpgradeChain(5, "Royal Champion", 30, 30_000L),
        )
        val res = BuilderScheduler.schedule(chains, builders = 5)
        assertEquals(5, res.effectiveBuilders)
        assertEquals(100_000L, res.makespanSeconds)
        assertEquals("Minion Prince", res.bottlenecks.first().label)
        assertTrue(res.balancePercent in 60.0..65.0)
    }

    @Test fun goblinAddsOneExtraLaneUpToChainCount() {
        val chains = listOf(
            BuilderScheduler.UpgradeChain(1, "A", 1, 100L),
            BuilderScheduler.UpgradeChain(2, "B", 1, 100L),
        )
        val res = BuilderScheduler.schedule(chains, builders = 1, includeGoblin = true)
        assertEquals(2, res.effectiveBuilders)
        assertEquals(100L, res.makespanSeconds)
        assertEquals(100.0, res.balancePercent, 0.01)
    }
}
