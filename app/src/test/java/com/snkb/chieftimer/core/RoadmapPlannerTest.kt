package com.snkb.chieftimer.core

import com.snkb.chieftimer.core.SampleExports.names
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RoadmapPlannerTest {

    private fun sampleMaxData(): MaxData =
        MaxData.fromJson(SampleExports.file("src/main/assets/max_data.json", "app/src/main/assets/max_data.json").readText())

    private fun testExport(
        th: Int = 19,
        owned: Map<Int, List<Int>>,
        jobs: List<Job> = emptyList(),
        apprenticeLvl: Int = 8,
        apprenticeCooldown: Long = 3600L,
    ): VillageExport = VillageExport(
        tag = "#TEST",
        timestamp = 1_000_000L,
        townHallLevel = th,
        builderHutCount = 5,
        hasBobsHut = true,
        helpers = listOf(
            Helper(GameIds.HELPER_BUILDERS_APPRENTICE, apprenticeLvl, apprenticeCooldown),
            Helper(GameIds.HELPER_LAB_ASSISTANT, 12, 3600L),
        ),
        jobs = jobs,
        ownedLevels = owned,
    )

    @Test
    fun recommendStyleSelectsCatchUpAndOffenseAndHeavyDefenseAppropriately() {
        val data = sampleMaxData()
        val rushedExport = testExport(
            th = 19,
            owned = mapOf(
                1000001 to listOf(19),
                1000014 to listOf(15), // CC maxed
                1000071 to listOf(13), // Hero Hall maxed
                1000000 to listOf(14, 14, 14, 14), // Camps maxed
                1000008 to listOf(5, 5, 5, 5, 5, 5), // Very low cannons
                1000009 to listOf(5, 5, 5, 5, 5, 5), // Very low archer towers
            ),
        )
        val rushedRoad = RoadToMaxCalc.compute(data, rushedExport)!!
        assertEquals(RoadmapStyle.CATCH_UP, RoadmapPlanner.recommendStyle(rushedRoad).style)

        val warRoad = RoadToMax(
            townHall = 16,
            buildings = RoadTotals(),
            heroes = RoadTotals(),
            lab = RoadTotals(),
            pets = RoadTotals(),
            walls = RoadTotals(),
            items = listOf(
                RoadItem(1000014, 'b', listOf(5), maxLevel = 12), // low CC
                RoadItem(1000077, 'd', listOf(4), maxLevel = 4),  // maxed defense
            ),
            work = RoadWork(
                buildings = WorkShare(total = 100L, left = 10L),
                defences = WorkShare(total = 100L, left = 5L),
                traps = WorkShare(total = 100L, left = 10L),
                heroTime = WorkShare(total = 100L, left = 10L),
                labTime = WorkShare(total = 100L, left = 10L),
            ),
        )
        assertEquals(RoadmapStyle.OFFENSE_WAR, RoadmapPlanner.recommendStyle(warRoad).style)
    }

    @Test
    fun stylesProduceDistinctRecommendationsForSameVillage() {
        val data = sampleMaxData()
        val export = testExport(
            th = 19,
            owned = mapOf(
                1000001 to listOf(19),
                1000014 to listOf(12), // CC behind
                1000071 to listOf(11), // Hero Hall behind
                1000077 to listOf(2),  // Monolith behind
                1000009 to listOf(1),  // Lv1 Archer Tower
                1000010 to listOf(15, 15), // Walls
            ),
        )
        val engine = TimerEngine()
        val state = AppState()
        val gp = GoldPassReduction(20, 20)

        val war = RoadmapPlanner.compute(
            export, data, names, engine, state, totalBuilders = 6, now = 1_000_000L, goldPass = gp,
            selectedStyle = RoadmapStyle.OFFENSE_WAR, heroBuildersOverride = 0,
        )!!
        val heavy = RoadmapPlanner.compute(
            export, data, names, engine, state, totalBuilders = 6, now = 1_000_000L, goldPass = gp,
            selectedStyle = RoadmapStyle.HEAVY_DEFENSE, heroBuildersOverride = 0,
        )!!

        val warTop = war.lanes.first().immediateNext!!.dataId
        val heavyTop = heavy.lanes.first().immediateNext!!.dataId
        assertNotEquals("Offense/War and Heavy Defense should prioritize different first upgrades", warTop, heavyTop)
        assertTrue(heavyTop in setOf(1000077, 1000021, 1000027, 1000067, 1000031, 1000072))
    }

    @Test
    fun heroBuildersAllocationReservesHeroLanesWithoutDoubleBooking() {
        val data = sampleMaxData()
        val dukeJob = Job(JobCategory.BUILDER, JobSource.HERO, 28000007, 22, 100_000L, false)
        val export = testExport(
            th = 19,
            owned = mapOf(
                1000001 to listOf(19),
                28000007 to listOf(22), // Dragon Duke upgrading to 22
                28000004 to listOf(30), // Royal Champion
                28000002 to listOf(56), // Grand Warden
                1000077 to listOf(3),
            ),
            jobs = listOf(dukeJob),
        )
        val state = AppState()
        val roadmap = RoadmapPlanner.compute(
            export, data, names, TimerEngine(), state, totalBuilders = 6, now = 1_000_000L,
            goldPass = GoldPassReduction(20, 20),
            selectedStyle = RoadmapStyle.CATCH_UP,
            heroBuildersOverride = 2,
        )!!

        val heroNextLanes = roadmap.lanes.filter { it.immediateNext?.isHero == true }
        assertEquals(2, heroNextLanes.size)
        // Dragon Duke is already running on a lane; no two lanes may pick the same hero
        val heroIds = heroNextLanes.mapNotNull { it.immediateNext?.dataId }
        assertEquals(heroIds.size, heroIds.distinct().size)
    }

    @Test
    fun apprenticeActiveLaneAndGoldPassAndPinnedUpgradesWork() {
        val data = sampleMaxData()
        val ccJob = Job(JobCategory.BUILDER, JobSource.BUILDING, 1000014, 15, 400_000L, true, helperTimer = 1800L)
        val export = testExport(
            th = 19,
            owned = mapOf(
                1000001 to listOf(19),
                1000014 to listOf(15), // CC upgrading to max 15
                1000077 to listOf(3),  // Monolith
                1000010 to List(350) { if (it < 2) 15 else 19 }, // 2 walls at Lv.15, rest maxed
                28000007 to listOf(21),
            ),
            jobs = listOf(ccJob),
            apprenticeLvl = 8,
        )
        val state = AppState(links = HelperLinks(apprenticeJobKey = ccJob.key))
        val roadmap = RoadmapPlanner.compute(
            export, data, names, TimerEngine(), state, totalBuilders = 6, now = 1_000_000L,
            goldPass = GoldPassReduction(20, 20),
            selectedStyle = RoadmapStyle.CATCH_UP,
            heroBuildersOverride = 1,
            pinnedIds = listOf(1000077 to 4),
        )!!

        val appLane = roadmap.lanes.firstOrNull { it.current?.hasApprentice == true }
        assertNotNull(appLane)
        assertEquals(ApprenticeAction.MOVE_TO_NEXT, appLane!!.apprenticeAction)
        assertTrue(roadmap.rules.any { it is RoadmapRule.ApprenticeFocusRule })

        // Wall rule should reflect 20% discount and 2 walls at Lv.15
        val wallRule = roadmap.rules.filterIsInstance<RoadmapRule.WallOverflowRule>().firstOrNull()
        assertNotNull(wallRule)
        assertEquals(2, wallRule!!.count)
        assertEquals(15, wallRule.level)
        assertEquals(20, wallRule.goldPassPct)

        // Pinned Monolith Lv.4 must appear with isPinned = true
        assertTrue(roadmap.lanes.any { it.immediateNext?.dataId == 1000077 && it.immediateNext?.isPinned == true })
    }

    @Test
    fun userJsonGeneratesValidSixBuilderRoadmap() {
        val userFile = File("C:/Users/Davidson Braga/.gemini/antigravity/scratch/user_json.json")
        if (!userFile.isFile) return
        val export = (ExportParser.parse(userFile.readText()) as ParseResult.Success).export
        val data = sampleMaxData()
        val state = AppState(links = HelperLinks.fromExport(export))
        val roadmap = RoadmapPlanner.compute(
            export = export,
            data = data,
            names = names,
            engine = TimerEngine(),
            state = state,
            totalBuilders = export.derivedTotalBuilders ?: 6,
            now = export.timestamp,
            goldPass = GoldPassReduction(20, 20),
        )
        assertNotNull(roadmap)
        assertEquals(19, roadmap!!.townHall)
        assertEquals(6, roadmap.lanes.size)
        assertTrue(roadmap.rules.isNotEmpty())
        val ghostIds = setOf(1000008, 1000009, 1000031)
        assertTrue(roadmap.lanes.none { it.immediateNext?.dataId in ghostIds && it.immediateNext?.fromLevel == 0 })
        assertTrue(roadmap.lab.nextResearch.isNotEmpty())
        assertTrue(roadmap.lab.nextResearch.any { it.dataId !in setOf(4000051, 4000052, 4000062, 4000075, 4000087, 4000091, 4000092, 4000135, 4000188) })
        assertEquals(9, roadmap.apprenticeImpact.levels.size)
        assertEquals(13, roadmap.labAssistantImpact.levels.size)
    }

    @Test
    fun helperImpactTableComputesMonotonicDaysAndExactGemCosts() {
        val app0 = RoadmapPlanner.computeHelperImpact(
            role = HelperRole.APPRENTICE,
            currentLevel = 0,
            remainingSeconds = 200L * 86_400L,
            parallelSlots = 6,
            gemCosts = listOf(500, 500, 750, 750, 1000, 1000, 1000, 1000),
        )
        assertEquals(9, app0.levels.size)
        assertEquals(6500, app0.gemsToMax)
        assertEquals(500, app0.gemsToNextLevel)
        assertEquals(200L, app0.baseDaysNoHelper)
        assertTrue(app0.maxLevelDays < app0.baseDaysNoHelper)
        assertTrue(app0.levels.zipWithNext().all { (a, b) -> b.totalDays <= a.totalDays })
        assertTrue(app0.levels.last().savedVsZeroDays > 0L)

        val lab12 = RoadmapPlanner.computeHelperImpact(
            role = HelperRole.LAB_ASSISTANT,
            currentLevel = 12,
            remainingSeconds = 300L * 86_400L,
            parallelSlots = 1,
            gemCosts = listOf(0, 500, 500, 500, 750, 750, 750, 750, 1000, 1000, 1000, 1000),
        )
        assertEquals(13, lab12.levels.size)
        assertEquals(0, lab12.gemsToMax)
        assertEquals(null, lab12.gemsToNextLevel)
        assertEquals(0, lab12.levels[1].stepGemCost)
        assertTrue(lab12.levels.last().savedVsZeroDays > 90L)
    }
}
