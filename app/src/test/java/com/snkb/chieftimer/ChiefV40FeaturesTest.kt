package com.snkb.chieftimer

import com.snkb.chieftimer.core.BobKind
import com.snkb.chieftimer.core.BobPlanner
import com.snkb.chieftimer.core.BoostType
import com.snkb.chieftimer.core.BoostUse
import com.snkb.chieftimer.core.ExportParser
import com.snkb.chieftimer.core.GameIds
import com.snkb.chieftimer.core.Helper
import com.snkb.chieftimer.core.HelperLinks
import com.snkb.chieftimer.core.HelperRole
import com.snkb.chieftimer.core.Job
import com.snkb.chieftimer.core.JobCategory
import com.snkb.chieftimer.core.JobSource
import com.snkb.chieftimer.core.TimerEngine
import com.snkb.chieftimer.core.LevelShare
import com.snkb.chieftimer.core.MaxData
import com.snkb.chieftimer.core.MaxItem
import com.snkb.chieftimer.core.MaxStep
import com.snkb.chieftimer.core.NameMap
import com.snkb.chieftimer.core.OreLeague
import com.snkb.chieftimer.core.ParseResult
import com.snkb.chieftimer.core.RoadLevels
import com.snkb.chieftimer.core.RoadToMax
import com.snkb.chieftimer.core.RoadToMaxCalc
import com.snkb.chieftimer.core.RoadTotals
import com.snkb.chieftimer.core.StrategyPlanner
import com.snkb.chieftimer.core.VillageExport
import com.snkb.chieftimer.data.QueuedUpgrade
import com.snkb.chieftimer.data.UpgradeQueueStore
import com.snkb.chieftimer.ui.quantizeProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ChiefV40FeaturesTest {

    // ---- ExportParser collection parsing ----

    @Test fun collectionParsingExcludesGemBoxFromObstacleCapAndParsesCollectibles() {
        val raw = """
            {
              "tag": "#COL",
              "timestamp": 1000,
              "buildings": [{"data": 1000001, "lvl": 16, "cnt": 1}],
              "obstacles": [
                {"data": 8000000, "cnt": 20},
                {"data": 8000001, "cnt": 24},
                {"data": 8000030, "cnt": 1}
              ],
              "obstacles2": [{"data": 8000050, "cnt": 5}],
              "decos": [{"data": 18000000, "cnt": 3}],
              "decos2": [{"data": 18000050, "cnt": 2}],
              "skins": [1, 2],
              "skins2": [3],
              "sceneries": [10],
              "sceneries2": [11, 12],
              "house_parts": [1, 2, 3, 4],
              "buildings2": [
                {"data": 1000034, "lvl": 9},
                {"data": 1000038, "lvl": 10},
                {"data": 1000033, "lvl": 7, "cnt": 3},
                {"data": 1000033, "lvl": 8, "cnt": 2, "timer": 120}
              ]
            }
        """.trimIndent()

        val export = (ExportParser.parse(raw) as ParseResult.Success).export
        val col = export.collection
        assertTrue(col.hasGemBox)
        assertEquals(44, col.homeObstacleCount)
        assertFalse(col.isObstacleSpawnBlocked)
        assertEquals(5, col.bbObstacleCount)
        assertEquals(4, col.distinctObstacleTypes)
        assertEquals(5, col.decoCount)
        assertEquals(3, col.skinCount)
        assertEquals(3, col.sceneryCount)
        assertEquals(4, col.housePartCount)
        assertEquals(10, col.gemMineLevel)
        assertEquals(listOf(7, 7, 7, 9, 9), col.bbWallLevels)

        // Adding one more regular obstacle reaches the 45-obstacle spawn cap.
        val blockedRaw = raw.replace(""""cnt": 24""", """"cnt": 25""")
        val blocked = (ExportParser.parse(blockedRaw) as ParseResult.Success).export
        assertEquals(45, blocked.collection.homeObstacleCount)
        assertTrue(blocked.collection.isObstacleSpawnBlocked)
    }

    // ---- RoadToMaxCalc: Guardians, Builder Base totals & categories ----

    @Test fun guardiansMapToDedicatedGroupAndCountInBuilderWorkAndOverallDone() {
        val data = MaxData.fromJson(
            """{"maxTh":18,"items":{
              "1000008":{"k":"b","c":"d","n":null,"l":[[100,10,0,1],[200,20,0,2]]},
              "107000001":{"k":"b","c":"p","n":null,"l":[[300,30,0,18],[400,40,0,18]]}
            }}""",
        )
        val export = VillageExport(
            tag = "#G",
            timestamp = 1000L,
            townHallLevel = 18,
            builderHutCount = 5,
            helpers = emptyList(),
            jobs = emptyList(),
            ownedLevels = mapOf(1000008 to listOf(2), 107000001 to listOf(1)),
        )
        val road = RoadToMaxCalc.compute(data, export)!!
        assertEquals(400L, road.guardians.seconds)
        assertEquals(40L, road.guardians.gold)
        assertEquals(0L, road.buildings.seconds)
        assertEquals(0L, road.traps.seconds)
        assertEquals(400L, road.builderWork.seconds)
        assertEquals(LevelShare(1, 2), road.levels.guardians)
        assertEquals('g', road.items.single { it.id == 107000001 }.group)
        // Overall timed work: Defence (300/300 done) + Guardian (300/700 done) = 600 / 1000.
        assertEquals(0.6, road.overallDone!!, 1e-9)
    }

    @Test fun roadTotalsAccumulateAndScaleBuilderGoldAndBuilderElixir() {
        val stepGold = MaxStep(seconds = 100L, cost = 5_000L, resource = 4, townHall = 5)
        val stepElixir = MaxStep(seconds = 200L, cost = 8_000L, resource = 5, townHall = 5)
        val totals = RoadTotals().add(stepGold).add(stepElixir)
        assertEquals(300L, totals.seconds)
        assertEquals(5_000L, totals.builderGold)
        assertEquals(8_000L, totals.builderElixir)
        assertEquals(0L, totals.gold)
        assertEquals(0L, totals.elixir)

        val doubled = totals + totals
        assertEquals(10_000L, doubled.builderGold)
        assertEquals(16_000L, doubled.builderElixir)

        val discounted = totals.scaled(20)
        assertEquals(240L, discounted.seconds)
        assertEquals(4_000L, discounted.builderGold)
        assertEquals(6_400L, discounted.builderElixir)
    }

    @Test fun computeBuilderBaseSplitsCategoriesAndTracksWallLevels() {
        val data = MaxData.fromJson(
            """{"maxTh":10,"items":{
              "1000038":{"k":"B","c":"r","n":null,"l":[[100,100,5,1],[200,200,5,2]]},
              "1000041":{"k":"B","c":"d","n":null,"l":[[150,150,4,1],[250,250,4,2]]},
              "12000010":{"k":"B","c":"p","n":null,"l":[[50,50,4,1],[60,60,4,2]]},
              "28000003":{"k":"M","c":"a","n":null,"l":[[0,0,5,1],[300,300,5,2],[500,500,5,3]]},
              "4000031":{"k":"S","c":"a","n":null,"l":[[0,0,5,1],[400,400,5,2]]}
            }}""",
        )
        val raw = """
            {
              "tag": "#BB",
              "timestamp": 1000,
              "buildings": [{"data": 1000001, "lvl": 12}],
              "buildings2": [
                {"data": 1000034, "lvl": 2},
                {"data": 1000038, "lvl": 1},
                {"data": 1000041, "lvl": 1},
                {"data": 1000033, "lvl": 1, "cnt": 4},
                {"data": 1000033, "lvl": 2, "cnt": 2}
              ],
              "traps2": [{"data": 12000010, "lvl": 1}],
              "heroes2": [{"data": 28000003, "lvl": 2}],
              "units2": [{"data": 4000031, "lvl": 1}]
            }
        """.trimIndent()
        val export = (ExportParser.parse(raw) as ParseResult.Success).export
        val bb = RoadToMaxCalc.computeBuilderBase(data, export)!!
        assertEquals(2, bb.builderHall)
        assertEquals(RoadTotals(seconds = 200L, builderElixir = 200L), bb.buildings)
        assertEquals(RoadTotals(seconds = 250L, builderGold = 250L), bb.defences)
        assertEquals(RoadTotals(seconds = 60L, builderGold = 60L), bb.traps)
        // BH2 caps hero at maxLevel 2 (steps at TH <= 2), so hero at lvl 2 is maxed for BH2!
        assertEquals(RoadTotals(), bb.heroes)
        assertEquals(RoadTotals(seconds = 400L, builderElixir = 400L), bb.starLab)
        assertEquals(510L, bb.masterBuilderWork.seconds)
        // 4 walls at lvl 1 + 2 walls at lvl 2 = 8 of 12 possible levels at BH2.
        assertEquals(LevelShare(have = 8, max = 12), bb.wallLevels)
        assertNotNull(bb.overallDone)
    }

    // ---- StrategyPlanner: Prospector, Gem Economy, CWL Medals ----

    @Test fun prospectorHelperParsesCleanlyAndReducesOreDays() {
        val raw = """
            {
              "tag": "#PRO",
              "timestamp": 5000,
              "buildings": [{"data": 1000001, "lvl": 16}],
              "helpers": [
                {"data": 93000000, "lvl": 8, "helper_cooldown": 100},
                {"data": 93000003, "lvl": 2, "helper_cooldown": 0}
              ]
            }
        """.trimIndent()
        val export = (ExportParser.parse(raw) as ParseResult.Success).export
        val statuses = StrategyPlanner.helperStatuses(export, now = 5000L)
        val prospector = statuses.firstOrNull { it.role == HelperRole.PROSPECTOR }
        assertNotNull(prospector)
        assertEquals(GameIds.HELPER_PROSPECTOR, prospector!!.dataId)
        assertEquals(2, prospector.level)
        assertTrue(prospector.isReady)

        val without = StrategyPlanner.estimateOreDays(
            neededShiny = 10_000,
            neededGlowy = 1_200,
            neededStarry = 60,
            league = OreLeague.TITAN,
            warsPerWeek = 2,
            includeProspector = false,
        )
        val withProspector = StrategyPlanner.estimateOreDays(
            neededShiny = 10_000,
            neededGlowy = 1_200,
            neededStarry = 60,
            league = OreLeague.TITAN,
            warsPerWeek = 2,
            includeProspector = true,
        )
        assertTrue(withProspector.daysForShiny < without.daysForShiny)
        assertTrue(withProspector.daysForGlowy < without.daysForGlowy)
        assertTrue(withProspector.daysForStarry < without.daysForStarry)
        assertTrue(withProspector.totalDays < without.totalDays)
    }

    @Test fun gemEconomyAnalysisComputesMineIncomeWithClockTowerAndHelperCosts() {
        val raw = """
            {
              "tag": "#GEM",
              "timestamp": 1000,
              "buildings": [{"data": 1000001, "lvl": 16}],
              "buildings2": [
                {"data": 1000038, "lvl": 10},
                {"data": 1000039, "lvl": 10}
              ],
              "helpers": [
                {"data": 93000000, "lvl": 8, "helper_cooldown": 0},
                {"data": 93000001, "lvl": 11, "helper_cooldown": 0},
                {"data": 93000002, "lvl": 6, "helper_cooldown": 0}
              ]
            }
        """.trimIndent()
        val export = (ExportParser.parse(raw) as ParseResult.Success).export
        val report = StrategyPlanner.gemEconomyAnalysis(export)
        assertEquals(10, report.gemMineLevel)
        assertEquals(5.04, report.baseGemsPerDay, 1e-6)
        // CT lvl 10: 32m boost -> 288m saved/day = 20% bonus -> 5.04 * 1.2 = 6.048/day -> 181/month.
        assertEquals(6.048, report.gemsPerDayWithClockTower, 1e-6)
        assertEquals(181, report.gemsPerMonth)
        assertEquals(0, report.gemsLeftApprentice)
        assertEquals(1000, report.gemsLeftLabAssistant)
        assertEquals(1500, report.gemsLeftAlchemist)
        assertEquals(2500, report.totalHelperGemsLeft)
        assertEquals(HelperRole.LAB_ASSISTANT, report.nextBestRole)
        assertEquals(1000, report.nextBestCostGems)

        val emptyReport = StrategyPlanner.gemEconomyAnalysis(null)
        assertNull(emptyReport.gemMineLevel)
        assertEquals(0.0, emptyReport.baseGemsPerDay, 1e-9)
        assertEquals(0, emptyReport.gemsPerMonth)
        assertEquals(HelperRole.LAB_ASSISTANT, emptyReport.nextBestRole)
        assertEquals(0, emptyReport.nextBestCostGems)
    }

    @Test fun analyzeCwlMedalsIdentifiesUpgradesBeatingFourBuilderPotions() {
        val longSec = 10L * 86_400L // 240h > 5 * 36h = 180h
        val shortSec = 4L * 86_400L // 96h <= 180h
        val data = MaxData(
            maxTownHall = 17,
            items = mapOf(
                1000014 to MaxItem('b', null, listOf(MaxStep(longSec, 20_000_000L, 0, 17)), category = 'd'),
                1000008 to MaxItem('b', null, listOf(MaxStep(shortSec, 10_000_000L, 0, 17)), category = 'd'),
                4000008 to MaxItem('l', null, listOf(MaxStep(longSec, 15_000_000L, 1, 17)), category = 'a'),
            ),
        )
        val road = RoadToMax(
            townHall = 17,
            buildings = RoadTotals(),
            heroes = RoadTotals(),
            lab = RoadTotals(),
            pets = RoadTotals(),
            walls = RoadTotals(),
            levels = RoadLevels(),
            items = listOf(
                com.snkb.chieftimer.core.RoadItem(1000014, 'd', listOf(0), maxLevel = 1, name = "Eagle Artillery"),
                com.snkb.chieftimer.core.RoadItem(1000008, 'd', listOf(0), maxLevel = 1, name = "Cannon"),
                com.snkb.chieftimer.core.RoadItem(4000008, 'l', listOf(0), maxLevel = 1, name = "Dragon"),
            ),
        )
        val report = StrategyPlanner.analyzeCwlMedals(
            road = road,
            data = data,
            names = NameMap(mapOf(1000014 to "Eagle Artillery", 1000008 to "Cannon")),
            builders = 5,
        )
        assertEquals(5, report.builders)
        assertEquals(180L * 3600L, report.fourPotionsTotalBuilderSec)
        assertEquals(1, report.candidates.size)
        val candidate = report.candidates.single()
        assertEquals(1000014, candidate.id)
        assertEquals("Eagle Artillery", candidate.name)
        assertEquals(1, candidate.targetLevel)
        assertEquals(60L, candidate.hoursSavedVsPotions)

        val empty = StrategyPlanner.analyzeCwlMedals(null, data, NameMap(emptyMap()), builders = 5)
        assertTrue(empty.candidates.isEmpty())
    }

    // ---- UpgradeQueueStore.filterRemaining ----

    @Test fun filterRemainingDropsInProgressAndCompletedUpgradesWhileRespectingCopyCount() {
        val queue = listOf(
            // Currently upgrading (job lvl 10 -> target 11): should be dropped.
            QueuedUpgrade(id = 1000008, targetLevel = 11, name = "Cannon", cost = 1_000L, resource = 0, seconds = 3600L),
            // Already owned at target level (1 copy at 15): first queued item dropped, second kept!
            QueuedUpgrade(id = 1000009, targetLevel = 15, name = "Archer Tower", cost = 2_000L, resource = 0, seconds = 7200L),
            QueuedUpgrade(id = 1000009, targetLevel = 15, name = "Archer Tower", cost = 2_000L, resource = 0, seconds = 7200L),
            // Not started and owned level is below target: should be kept.
            QueuedUpgrade(id = 1000011, targetLevel = 16, name = "Wizard Tower", cost = 3_000L, resource = 0, seconds = 10800L),
        )
        val export = VillageExport(
            tag = "#Q",
            timestamp = 1000L,
            townHallLevel = 15,
            builderHutCount = 5,
            helpers = emptyList(),
            jobs = listOf(
                Job(JobCategory.BUILDER, JobSource.BUILDING, dataId = 1000008, currentLevel = 10, remainingAtT0 = 1800L, helperLinked = false),
            ),
            ownedLevels = mapOf(
                1000008 to listOf(11),
                1000009 to listOf(15, 14),
                1000011 to listOf(15),
            ),
        )

        val remaining = UpgradeQueueStore.filterRemaining(queue, export)
        assertEquals(2, remaining.size)
        assertEquals(listOf(1000009, 1000011), remaining.map { it.id })
        assertEquals(listOf(15, 16), remaining.map { it.targetLevel })
        assertTrue(UpgradeQueueStore.filterRemaining(emptyList(), export).isEmpty())
    }

    // ---- Performance & Caching Invariants ----

    @Test fun exportParserCacheReturnsSameSuccessInstanceForIdenticalJson() {
        val rawA = """{"tag":"#CACHE1","timestamp":1234,"buildings":[{"data":1000001,"lvl":16}]}"""
        val rawB = """{"tag":"#CACHE2","timestamp":1235,"buildings":[{"data":1000001,"lvl":15}]}"""
        val first = ExportParser.parse("  $rawA  ") as ParseResult.Success
        val second = ExportParser.parse(rawA) as ParseResult.Success
        val other = ExportParser.parse(rawB) as ParseResult.Success
        assertSame(first, second)
        assertSame(first.export, second.export)
        assertNotSame(first.export, other.export)
    }

    @Test fun quantizeProgressPreservesBoundariesAndBucketsMidValues() {
        assertEquals(0f, quantizeProgress(0f), 1e-6f)
        assertEquals(0f, quantizeProgress(0.001f), 1e-6f)
        assertEquals(0.5f, quantizeProgress(0.5015f), 1e-6f)
        assertEquals(1f, quantizeProgress(0.9995f), 1e-6f)
        assertEquals(1f, quantizeProgress(1.2f), 1e-6f)
    }

    // ---- CT3.3 Ports: BobPlanner & Clock Tower Potion ----

    @Test fun bobPlannerTracksSpecificGearUpsBestPicksAndHeroSplit() {
        val raw = """
            {
              "tag": "#BOB",
              "timestamp": 1000,
              "buildings": [
                {"data": 1000001, "lvl": 14},
                {"data": 1000008, "lvl": 21, "gear_up": 1},
                {"data": 1000009, "lvl": 20},
                {"data": 1000013, "lvl": 15, "gear_up": 1}
              ],
              "buildings2": [
                {"data": 1000034, "lvl": 8},
                {"data": 1000048, "lvl": 5},
                {"data": 1000065, "lvl": 2}
              ],
              "units2": [
                {"data": 4000031, "lvl": 16}
              ],
              "heroes2": [
                {"data": 28000003, "lvl": 20},
                {"data": 28000005, "lvl": 20}
              ]
            }
        """.trimIndent()
        val export = (ExportParser.parse(raw) as ParseResult.Success).export
        assertEquals(setOf(1000008, 1000013), export.gearedUp)

        val troopSteps = List(18) { MaxStep(seconds = 3600L, cost = 100_000L, resource = 5, townHall = 8) }
        val defSteps = List(9) { MaxStep(seconds = 7200L, cost = 200_000L, resource = 4, townHall = 8) }
        val machineSteps = List(35) { MaxStep(seconds = (it + 1) * 1000L, cost = 100_000L, resource = 5, townHall = 8) }
        val copterSteps = List(35) { MaxStep(seconds = (it + 1) * 800L, cost = 100_000L, resource = 5, townHall = 8) }
        val controlSteps = List(5) { MaxStep(seconds = 10_000L, cost = 500_000L, resource = 4, townHall = 9) }

        val data = MaxData(
            maxTownHall = 18,
            items = mapOf(
                4000031 to MaxItem('S', null, troopSteps, category = 'l'),
                1000048 to MaxItem('B', null, defSteps, category = 'd'),
                BobPlanner.BATTLE_MACHINE to MaxItem('M', null, machineSteps, category = 'h'),
                BobPlanner.BATTLE_COPTER to MaxItem('M', null, copterSteps, category = 'h'),
                BobPlanner.BOB_CONTROL to MaxItem('B', null, controlSteps, category = 'b'),
            ),
        )

        val plan = BobPlanner.compute(data, export)!!
        assertFalse(plan.unlocked)
        assertEquals(8, plan.builderHall)
        assertEquals(7, plan.rows.size)
        val gearUps = plan.rows.filter { it.kind == BobKind.GEAR_UP }
        assertTrue(gearUps.first { it.itemId == 1000008 }.done)
        assertFalse(gearUps.first { it.itemId == 1000009 }.done)
        assertTrue(gearUps.first { it.itemId == 1000013 }.done)
        val heroes = plan.rows.first { it.kind == BobKind.HEROES }
        assertEquals(45, heroes.machineTarget + heroes.copterTarget)
        val control = plan.rows.first { it.kind == BobKind.CONTROL }
        assertEquals(9, control.needsBuilderHall)
    }

    @Test fun clockTowerPotionSpeedsUpBothBbBuildersAndStarLab() {
        val raw = """{"tag":"#CTPOT","timestamp":1000,"buildings":[{"data":1000001,"lvl":15}]}"""
        val export = (ExportParser.parse(raw) as ParseResult.Success).export
        val bbJob = Job(JobCategory.BB_BUILDER, JobSource.BB_BUILDING, 1000048, currentLevel = 5, remainingAtT0 = 10 * 3600L, helperLinked = false)
        val starJob = Job(JobCategory.STAR_LAB, JobSource.BB_UNIT, 4000031, currentLevel = 10, remainingAtT0 = 10 * 3600L, helperLinked = false)
        val engine = TimerEngine()
        val boosts = listOf(BoostUse(BoostType.CLOCK_TOWER_POTION, start = 1000L, end = 4600L))
        // 1h @ 10x saves 9h -> 10h remaining finishes at t0 + 3600 = 4600!
        assertEquals(4600L, engine.finishTime(bbJob, export, HelperLinks(), boosts))
        assertEquals(4600L, engine.finishTime(starJob, export, HelperLinks(), boosts))
    }
}
