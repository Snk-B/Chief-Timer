package com.snkb.chieftimer.core

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineModelTest {

    private fun baseRoadmap(
        lanes: List<BuilderLanePlan>,
        lab: LabRoadmap = LabRoadmap(null, null, null, null, 0, false, emptyList()),
    ) = VillageRoadmap(
        townHall = 16,
        style = RoadmapStyle.BALANCED,
        recommended = RoadmapRecommendation(RoadmapStyle.BALANCED, 70, 60, 65, 0),
        totalBuilders = lanes.size.coerceAtLeast(1),
        busyBuilders = lanes.count { it.current != null },
        heroBuilders = 1,
        goldPassBuilderPct = 20,
        goldPassResearchPct = 20,
        apprenticeLevel = 4,
        labAssistantLevel = 4,
        firstFreeSec = null,
        lastFreeSec = null,
        lanes = lanes,
        lab = lab,
        rules = emptyList(),
        apprenticeImpact = HelperImpactSummary(HelperRole.APPRENTICE, 4, 8, 100L, 90L, 80L, 1000, 4000, emptyList()),
        labAssistantImpact = HelperImpactSummary(HelperRole.LAB_ASSISTANT, 4, 12, 100L, 90L, 70L, 1000, 6000, emptyList()),
    )

    @Test
    fun chainsActiveAndPlannedSequentiallyWithHorizonClamp() {
        val now = LocalDate.of(2026, 12, 18).atTime(10, 0).toEpochSecond(ZoneOffset.UTC)
        val export = VillageExport(
            tag = "#TEST",
            timestamp = now,
            townHallLevel = 16,
            builderHutCount = 5,
            helpers = emptyList(),
            jobs = emptyList(),
        )
        val lane = BuilderLanePlan(
            slotNumber = 1,
            current = ActiveSlotInfo(1000014, "Clan Castle", 11, 12, 3_600L, now + 3_600L, isHero = false, hasApprentice = true),
            immediateNext = PlannedUpgrade(1000027, "Inferno", 9, 10, 10, 7_200L, 10_000_000L, 0, RoadmapReason.PINNED, isPinned = true),
            followUps = listOf(PlannedUpgrade(1000013, "Mortar", 14, 15, 16, 10_800L, 5_000_000L, 0, RoadmapReason.BALANCED_STEP)),
            apprenticeAction = ApprenticeAction.ACTIVE_KEEP,
        )
        val model = TimelineBuilder.build(baseRoadmap(listOf(lane)), export, NameMap(emptyMap()), now, null, ZoneOffset.UTC)

        val b1 = model.lanes.first { it.kind == TimelineLaneKind.BUILDER }
        assertEquals(3, b1.blocks.size)
        assertEquals(TimelineBlockKind.ACTIVE, b1.blocks[0].kind)
        assertEquals(now, b1.blocks[0].startSec)
        assertEquals(now + 3_600L, b1.blocks[0].endSec)
        assertEquals(TimelineBlockKind.PINNED, b1.blocks[1].kind)
        assertEquals(now + 3_600L, b1.blocks[1].startSec)
        assertEquals(now + 10_800L, b1.blocks[1].endSec)
        assertEquals(TimelineBlockKind.PLANNED, b1.blocks[2].kind)
        assertEquals(now + 10_800L, b1.blocks[2].startSec)
        assertEquals(now + 21_600L, b1.blocks[2].endSec)
        // Minimum horizon is 7 days
        assertEquals(now + 7L * 86_400L, model.endSec)
    }

    @Test
    fun detectsSleepBandsCollisionsAndResourcePeaks() {
        val now = LocalDate.of(2026, 12, 18).atTime(20, 0).toEpochSecond(ZoneOffset.UTC)
        val export = VillageExport(
            tag = "#TEST",
            timestamp = now,
            townHallLevel = 16,
            builderHutCount = 5,
            helpers = emptyList(),
            jobs = emptyList(),
            ownedLevels = mapOf(1000068 to listOf(10)),
        )
        // Lane 1 finishes at 01:00 (during 23:00-07:00 sleep), then starts planned Gold upgrade.
        // Lane 2 finishes at 01:30 (30 min apart -> collision + sleep), then starts planned Elixir upgrade same day.
        val l1 = BuilderLanePlan(
            1,
            ActiveSlotInfo(1000014, "CC", 11, 12, 18_000L, now + 18_000L, false, false),
            PlannedUpgrade(1000027, "Inferno", 9, 10, 10, 43_200L, 12_000_000L, 0, RoadmapReason.HEAVY_DEFENSE),
            emptyList(),
            null,
        )
        val l2 = BuilderLanePlan(
            2,
            ActiveSlotInfo(1000000, "Camp", 11, 12, 19_800L, now + 19_800L, false, false),
            PlannedUpgrade(1000006, "Barracks", 16, 17, 17, 43_200L, 8_000_000L, 1, RoadmapReason.OFFENSE_CORE),
            emptyList(),
            null,
        )
        val sleep = SleepWindow(23 * 60, 7 * 60)
        val model = TimelineBuilder.build(baseRoadmap(listOf(l1, l2)), export, NameMap(emptyMap()), now, sleep, ZoneOffset.UTC)

        assertTrue(model.sleepBands.isNotEmpty())
        assertEquals(2, model.sleepFinishCount)
        assertTrue(model.lanes[0].blocks[0].finishesDuringSleep)
        assertFalse(model.lanes[0].blocks[1].finishesDuringSleep)
        assertEquals(2, model.finishCollisions.size)
        assertEquals(2, model.finishCollisions.first().count)
        assertEquals(1, model.resourcePeaks.size)
        assertEquals(12_000_000L, model.resourcePeaks.first().gold)
        assertEquals(8_000_000L, model.resourcePeaks.first().elixir)
        // Pet House present -> Pets lane created
        assertTrue(model.lanes.any { it.kind == TimelineLaneKind.PETS })
    }
}
