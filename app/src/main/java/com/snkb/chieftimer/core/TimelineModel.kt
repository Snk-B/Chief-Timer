package com.snkb.chieftimer.core

import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

enum class TimelineScale(val dpPerDay: Float) {
    DAYS(112f),
    WEEKS(48f),
    MONTHS(18f),
}

enum class TimelineLaneKind { BUILDER, GOBLIN_BUILDER, LAB, PETS }

enum class TimelineBlockKind { ACTIVE, PINNED, PLANNED }

data class TimelineBlock(
    val laneId: String,
    val dataId: Int,
    val name: String,
    val fromLevel: Int,
    val toLevel: Int,
    val startSec: Long,
    val endSec: Long,
    val cost: Long,
    val resource: Int,
    val kind: TimelineBlockKind,
    val hasHelper: Boolean = false,
    val isHero: Boolean = false,
    val finishesDuringSleep: Boolean = false,
)

data class TimelineLane(
    val id: String,
    val kind: TimelineLaneKind,
    val slotIndex: Int,
    val blocks: List<TimelineBlock>,
    val hasHelper: Boolean = false,
)

data class TimelineSleepBand(val startSec: Long, val endSec: Long)

data class TimelineCollision(val epochSec: Long, val count: Int, val names: List<String>)

data class TimelineResourcePeak(
    val dayEpochSec: Long,
    val gold: Long,
    val elixir: Long,
    val darkElixir: Long,
    val blockCount: Int,
)

data class TimelineModel(
    val nowSec: Long,
    val endSec: Long,
    val lanes: List<TimelineLane>,
    val sleepBands: List<TimelineSleepBand>,
    val finishCollisions: List<TimelineCollision>,
    val resourcePeaks: List<TimelineResourcePeak>,
    val sleepFinishCount: Int,
)

/**
 * Pure-Kotlin builder for the interactive Roadmap Gantt / Timeline view.
 * Chains active upgrades and queued/suggested follow-ups across parallel Builder, Goblin, Lab, and Pets lanes,
 * overlaying sleep windows, finish collisions, and same-day resource peaks.
 */
object TimelineBuilder {
    private const val DAY_SEC = 86_400L
    private const val MIN_HORIZON_SEC = 7L * DAY_SEC
    private const val MAX_HORIZON_SEC = 45L * DAY_SEC
    private const val COLLISION_WINDOW_SEC = 7_200L

    fun build(
        plan: VillageRoadmap,
        export: VillageExport,
        names: NameMap,
        nowSec: Long,
        sleepWindow: SleepWindow? = null,
        zone: ZoneId = ZoneId.systemDefault(),
    ): TimelineModel {
        val elapsed = (nowSec - export.timestamp).coerceAtLeast(0L)
        val rawLanes = ArrayList<TimelineLane>()
        var maxEnd = nowSec + MIN_HORIZON_SEC

        // 1. Builder lanes (1..6)
        for (lane in plan.lanes) {
            val laneId = "builder_${lane.slotNumber}"
            val blocks = ArrayList<TimelineBlock>()
            var cursor = nowSec
            lane.current?.let { cur ->
                val end = cur.finishAt.coerceAtLeast(nowSec)
                blocks += TimelineBlock(
                    laneId = laneId,
                    dataId = cur.dataId,
                    name = cur.name,
                    fromLevel = cur.fromLevel,
                    toLevel = cur.toLevel,
                    startSec = nowSec,
                    endSec = end,
                    cost = 0L,
                    resource = 0,
                    kind = TimelineBlockKind.ACTIVE,
                    hasHelper = cur.hasApprentice,
                    isHero = cur.isHero,
                )
                cursor = end
            }
            val queued = listOfNotNull(lane.immediateNext) + lane.followUps
            for (u in queued) {
                val dur = u.seconds.coerceAtLeast(60L)
                val end = cursor + dur
                blocks += TimelineBlock(
                    laneId = laneId,
                    dataId = u.dataId,
                    name = u.name,
                    fromLevel = u.fromLevel,
                    toLevel = u.toLevel,
                    startSec = cursor,
                    endSec = end,
                    cost = u.cost,
                    resource = u.resource,
                    kind = if (u.isPinned) TimelineBlockKind.PINNED else TimelineBlockKind.PLANNED,
                    hasHelper = false,
                    isHero = u.isHero,
                )
                cursor = end
            }
            if (cursor > maxEnd) maxEnd = cursor
            rawLanes += TimelineLane(
                id = laneId,
                kind = TimelineLaneKind.BUILDER,
                slotIndex = lane.slotNumber,
                blocks = blocks,
                hasHelper = lane.current?.hasApprentice == true,
            )
        }

        // 2. Goblin Builder lane (if currently active)
        val goblinJobs = export.jobs.filter {
            it.category == JobCategory.BUILDER && it.isGoblin && it.remainingAtT0 > elapsed
        }
        if (goblinJobs.isNotEmpty()) {
            val laneId = "goblin_1"
            val blocks = goblinJobs.map { job ->
                val rem = (job.remainingAtT0 - elapsed).coerceAtLeast(0L)
                val end = nowSec + rem
                if (end > maxEnd) maxEnd = end
                TimelineBlock(
                    laneId = laneId,
                    dataId = job.dataId,
                    name = names.name(job.dataId),
                    fromLevel = job.currentLevel,
                    toLevel = job.targetLevel,
                    startSec = nowSec,
                    endSec = end,
                    cost = 0L,
                    resource = 0,
                    kind = TimelineBlockKind.ACTIVE,
                    hasHelper = job.helperLinked,
                    isHero = job.source == JobSource.HERO,
                )
            }
            rawLanes += TimelineLane(
                id = laneId,
                kind = TimelineLaneKind.GOBLIN_BUILDER,
                slotIndex = 1,
                blocks = blocks,
            )
        }

        // 3. Laboratory lane
        run {
            val laneId = "lab_1"
            val blocks = ArrayList<TimelineBlock>()
            var cursor = nowSec
            val activeId = plan.lab.activeJobId
            val activeRem = plan.lab.activeRemainingSec ?: 0L
            if (activeId != null && activeRem > 0L) {
                val end = nowSec + activeRem
                val targetLvl = plan.lab.activeTargetLevel ?: 1
                blocks += TimelineBlock(
                    laneId = laneId,
                    dataId = activeId,
                    name = plan.lab.activeJobName ?: names.name(activeId),
                    fromLevel = (targetLvl - 1).coerceAtLeast(0),
                    toLevel = targetLvl,
                    startSec = nowSec,
                    endSec = end,
                    cost = 0L,
                    resource = 1,
                    kind = TimelineBlockKind.ACTIVE,
                    hasHelper = plan.lab.assistantLinked,
                )
                cursor = end
            }
            for (u in plan.lab.nextResearch) {
                val dur = u.seconds.coerceAtLeast(60L)
                val end = cursor + dur
                blocks += TimelineBlock(
                    laneId = laneId,
                    dataId = u.dataId,
                    name = u.name,
                    fromLevel = u.fromLevel,
                    toLevel = u.toLevel,
                    startSec = cursor,
                    endSec = end,
                    cost = u.cost,
                    resource = u.resource,
                    kind = if (u.isPinned) TimelineBlockKind.PINNED else TimelineBlockKind.PLANNED,
                )
                cursor = end
            }
            if (cursor > maxEnd) maxEnd = cursor
            rawLanes += TimelineLane(
                id = laneId,
                kind = TimelineLaneKind.LAB,
                slotIndex = 1,
                blocks = blocks,
                hasHelper = plan.lab.assistantLinked,
            )
        }

        // 4. Pets lane (shown if Pet House exists or active pet job is running)
        val activePets = export.petJobs.filter { it.remainingAtT0 > elapsed }
        if (activePets.isNotEmpty() || export.ownedLevels.containsKey(1000068)) {
            val laneId = "pets_1"
            val blocks = activePets.map { job ->
                val rem = (job.remainingAtT0 - elapsed).coerceAtLeast(0L)
                val end = nowSec + rem
                if (end > maxEnd) maxEnd = end
                TimelineBlock(
                    laneId = laneId,
                    dataId = job.dataId,
                    name = names.name(job.dataId),
                    fromLevel = job.currentLevel,
                    toLevel = job.targetLevel,
                    startSec = nowSec,
                    endSec = end,
                    cost = 0L,
                    resource = 2,
                    kind = TimelineBlockKind.ACTIVE,
                    hasHelper = job.helperLinked,
                )
            }
            rawLanes += TimelineLane(
                id = laneId,
                kind = TimelineLaneKind.PETS,
                slotIndex = 1,
                blocks = blocks,
            )
        }

        val endSec = maxEnd.coerceIn(nowSec + MIN_HORIZON_SEC, nowSec + MAX_HORIZON_SEC)

        // Sleep bands & sleep-finish annotations
        val hasSleep = sleepWindow != null && sleepWindow.startMin != sleepWindow.endMin
        val sleepBands = if (hasSleep) {
            val sw = sleepWindow!!
            val startDate = Instant.ofEpochSecond(nowSec).atZone(zone).toLocalDate().minusDays(1)
            val endDate = Instant.ofEpochSecond(endSec).atZone(zone).toLocalDate().plusDays(1)
            val out = ArrayList<TimelineSleepBand>()
            var d = startDate
            while (!d.isAfter(endDate)) {
                val s = d.atTime(sw.startMin / 60, sw.startMin % 60).atZone(zone).toEpochSecond()
                val endDay = if (sw.endMin <= sw.startMin) d.plusDays(1) else d
                val e = endDay.atTime(sw.endMin / 60, sw.endMin % 60).atZone(zone).toEpochSecond()
                val cs = maxOf(s, nowSec)
                val ce = minOf(e, endSec)
                if (ce > cs) out += TimelineSleepBand(cs, ce)
                d = d.plusDays(1)
            }
            out
        } else emptyList()

        var sleepFinishCount = 0
        val annotatedLanes = rawLanes.map { lane ->
            val updated = lane.blocks.map { b ->
                val hitsSleep = hasSleep && b.endSec in (nowSec + 1)..endSec && sleepWindow!!.asleep(b.endSec, zone)
                if (hitsSleep) sleepFinishCount++
                if (hitsSleep == b.finishesDuringSleep) b else b.copy(finishesDuringSleep = hitsSleep)
            }
            lane.copy(blocks = updated)
        }

        // Finish collisions within 2 hours inside visible horizon
        val visibleEnds = annotatedLanes
            .flatMap { it.blocks }
            .filter { it.endSec in (nowSec + 1)..endSec }
            .sortedBy { it.endSec }

        val collisions = ArrayList<TimelineCollision>()
        var idx = 0
        while (idx < visibleEnds.size) {
            val anchor = visibleEnds[idx]
            val cluster = mutableListOf(anchor)
            var j = idx + 1
            while (j < visibleEnds.size && abs(visibleEnds[j].endSec - cluster.last().endSec) <= COLLISION_WINDOW_SEC) {
                cluster += visibleEnds[j]
                j++
            }
            if (cluster.size >= 2) {
                collisions += TimelineCollision(
                    epochSec = cluster.first().endSec,
                    count = cluster.size,
                    names = cluster.map { it.name },
                )
            }
            idx = j
        }

        // Resource peaks: 2+ planned/pinned upgrades starting on the same local day
        val startsByDate = annotatedLanes
            .flatMap { it.blocks }
            .filter { it.kind != TimelineBlockKind.ACTIVE && it.startSec in nowSec..endSec && it.cost > 0L }
            .groupBy { Instant.ofEpochSecond(it.startSec).atZone(zone).toLocalDate() }

        val peaks = startsByDate.entries
            .filter { it.value.size >= 2 }
            .sortedBy { it.key }
            .map { (date, list) ->
                var g = 0L; var el = 0L; var de = 0L
                for (b in list) {
                    when (b.resource) {
                        0, 3 -> g += b.cost
                        1 -> el += b.cost
                        2 -> de += b.cost
                    }
                }
                TimelineResourcePeak(
                    dayEpochSec = date.atStartOfDay(zone).toEpochSecond(),
                    gold = g,
                    elixir = el,
                    darkElixir = de,
                    blockCount = list.size,
                )
            }

        return TimelineModel(
            nowSec = nowSec,
            endSec = endSec,
            lanes = annotatedLanes,
            sleepBands = sleepBands,
            finishCollisions = collisions,
            resourcePeaks = peaks,
            sleepFinishCount = sleepFinishCount,
        )
    }
}
