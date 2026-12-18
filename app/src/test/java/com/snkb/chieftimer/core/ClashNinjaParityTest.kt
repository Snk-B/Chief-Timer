package com.snkb.chieftimer.core

import com.snkb.chieftimer.ui.compactNinja
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClashNinjaParityTest {
    private fun loadBundledMaxData(): MaxData {
        val file = listOf(
            File("src/main/assets/max_data.json"),
            File("app/src/main/assets/max_data.json"),
        ).first { it.exists() }
        return MaxData.fromJson(file.readText())
    }

    @Test fun bundledDataHasSchema3BuildersHutSuperchargeHelpersAndWallCap() {
        val data = loadBundledMaxData()
        assertEquals(3, data.schemaVersion)
        assertEquals(150, data.wallCaps[20])
        assertTrue(data.items.containsKey(1000015)) // Builder's Hut
        assertTrue(data.helpers.containsKey(93000000)) // Apprentice
        assertTrue(data.townHallSteps.size >= 19)

        val monolith = data.items[1000077]
        assertNotNull(monolith)
        assertTrue(monolith!!.superchargeSteps.size >= 2)

        val inferno = data.items[1000027]!!
        assertTrue(inferno.depletesSoon)
        assertEquals(10_800_000L, Math.round(inferno.steps[10].cost * 0.8))
        assertEquals(16_000_000L, Math.round(inferno.steps[11].cost * 0.8))
        assertEquals("5d 19h", DurationFormat.formatStep(Math.round(inferno.steps[10].seconds * 0.8)))
        assertEquals("8d 9h", DurationFormat.formatStep(Math.round(inferno.steps[11].seconds * 0.8)))

        val puppet = data.items[90000000]!!
        assertEquals("Barbarian King", puppet.heroName)
        assertEquals("Common", puppet.rarity)
    }

    @Test fun th19SuperchargeMatchesClashNinja1432MGoldAnd432KDeAt20Percent() {
        val data = loadBundledMaxData()
        val export = VillageExport(
            tag = "#2RYC2UCUJ",
            timestamp = 1797175552L,
            townHallLevel = 19,
            builderHutCount = 5,
            helpers = emptyList(),
            jobs = emptyList(),
            ownedLevels = mapOf(
                1000013 to List(4) { 18 }, // Mortar x4
                1000027 to List(3) { 12 }, // Inferno Tower x3
                1000032 to List(2) { 13 }, // Bomb Tower x2
                1000077 to listOf(5),      // Monolith x1
                1000086 to listOf(2),      // Revenge Tower x1
                1000089 to List(2) { 3 },  // Firespitter x2
                1000102 to List(2) { 2 },  // Super Wizard Tower x2
                1000108 to List(2) { 1 },  // Firecracker Tower x2 (consumes 2 Scattershots)
            ),
            superchargeLevels = mapOf(1000086 to listOf(1)),
        )
        val road = RoadToMaxCalc.compute(data, export)!!.withGoldPass(GoldPassReduction(20, 20))
        assertEquals(143_200_000L, road.supercharge.gold)
        assertEquals(432_000L, road.supercharge.darkElixir)
    }

    @Test fun airDefense9To17At20PercentMatchesClashNinja() {
        val data = loadBundledMaxData()
        val airDef = data.items[1000012]!!
        var cost = 0L
        for (i in 8 until 17) {
            cost += Math.round(airDef.steps[i].cost * 0.8)
        }
        assertEquals(74_560_000L, cost)
    }

    @Test fun walls270Lv15And80Lv16WithCap150At20PercentEquals7384M() {
        val data = loadBundledMaxData()
        val export = VillageExport(
            tag = "#2RYC2UCUJ",
            timestamp = 1797175552L,
            townHallLevel = 19,
            builderHutCount = 5,
            helpers = emptyList(),
            jobs = emptyList(),
            ownedLevels = mapOf(
                1000010 to (List(270) { 15 } + List(80) { 16 }),
            ),
        )
        val road = RoadToMaxCalc.compute(data, export)!!.withGoldPass(GoldPassReduction(20, 20))
        assertEquals(7_384_000_000L, road.walls.goldOrElixir)
        val wallPct = road.costCompletion.walls.done!!
        assertTrue("Expected ~26.3% walls, got $wallPct", wallPct in 0.25..0.28)
    }

    @Test fun helpersGemsMatchApprentice8Lab12Alchemist1() {
        val data = loadBundledMaxData()
        val export = VillageExport(
            tag = "#2RYC2UCUJ",
            timestamp = 1797175552L,
            townHallLevel = 19,
            builderHutCount = 5,
            helpers = listOf(
                Helper(93000000, 8, 0L),
                Helper(93000001, 12, 0L),
                Helper(93000002, 1, 0L),
            ),
            jobs = emptyList(),
            ownedLevels = mapOf(1000015 to List(5) { 1 }),
        )
        val road = RoadToMaxCalc.compute(data, export)!!
        assertEquals(5750L, road.helpers.gems)
    }

    @Test fun targetTownHall19From15IncludesTownHallUpgrades() {
        val data = loadBundledMaxData()
        val export = VillageExport(
            tag = "#TEST",
            timestamp = 1797175552L,
            townHallLevel = 15,
            builderHutCount = 5,
            helpers = emptyList(),
            jobs = emptyList(),
            ownedLevels = mapOf(1000015 to List(5) { 5 }),
        )
        val at15 = RoadToMaxCalc.compute(data, export, targetTownHall = 15)!!
        val at19 = RoadToMaxCalc.compute(data, export, targetTownHall = 19)!!
        assertEquals(0L, at15.townHallUpgrade.seconds)
        assertTrue(at19.townHallUpgrade.seconds > 0L)
        assertTrue(at19.builderWork.seconds > at15.builderWork.seconds)
    }

    @Test fun reEngagementStacksMultiplicativelyWithGoldPass() {
        val reOnly = GoldPassReduction(0, 0, reEngagement = true)
        val both = GoldPassReduction(20, 20, reEngagement = true)
        assertEquals(0.5, reOnly.effectiveFactor(reOnly.builderPercent), 0.001)
        assertEquals(0.4, both.effectiveFactor(both.builderPercent), 0.001)
        assertEquals(60, both.effectivePercent(both.builderPercent))
    }

    @Test fun compactNinjaStripsTrailingZerosLikeClashNinja() {
        assertEquals("224.96M", compactNinja(224_960_000L))
        assertEquals("74.56M", compactNinja(74_560_000L))
        assertEquals("3.2M", compactNinja(3_200_000L))
        assertEquals("4M", compactNinja(4_000_000L))
        assertEquals("7.38B", compactNinja(7_384_000_000L))
        assertEquals("176K", compactNinja(176_000L))
    }
}
