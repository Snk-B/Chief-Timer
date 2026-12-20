package com.snkb.chieftimer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoadToMaxTest {
    // Cannon: up to 2 copies from Town Hall 2; steps to level 1/2/3 need Town Hall 1/2/3. Level 3 is not allowed at TH2.
    // Barbarian (lab): level 1 free, level 2 costs Elixir and needs TH2. King (hero): steps to level 1..2 need TH1.
    // Wall: instant, paid in Gold or Elixir.
    private val data = MaxData.fromJson(
        """{"maxTh":3,"items":{
          "1":{"k":"b","n":[0,0,2,2],"l":[[100,10,0,1],[200,20,0,2],[400,40,0,3]]},
          "2":{"k":"l","n":null,"l":[[0,0,1,1],[1000,500,1,2],[2000,900,1,3]]},
          "3":{"k":"h","n":null,"l":[[10,0,2,1],[20,5,2,1]]},
          "4":{"k":"w","n":[0,10,10,10],"l":[[0,100,3,1],[0,200,3,2]]}
        }}""",
    )

    private fun export(th: Int?, owned: Map<Int, List<Int>>) = VillageExport(
        tag = "#T", timestamp = 0, townHallLevel = th, builderHutCount = 5, helpers = emptyList(), jobs = emptyList(),
        ownedLevels = owned,
    )

    @Test fun unbuiltCopyCostsEveryStepUpToTheTownHallLimit() {
        // TH2: cannons max level 2, 2 allowed. One at level 1, none other: step to 2 (200 s) + a full new build (100 + 200 s).
        val r = RoadToMaxCalc.compute(data, export(2, mapOf(1 to listOf(1))))!!
        assertEquals(200L + 100L + 200L, r.buildings.seconds)
        assertEquals(20L + 10L + 20L, r.buildings.gold)
    }

    @Test fun upgradingCopyCountsAsItsNextLevel() {
        val r = RoadToMaxCalc.compute(data, export(2, mapOf(1 to listOf(2, 2))))!!
        assertEquals(0L, r.buildings.seconds)
    }

    @Test fun labItemsStartFromLevelOneAndSplitByResource() {
        // Not in the export: unlocked at level 1, so only the step to level 2 (TH2) remains.
        val r = RoadToMaxCalc.compute(data, export(2, mapOf(1 to listOf(2, 2))))!!
        assertEquals(1000L, r.lab.seconds)
        assertEquals(500L, r.lab.elixir)
        assertEquals(0L, r.lab.gold)
    }

    @Test fun heroesCountAsBuilderWorkAndUseDarkElixir() {
        val r = RoadToMaxCalc.compute(data, export(2, mapOf(3 to listOf(1), 1 to listOf(2, 2))))!!
        assertEquals(20L, r.heroes.seconds)
        assertEquals(5L, r.heroes.darkElixir)
        assertEquals(20L, r.builderWork.seconds)
    }

    @Test fun wallsAreKeptSeparate() {
        val r = RoadToMaxCalc.compute(data, export(2, mapOf(4 to List(10) { 1 }, 1 to listOf(2, 2))))!!
        assertEquals(10 * 200L, r.walls.goldOrElixir)
        assertEquals(0L, r.buildings.goldOrElixir)
    }

    @Test fun townHallBeyondTheDataIsClampedAndNothingOwnedMeansNoCard() {
        assertNotNull(RoadToMaxCalc.compute(data, export(9, mapOf(1 to listOf(1)))))
        assertNull(RoadToMaxCalc.compute(data, export(2, emptyMap())))
        assertNull(RoadToMaxCalc.compute(data, export(null, mapOf(1 to listOf(1)))))
    }

    @Test fun bundledDataParsesAndIsConsistent() {
        val file = java.io.File("src/main/assets/max_data.json")
        org.junit.Assume.assumeTrue(file.isFile)
        val real = MaxData.fromJson(file.readText())
        org.junit.Assert.assertTrue(real.items.size > 100)
        org.junit.Assert.assertTrue(real.maxTownHall >= 16)
        org.junit.Assert.assertTrue(real.items.values.all { it.steps.isNotEmpty() })
    }

    @Test fun doneIsLevelsOwnedAgainstLevelsAtTheLimit() {
        // TH2 cannons: max level 2, two copies. Both at 2 -> 4 of 4.
        val all = RoadToMaxCalc.compute(data, export(2, mapOf(1 to listOf(2, 2))))!!
        assertEquals(LevelShare(4, 4), all.levels.buildings)
        assertEquals(1.0, all.levels.buildings.done!!, 1e-9)
        // One copy at level 1, the other not built: 1 of 4.
        val some = RoadToMaxCalc.compute(data, export(2, mapOf(1 to listOf(1))))!!
        assertEquals(LevelShare(1, 4), some.levels.buildings)
        assertEquals(0.25, some.levels.buildings.done!!, 1e-9)
    }

    @Test fun anUnlockedTroopYouDoNotHaveCountsAsLevelZero() {
        // Barbarian (lab) is not in the export: 0 of 2 for the share, even though its first step is free.
        val r = RoadToMaxCalc.compute(data, export(2, mapOf(1 to listOf(2, 2))))!!
        assertEquals(LevelShare(0, 2), r.levels.lab)
    }

    @Test fun wallsAreMeasuredByLevelsToo() {
        // 10 walls of 10 allowed at TH2 (max level 2): ten at level 1 is 10 of 20.
        val r = RoadToMaxCalc.compute(data, export(2, mapOf(4 to List(10) { 1 }, 1 to listOf(2, 2))))!!
        assertEquals(0.5, r.levels.walls.done!!, 1e-9)
    }

    @Test fun overallJoinsEveryGroupAndStaysInRange() {
        val r = RoadToMaxCalc.compute(data, export(2, mapOf(1 to listOf(1))))!!
        assertTrue(r.overallDone!! in 0.0..1.0)
    }

    @Test fun percentagesAreWeightedByUpgradeTime() {
        // Two cannons need (100 + 200) s each = 600 s. One at level 1, one unbuilt: 500 s left, so 100/600 done
        // (by levels it would be 1 of 4 = 25%: the long steps weigh more than the short ones).
        val r = RoadToMaxCalc.compute(data, export(2, mapOf(1 to listOf(1))))!!
        assertEquals(WorkShare(600, 500), r.work.buildings)
        assertEquals(100.0 / 600, r.work.buildings.done!!, 1e-9)
        // Walls have no timer: weighted by what they cost (10 walls x 300), ten at level 1 leave 2000 of 3000.
        val w = RoadToMaxCalc.compute(data, export(2, mapOf(4 to List(10) { 1 }, 1 to listOf(2, 2))))!!
        assertEquals(WorkShare(3000, 2000), w.work.walls)
        // The overall figure is the time done across the timed groups only (walls left out): 600 + 1000 + 30 s in total.
        assertEquals(100.0 / 1630, r.overallDone!!, 1e-9)
    }

    @Test fun anUpgradeInProgressIsNotDoneYet() {
        // The export says level 1 with a timer, which ownedLevels reports as 2; Road to max keeps it at level 1 with the next level still to do.
        val e = export(2, mapOf(1 to listOf(2, 2))).copy(upgradingLevels = mapOf(1 to listOf(1)))
        val r = RoadToMaxCalc.compute(data, e)!!
        assertEquals(200L, r.buildings.seconds)
        assertEquals(LevelShare(3, 4), r.levels.buildings)
    }

    @Test fun heroesShowLevelsDoneAndTrapsAreTheirOwnGroup() {
        val h = RoadToMaxCalc.compute(data, export(2, mapOf(3 to listOf(1), 1 to listOf(2, 2))))!!
        // King: 1 of 2 levels done on the card; by time (10 of 30 s) for the overall figure.
        assertEquals(WorkShare(2, 1), h.work.heroes)
        assertEquals(WorkShare(30, 20), h.work.heroTime)
        val withTraps = MaxData.fromJson("""{"maxTh":3,"items":{
          "1":{"k":"b","n":[0,0,2,2],"l":[[100,10,0,1],[200,20,0,2]]},
          "12000000":{"k":"b","c":"p","n":null,"l":[[50,5,0,1],[60,6,0,2]]}
        }}""")
        val t = RoadToMaxCalc.compute(withTraps, export(2, mapOf(1 to listOf(2, 2), 12000000 to listOf(1))))!!
        assertEquals(60L, t.traps.seconds)
        assertEquals(0L, t.buildings.seconds)
        assertEquals(WorkShare(110, 60), t.work.traps)
    }

    @Test fun laboratoryItemsSplitAndEquipmentIsPaidInOre() {
        val d = MaxData.fromJson("""{"maxTh":3,"items":{
          "4000000":{"k":"l","c":"a","n":null,"l":[[0,0,1,1],[100,10,1,1],[200,20,1,2]]},
          "4000051":{"k":"l","c":"a","n":null,"l":[[0,0,2,1],[50,5,2,1]]},
          "26000000":{"k":"l","c":"a","n":null,"l":[[0,0,1,1],[60,6,1,1],[70,7,1,3]]},
          "90000000":{"k":"e","c":"a","n":null,"l":[[0,0,6,1],[0,120,6,1,30,5],[0,200,6,2]]}
        }}""")
        val e = export(3, mapOf(4000000 to listOf(1), 4000051 to listOf(1), 26000000 to listOf(2), 90000000 to listOf(1)))
        val r = RoadToMaxCalc.compute(d, e)!!
        assertEquals(RoadTotals(seconds = 300, elixir = 30), r.troops)
        assertEquals(RoadTotals(seconds = 50, darkElixir = 5), r.siege)
        assertEquals(RoadTotals(seconds = 70, elixir = 7), r.spells)
        assertEquals(RoadTotals(seconds = 420, elixir = 37, darkElixir = 5), r.lab)
        // Equipment: ore, no timer; level 1 -> 3 costs 120 shiny + 30 glowy + 5 starry, then 200 shiny.
        assertEquals(RoadTotals(shinyOre = 320, glowyOre = 30, starryOre = 5), r.equipment)
        assertEquals(LevelShare(1, 3), r.levels.equipment)
        assertEquals(1.0 / 3, r.work.equipment.done!!, 1e-9)
    }

    @Test fun overallExcludesWallsWhenRequested() {
        val r = RoadToMax(
            townHall = 16,
            buildings = RoadTotals(),
            heroes = RoadTotals(),
            lab = RoadTotals(),
            pets = RoadTotals(),
            walls = RoadTotals(goldOrElixir = 1000L),
            work = RoadWork(
                buildings = WorkShare(10, 0),
                labTime = WorkShare(10, 0),
                walls = WorkShare(10, 10),
            ),
        )
        assertEquals(1.0, r.overallDone(includeWalls = false)!!, 1e-9)
        assertEquals(2.0 / 3.0, r.overallDone(includeWalls = true)!!, 1e-9)
    }

    @Test fun groupsWithNothingToDoHaveNoShare() {
        assertEquals(null, LevelShare().done)
        assertEquals(0.5, LevelShare(50, 100).done!!, 1e-9)
    }

    @Test fun morebuildersNeverBeatTheLongestHero() {
        val r = RoadToMax(2, RoadTotals(seconds = 1000), RoadTotals(seconds = 400), RoadTotals(), RoadTotals(), RoadTotals(), longestHeroSeconds = 300)
        assertEquals(300L, r.builderSeconds(20))   // 1400 / 20 = 70, but the hero needs 300
        assertEquals(700L, r.builderSeconds(2))    // 1400 / 2
        assertEquals(300L, r.heroSeconds(5))
    }

    @Test fun defencesAreTheirOwnGroupAndItemsKeepTheirLevels() {
        val d = MaxData.fromJson(
            """{"maxTh":3,"items":{
              "1":{"k":"b","c":"d","n":[0,0,2,2],"l":[[100,10,0,1],[200,20,0,2],[400,40,0,3]]},
              "5":{"k":"b","c":"r","n":[0,1,1,1],"l":[[10,1,0,1],[20,2,0,2],[40,4,0,3]]}
            }}""",
        )
        val r = RoadToMaxCalc.compute(d, export(3, mapOf(1 to listOf(3, 1), 5 to listOf(3))))!!
        assertEquals(200L + 400L, r.defences.seconds) // the second cannon: level 1 -> 3
        assertEquals(0L, r.buildings.seconds)
        assertEquals(LevelShare(4, 6), r.levels.defences)
        assertEquals(LevelShare(3, 3), r.levels.buildings)
        val cannon = r.items.single { it.id == 1 }
        assertEquals('d', cannon.group)
        assertEquals(listOf(3, 1), cannon.levels)
        assertEquals(2, cannon.levelsLeft)
        assertEquals(1, cannon.lowest)
        assertEquals('b', r.items.single { it.id == 5 }.group)
    }

    @Test fun craftedModulesCountOnlyWithACraftingStation() {
        val d = MaxData.fromJson(
            """{"maxTh":3,"items":{
              "1000097":{"k":"b","c":"d","n":null,"l":[[0,0,0,1]]},
              "9":{"k":"b","c":"c","n":null,"l":[[0,0,0,1],[100,10,0,2],[200,20,0,3]]}
            }}""",
        )
        val without = RoadToMaxCalc.compute(d, export(3, mapOf(1000097 to listOf(0))).copy(ownedLevels = mapOf(7 to listOf(1))))
        assertEquals(0, without?.items?.count { it.group == 'c' } ?: 0)
        val with = RoadToMaxCalc.compute(d, export(3, mapOf(1000097 to listOf(1), 9 to listOf(1))))!!
        assertEquals(100L + 200L, with.crafted.seconds)
        assertEquals(LevelShare(1, 3), with.levels.crafted)
        assertEquals('c', with.items.single { it.id == 9 }.group)
        assertEquals(300L, with.builderWork.seconds)
    }

    @Test fun mergedDefensesSubtractConsumedBaseBuildings() {
        val e = export(
            19,
            mapOf(
                1000085 to listOf(2, 2, 2), // 3 Ricochet Cannons -> 6 Cannons consumed
                1000084 to listOf(3, 3, 3), // 3 Multi-Archer Towers -> 6 Archer Towers consumed
                1000079 to listOf(2),       // 1 Multi-Gear Tower -> 1 Cannon + 1 Archer Tower consumed
                1000102 to listOf(2, 2),    // 2 Super Wizard Towers -> 4 Wizard Towers consumed
                1000009 to listOf(21, 21),  // 2 remaining regular Archer Towers
                1000011 to listOf(17, 13),  // 2 remaining regular Wizard Towers
            ),
        )
        assertEquals(0, RoadToMaxCalc.effectiveHomeCount(1000008, 19, 7, e))
        assertEquals(2, RoadToMaxCalc.effectiveHomeCount(1000009, 19, 9, e))
        assertEquals(2, RoadToMaxCalc.effectiveHomeCount(1000011, 19, 6, e))
        assertEquals(2, RoadToMaxCalc.effectiveHomeCount(1000067, 19, 2, e))
        assertEquals(0, RoadToMaxCalc.effectiveHomeCount(1000031, 19, 1, e))

        val withFirecrackers = export(
            19,
            mapOf(
                1000085 to listOf(2, 2, 2),
                1000084 to listOf(3, 3, 3),
                1000079 to listOf(2),
                1000108 to listOf(1, 1), // 2 Firecracker Towers -> 2 Archer Towers + 2 Scattershots consumed
            ),
        )
        assertEquals(0, RoadToMaxCalc.effectiveHomeCount(1000009, 19, 9, withFirecrackers))
        assertEquals(0, RoadToMaxCalc.effectiveHomeCount(1000067, 19, 2, withFirecrackers))
    }

    @Test fun builderBaseWallAndLateUnlockTroopsAreTracked() {
        val d = MaxData.fromJson(
            """{"maxTh":19,"items":{
              "1000033":{"k":"B","c":"w","n":[0,10,20],"l":[[0,0,4,2],[0,2000,4,3],[0,10000,4,4]],"nm":"Wall"},
              "4000070":{"k":"S","c":"a","n":null,"l":[[0,0,5,7],[0,0,5,7],[0,0,5,7],[1000,500000,5,7],[2000,800000,5,8]],"nm":"Hog Glider"}
            }}""",
        )
        val e = export(12, mapOf(1000034 to listOf(8), 1000033 to listOf(1, 2), 4000070 to listOf(3)))
        val bb = RoadToMaxCalc.computeBuilderBase(d, e)!!
        assertEquals(1, bb.items.count { it.group == 'w' && it.id == 1000033 })
        assertTrue(bb.walls.builderGold > 0L)
        assertTrue(bb.starLab.seconds > 0L)
        val hog = bb.items.single { it.id == 4000070 }
        assertEquals(5, hog.maxLevel)
        assertEquals(listOf(3), hog.levels)
        assertEquals(2, hog.levelsLeft)
    }
}
