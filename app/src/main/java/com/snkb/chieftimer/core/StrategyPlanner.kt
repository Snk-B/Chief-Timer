package com.snkb.chieftimer.core

import kotlin.math.ceil
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class RoadItemSort { WORK_LEFT, LOWEST_LEVEL, FASTEST }

data class RoadGridFilter(
    val hideMaxed: Boolean = false,
    val sort: RoadItemSort = RoadItemSort.WORK_LEFT,
)

/** A concrete available next upgrade suggestion for "Where to spend now". */
data class SpendRecommendation(
    val id: Int,
    val name: String,
    val nextLevel: Int,
    val cost: Long,
    val resource: Int,
    val seconds: Long,
)

data class BuilderCollision(
    val firstAt: Long,
    val secondAt: Long,
    val gapSec: Long,
)

data class BuilderScheduleAnalysis(
    val busyCount: Int,
    val totalBuilders: Int,
    val freeNow: Int,
    val sortedFinishes: List<Long>,
    val collisions: List<BuilderCollision>,
    val idealMinSec: Long?,
    val idealMaxSec: Long?,
)

enum class PotionSlotType { BUILDER, LAB, PET }

data class SimulatedJob(
    val jobKey: String,
    val dataId: Int,
    val name: String,
    val levelLabel: String,
    val beforeRemainingSec: Long,
    val afterRemainingSec: Long,
    val savedSec: Long,
    val finishesDuringSleep: Boolean = false,
)

enum class RoadBottleneck { BUILDERS, LAB, HEROES, PETS, BALANCED }

data class RoadForecast(
    val builderDaysWithHelpers: Long,
    val builderFinishEpoch: Long,
    val labDaysWithHelper: Long,
    val labFinishEpoch: Long,
    val petDays: Long,
    val bottleneck: RoadBottleneck,
    val bottleneckGapDays: Long,
)

data class WallSimResult(
    val upgradedWalls: Int,
    val spentCost: Long,
    val wallsLeftAfter: Int,
    val unupgradedTotal: Int,
)

enum class BookKind { HEROES, FIGHTING, SPELLS, BUILDING }

data class BookCandidate(
    val jobKey: String,
    val dataId: Int,
    val name: String,
    val targetLevel: Int,
    val remainingSec: Long,
    val bookKind: BookKind,
)

data class CwlConflict(
    val jobKey: String,
    val dataId: Int,
    val name: String,
    val targetLevel: Int,
    val finishAt: Long,
    val overlapSec: Long,
    val isHero: Boolean,
    val cwlActiveNow: Boolean,
)

/** Clash of Clans Star Bonus leagues (daily ore income) for offline equipment forecasting. */
enum class OreLeague(val shinyPerDay: Int, val glowyPerDay: Int, val starryPerDay: Int) {
    GOLD(375, 22, 0),
    CRYSTAL(500, 31, 0),
    MASTER(625, 40, 0),
    CHAMPION(750, 48, 0),
    TITAN(925, 54, 0),
    LEGEND(1000, 54, 0),
}

data class OreEstimate(
    val daysForShiny: Int,
    val daysForGlowy: Int,
    val daysForStarry: Int,
    val totalDays: Int,
)

@Serializable
data class VillageSnapshot(
    val at: Long,
    val townHall: Int,
    val overallPct: Int,
    val wallsPct: Int,
    val builderHoursLeft: Long,
    val overallTenths: Int = -1,
    val wallsTenths: Int = -1,
) {
    val effectiveOverallTenths: Int get() = if (overallTenths >= 0) overallTenths else overallPct * 10
    val effectiveWallsTenths: Int get() = if (wallsTenths >= 0) wallsTenths else wallsPct * 10
}

data class ProgressDelta(
    val overallPctDelta: Int,
    val wallsPctDelta: Int,
    val builderDaysDelta: Long,
    val spanDays: Int,
    val overallTenthsDelta: Int = overallPctDelta * 10,
    val wallsTenthsDelta: Int = wallsPctDelta * 10,
    val builderHoursDelta: Long = builderDaysDelta * 24L,
)

@Serializable
data class VillageHistory(val entries: List<VillageSnapshot> = emptyList()) {
    /** Records [snapshot] while keeping compact spacing (~6h minimum unless Town Hall, 0.1% progress, or builder hours changed). */
    fun add(snapshot: VillageSnapshot): VillageHistory {
        val last = entries.lastOrNull()
        val deduped = if (last != null &&
            (snapshot.at - last.at) < 6 * 3600L &&
            snapshot.townHall == last.townHall &&
            snapshot.effectiveOverallTenths == last.effectiveOverallTenths &&
            snapshot.effectiveWallsTenths == last.effectiveWallsTenths &&
            snapshot.builderHoursLeft == last.builderHoursLeft
        ) {
            entries.dropLast(1) + snapshot
        } else {
            (entries + snapshot).takeLast(60)
        }
        return VillageHistory(deduped)
    }

    fun delta(daysBack: Int = 30, now: Long = entries.lastOrNull()?.at ?: 0L): ProgressDelta? {
        if (entries.size < 2) return null
        val latest = entries.last()
        val cutoff = now - daysBack * 86_400L
        val baseline = entries.firstOrNull { it.at >= cutoff } ?: entries.first()
        if (baseline === latest || baseline.at >= latest.at) return null
        val spanDays = (((latest.at - baseline.at) / 86_400L).toInt()).coerceAtLeast(1)
        val hoursSaved = baseline.builderHoursLeft - latest.builderHoursLeft
        val overallTenthsDelta = latest.effectiveOverallTenths - baseline.effectiveOverallTenths
        val wallsTenthsDelta = latest.effectiveWallsTenths - baseline.effectiveWallsTenths
        return ProgressDelta(
            overallPctDelta = overallTenthsDelta / 10,
            wallsPctDelta = wallsTenthsDelta / 10,
            builderDaysDelta = hoursSaved / 24L,
            spanDays = spanDays,
            overallTenthsDelta = overallTenthsDelta,
            wallsTenthsDelta = wallsTenthsDelta,
            builderHoursDelta = hoursSaved,
        )
    }

    fun encode(): String = JSON.encodeToString(serializer(), this)

    companion object {
        private val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = false }
        fun decode(text: String?): VillageHistory =
            text?.let { runCatching { JSON.decodeFromString(serializer(), it) }.getOrNull() } ?: VillageHistory()
    }
}

enum class HelperRole { APPRENTICE, LAB_ASSISTANT, ALCHEMIST, PROSPECTOR }

data class HelperStatus(
    val dataId: Int,
    val role: HelperRole,
    val level: Int,
    val readyAt: Long,
    val remainingCooldownSec: Long,
) {
    val isReady: Boolean get() = remainingCooldownSec <= 0L
}

data class BobRequirementProgress(
    val current: Int,
    val target: Int,
    val itemName: String? = null,
) {
    val done: Boolean get() = current >= target
}

data class BobProgress(
    val unlocked: Boolean,
    val troop: BobRequirementProgress,
    val defense: BobRequirementProgress,
    val heroes: BobRequirementProgress,
    val gearUps: BobRequirementProgress = BobRequirementProgress(0, 3),
)

data class OffenseChecklist(
    val items: List<RoadItem>,
    val share: LevelShare,
)

data class HelperRoiInfo(
    val role: HelperRole,
    val level: Int,
    val hoursSavedPerDay: Int,
    val hoursSavedPerWeek: Int,
    val bestJobName: String?,
    val bestJobSavedHours: Int,
)

data class AlchemistPlan(
    val level: Int,
    val readyInSec: Long,
    val maxGoldElixir: Long,
    val maxDarkElixir: Long,
    val bonusPercent: Int,
    val suggestedTargetResource: Int, // 0 Gold, 1 Elixir, 2 Dark Elixir
    val goldLeft: Long,
    val elixirLeft: Long,
    val darkLeft: Long,
) {
    val isReady: Boolean get() = readyInSec <= 0L
    fun convertWithBonus(input: Long): Long = Math.round(input.coerceAtLeast(0L) * (100 + bonusPercent) / 100.0)
}

enum class EquipmentHero { KING, QUEEN, PRINCE, WARDEN, CHAMPION, DUKE, OTHER }

data class EquipmentItemStatus(
    val id: Int,
    val name: String,
    val hero: EquipmentHero,
    val level: Int,
    val maxLevel: Int,
    val isEpic: Boolean,
    val nextMilestone: Int,
    val milestoneShiny: Long,
    val milestoneGlowy: Long,
    val milestoneStarry: Long,
    val remainingShiny: Long,
    val remainingGlowy: Long,
    val remainingStarry: Long,
) {
    val maxed: Boolean get() = level >= maxLevel
}

data class EquipmentOverviewSummary(
    val items: List<EquipmentItemStatus>,
    val totalShinyLeft: Long,
    val totalGlowyLeft: Long,
    val totalStarryLeft: Long,
)

enum class ThReadinessStatus { READY, ALMOST_READY, RUSHED_OFFENSE, RUSHED_DEFENSE }

data class GemEconomyReport(
    val gemMineLevel: Int?,
    val baseGemsPerDay: Double,
    val gemsPerDayWithClockTower: Double,
    val gemsPerMonth: Int,
    val gemsLeftApprentice: Int,
    val gemsLeftLabAssistant: Int,
    val gemsLeftAlchemist: Int,
    val totalHelperGemsLeft: Int,
    val nextBestRole: HelperRole?,
    val nextBestCostGems: Int,
)

data class HammerCandidate(
    val id: Int,
    val name: String,
    val targetLevel: Int,
    val seconds: Long,
    val cost: Long,
    val resource: Int,
    val hoursSavedVsPotions: Long,
)

data class HammerVsPotionReport(
    val builders: Int,
    val fourPotionsTotalBuilderSec: Long,
    val candidates: List<HammerCandidate>,
)

data class ThReadinessReport(
    val status: ThReadinessStatus,
    val offensePct: Int,
    val defensePct: Int,
    val wallsPct: Int,
    val overallPct: Int,
)

object StrategyPlanner {
    private val OFFENSE_BUILDING_IDS = setOf(
        1000006, // Barracks
        1000007, // Laboratory
        1000020, // Spell Factory
        1000026, // Dark Barracks
        1000029, // Dark Spell Factory
        1000059, // Workshop
        1000068, // Pet House
        1000070, // Blacksmith
        1000071, // Hero Hall
    )

    private val OFFENSE_CHECKLIST_IDS = OFFENSE_BUILDING_IDS + setOf(
        1000000, // Army Camp
        1000014, // Clan Castle
    )

    fun filterAndSortRoadItems(
        items: List<RoadItem>,
        data: MaxData,
        filter: RoadGridFilter,
    ): List<RoadItem> {
        val visible = if (filter.hideMaxed) items.filter { !it.maxed } else items
        return when (filter.sort) {
            RoadItemSort.WORK_LEFT -> visible.sortedWith(compareByDescending<RoadItem> { it.levelsLeft }.thenBy { it.id })
            RoadItemSort.LOWEST_LEVEL -> visible.sortedWith(compareBy<RoadItem> { it.maxed }.thenBy { it.lowest }.thenBy { it.id })
            RoadItemSort.FASTEST -> visible.sortedWith(
                compareBy<RoadItem> { it.maxed }
                    .thenBy { item -> data.items[item.id]?.steps?.getOrNull(item.lowest)?.seconds ?: Long.MAX_VALUE }
                    .thenBy { it.id },
            )
        }
    }

    /** Picks up to [perResource] highest-cost available next upgrades for Gold (0), Elixir (1), and Dark Elixir (2). */
    fun topSpendRecommendations(
        road: RoadToMax,
        data: MaxData,
        names: NameMap,
        perResource: Int = 3,
        goldPass: GoldPassReduction = GoldPassReduction.NONE,
    ): Map<Int, List<SpendRecommendation>> {
        val all = mutableListOf<SpendRecommendation>()
        for (item in road.items) {
            if (item.maxed || item.group == 'w' || item.group == 'e') continue
            val floor = if (item.group in setOf('l', 'x', 'm')) 1 else 0
            val currentMin = item.lowest.coerceAtLeast(floor)
            if (currentMin >= item.maxLevel) continue
            val step = data.items[item.id]?.steps?.getOrNull(currentMin) ?: continue
            if (step.resource !in 0..2 || step.cost <= 0L) continue
            val title = names.name(item.id).takeUnless { it.startsWith("#") }
                ?: item.name?.takeIf { it.isNotBlank() }
                ?: "#${item.id}"
            val factor = goldPass.factorForGroup(item.group)
            val cost = if (factor < 0.999999) Math.round(step.cost * factor).coerceAtLeast(1L) else step.cost
            val seconds = if (step.seconds > 0L && factor < 0.999999) Math.round(step.seconds * factor).coerceAtLeast(1L) else step.seconds
            all += SpendRecommendation(
                id = item.id,
                name = title,
                nextLevel = currentMin + 1,
                cost = cost,
                resource = step.resource,
                seconds = seconds,
            )
        }
        return all.groupBy { it.resource }
            .mapValues { (_, list) ->
                list.sortedWith(compareByDescending<SpendRecommendation> { it.cost }.thenBy { it.seconds })
                    .take(perResource)
            }
    }

    fun analyzeBuilderSchedule(
        busyFinishTimes: List<Long>,
        totalBuilders: Int,
        now: Long,
        collisionWindowSec: Long = 2 * 3600L,
    ): BuilderScheduleAnalysis {
        val sorted = busyFinishTimes.filter { it > now }.sorted()
        val collisions = mutableListOf<BuilderCollision>()
        for (i in 0 until sorted.size - 1) {
            val gap = sorted[i + 1] - sorted[i]
            if (gap <= collisionWindowSec) {
                collisions += BuilderCollision(sorted[i], sorted[i + 1], gap)
            }
        }
        var bestMid: Long? = null
        var bestSpan = 0L
        if (sorted.isNotEmpty()) {
            val points = listOf(now) + sorted + listOf(sorted.last() + 4 * 86_400L)
            for (i in 0 until points.size - 1) {
                val span = points[i + 1] - points[i]
                if (span > bestSpan && span >= 8 * 3600L) {
                    bestSpan = span
                    bestMid = points[i] + span / 2L
                }
            }
        }
        val targetOffset = bestMid?.let { (it - now).coerceAtLeast(3600L) }
        val minIdeal = targetOffset?.let { (it - maxOf(2 * 3600L, bestSpan / 6L)).coerceAtLeast(3600L) }
        val maxIdeal = targetOffset?.let { it + maxOf(2 * 3600L, bestSpan / 6L) }
        return BuilderScheduleAnalysis(
            busyCount = sorted.size,
            totalBuilders = totalBuilders,
            freeNow = (totalBuilders - sorted.size).coerceAtLeast(0),
            sortedFinishes = sorted,
            collisions = collisions,
            idealMinSec = minIdeal,
            idealMaxSec = maxIdeal,
        )
    }

    /**
     * Simulates applying [potionCount] 10x/1h potions starting now across active home-village jobs
     * of [slotType]. Each hour at 10x covers 10h of progress (saving up to 9h real time per potion).
     */
    fun simulatePotions(
        export: VillageExport?,
        engine: TimerEngine,
        state: AppState,
        now: Long,
        slotType: PotionSlotType,
        potionCount: Int,
        names: NameMap,
        sleepWindow: SleepWindow? = null,
        zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
    ): List<SimulatedJob> {
        if (export == null || potionCount <= 0) return emptyList()
        val targetCategory = when (slotType) {
            PotionSlotType.BUILDER -> JobCategory.BUILDER
            PotionSlotType.LAB -> JobCategory.LAB
            PotionSlotType.PET -> JobCategory.PET
        }
        val boostRealSec = potionCount * 3600L
        val boostWorkSec = potionCount * 10L * 3600L
        val hasSleep = sleepWindow != null && sleepWindow.startMin != sleepWindow.endMin
        return export.jobs.filter { it.category == targetCategory }.mapNotNull { job ->
            val finishAt = engine.finishTime(job, export, state.links, state.boosts, state.activeBoosts.modifiers, state.eventSettings.events)
            val before = finishAt - now
            if (before <= Finish.GRACE_SEC) return@mapNotNull null
            val after = if (before <= boostWorkSec) {
                (before / 10L).coerceAtLeast(60L)
            } else {
                before - (boostWorkSec - boostRealSec)
            }
            val sleepFlag = hasSleep && slotType == PotionSlotType.BUILDER && sleepWindow!!.asleep(now + after, zone)
            SimulatedJob(
                jobKey = job.key,
                dataId = job.dataId,
                name = names.title(job),
                levelLabel = if (job.isNewBuilding) "1" else job.targetLevel.toString(),
                beforeRemainingSec = before,
                afterRemainingSec = after,
                savedSec = (before - after).coerceAtLeast(0L),
                finishesDuringSleep = sleepFlag,
            )
        }.sortedBy { it.afterRemainingSec }
    }

    fun rankBookCandidates(
        export: VillageExport?,
        engine: TimerEngine,
        state: AppState,
        now: Long,
        names: NameMap,
    ): List<BookCandidate> {
        if (export == null) return emptyList()
        return export.jobs.mapNotNull { job ->
            val finishAt = engine.finishTime(job, export, state.links, state.boosts, state.activeBoosts.modifiers, state.eventSettings.events)
            val left = finishAt - now
            if (left <= Finish.GRACE_SEC) return@mapNotNull null
            val kind = when (job.source) {
                JobSource.HERO, JobSource.BB_HERO -> BookKind.HEROES
                JobSource.UNIT, JobSource.BB_UNIT -> BookKind.FIGHTING
                JobSource.SPELL -> BookKind.SPELLS
                else -> BookKind.BUILDING
            }
            BookCandidate(
                jobKey = job.key,
                dataId = job.dataId,
                name = names.title(job),
                targetLevel = job.targetLevel,
                remainingSec = left,
                bookKind = kind,
            )
        }.sortedByDescending { it.remainingSec }
    }

    fun findCwlConflicts(
        export: VillageExport?,
        engine: TimerEngine,
        state: AppState,
        now: Long,
        events: List<GameEvent>,
        names: NameMap,
    ): List<CwlConflict> {
        if (export == null) return emptyList()
        val cwlWars = events.firstOrNull { it.id == GameEvents.CWL_WARS } ?: return emptyList()
        val activeOrSoon = cwlWars.active || cwlWars.startsAt - now <= 10 * 86_400L
        if (!activeOrSoon) return emptyList()
        val gate = if (cwlWars.active) now else cwlWars.startsAt
        return export.jobs.mapNotNull { job ->
            val isHero = job.source == JobSource.HERO
            val isOffense = job.dataId in OFFENSE_BUILDING_IDS
            if (!isHero && !isOffense) return@mapNotNull null
            val finishAt = engine.finishTime(job, export, state.links, state.boosts, state.activeBoosts.modifiers, state.eventSettings.events)
            if (finishAt <= gate || Finish.isDone(finishAt, now)) return@mapNotNull null
            CwlConflict(
                jobKey = job.key,
                dataId = job.dataId,
                name = names.title(job),
                targetLevel = job.targetLevel,
                finishAt = finishAt,
                overlapSec = finishAt - gate,
                isHero = isHero,
                cwlActiveNow = cwlWars.active,
            )
        }.sortedWith(compareByDescending<CwlConflict> { it.isHero }.thenBy { it.finishAt })
    }

    /**
     * Estimates days needed to farm remaining equipment ores from daily Star Bonus ([league])
     * plus optional Clan Wars (assumed ~50% win rate average per war every ~2.3 days when [warsPerWeek] > 0).
     */
    fun estimateOreDays(
        neededShiny: Long,
        neededGlowy: Long,
        neededStarry: Long,
        league: OreLeague,
        warsPerWeek: Int = 2,
        includeProspector: Boolean = false,
    ): OreEstimate {
        // Average ore per TH15-17 war (~70% win-weighted yield: ~950 shiny, ~35 glowy, ~4.5 starry) scaled by wars/7 days.
        val warFactor = warsPerWeek.coerceIn(0, 3) / 7.0
        val pShiny = if (includeProspector) 2000.0 * 0.25 else 0.0
        val pGlowy = if (includeProspector) 120.0 * 0.50 else 0.0
        val pStarry = if (includeProspector) 2.0 else 0.0
        val dailyShiny = league.shinyPerDay + warFactor * 950.0 + pShiny
        val dailyGlowy = league.glowyPerDay + warFactor * 35.0 + pGlowy
        val dailyStarry = league.starryPerDay + warFactor * 4.5 + pStarry
        val dShiny = if (neededShiny <= 0) 0 else ceil(neededShiny / dailyShiny.coerceAtLeast(1.0)).toInt()
        val dGlowy = if (neededGlowy <= 0) 0 else ceil(neededGlowy / dailyGlowy.coerceAtLeast(1.0)).toInt()
        val dStarry = if (neededStarry <= 0) 0 else if (dailyStarry <= 0.0) 999 else ceil(neededStarry / dailyStarry).toInt()
        return OreEstimate(dShiny, dGlowy, dStarry, maxOf(dShiny, dGlowy, dStarry))
    }

    fun helperStatuses(export: VillageExport?, now: Long): List<HelperStatus> {
        if (export == null) return emptyList()
        return export.helpers.filter { it.level > 0 }.mapNotNull { h ->
            val role = when (h.dataId) {
                GameIds.HELPER_BUILDERS_APPRENTICE -> HelperRole.APPRENTICE
                GameIds.HELPER_LAB_ASSISTANT -> HelperRole.LAB_ASSISTANT
                GameIds.HELPER_ALCHEMIST -> HelperRole.ALCHEMIST
                GameIds.HELPER_PROSPECTOR -> HelperRole.PROSPECTOR
                else -> return@mapNotNull null
            }
            val readyAt = export.timestamp + h.cooldown.coerceAtLeast(0L)
            HelperStatus(
                dataId = h.dataId,
                role = role,
                level = h.level,
                readyAt = readyAt,
                remainingCooldownSec = (readyAt - now).coerceAtLeast(0L),
            )
        }.sortedBy { it.role.ordinal }
    }

    /** Tracks the 3 numeric Builder Base requirements toward B.O.B (6th Home Village builder). */
    fun bobProgress(export: VillageExport?, data: MaxData, names: NameMap): BobProgress? {
        if (export == null) return null
        if (export.hasBobsHut) {
            return BobProgress(
                unlocked = true,
                troop = BobRequirementProgress(18, 18),
                defense = BobRequirementProgress(9, 9),
                heroes = BobRequirementProgress(45, 45),
                gearUps = BobRequirementProgress(3, 3),
            )
        }
        if (Bedtime.builderHall(export) == null) return null

        var bestTroopId: Int? = null
        var bestTroopLvl = 0
        var bestDefId: Int? = null
        var bestDefLvl = 0
        var heroSum = 0

        for ((id, levels) in export.ownedLevels) {
            val item = data.items[id] ?: continue
            val top = levels.maxOrNull() ?: 0
            when {
                item.kind == 'S' && top > bestTroopLvl -> {
                    bestTroopLvl = top
                    bestTroopId = id
                }
                item.kind == 'B' && item.category == 'd' && top > bestDefLvl -> {
                    bestDefLvl = top
                    bestDefId = id
                }
                item.kind == 'M' -> heroSum += top
            }
        }
        return BobProgress(
            unlocked = false,
            troop = BobRequirementProgress(bestTroopLvl.coerceAtMost(18), 18, bestTroopId?.let(names::name)),
            defense = BobRequirementProgress(bestDefLvl.coerceAtMost(9), 9, bestDefId?.let(names::name)),
            heroes = BobRequirementProgress(heroSum.coerceAtMost(45), 45),
            gearUps = BobRequirementProgress(export.gearUpCount.coerceIn(0, 3), 3),
        )
    }

    /** Key offensive Town Hall upgrades (Army Camps, CC, Lab, Barracks, Spell Factories, Heroes, Blacksmith, Pet House). */
    fun offenseChecklist(road: RoadToMax): OffenseChecklist {
        val list = road.items
            .filter { it.id in OFFENSE_CHECKLIST_IDS || it.group == 'h' }
            .sortedWith(compareByDescending<RoadItem> { it.levelsLeft }.thenBy { it.group == 'h' }.thenBy { it.id })
        var have = 0L
        var max = 0L
        for (item in list) {
            have += item.levels.sumOf { it.coerceAtMost(item.maxLevel).toLong() }
            max += item.count.toLong() * item.maxLevel
        }
        return OffenseChecklist(list, LevelShare(have, max))
    }

    /** Estimates daily/weekly hours saved by Apprentice & Lab Assistant and which active upgrade gains the most. */
    fun helperRoiAnalysis(
        export: VillageExport?,
        engine: TimerEngine,
        state: AppState,
        now: Long,
        names: NameMap,
    ): List<HelperRoiInfo> {
        if (export == null) return emptyList()
        val out = mutableListOf<HelperRoiInfo>()
        for (h in export.helpers.filter { it.level > 0 }) {
            val role = when (h.dataId) {
                GameIds.HELPER_BUILDERS_APPRENTICE -> HelperRole.APPRENTICE
                GameIds.HELPER_LAB_ASSISTANT -> HelperRole.LAB_ASSISTANT
                else -> continue
            }
            val targetCat = if (role == HelperRole.APPRENTICE) JobCategory.BUILDER else JobCategory.LAB
            val dailyHours = h.level
            val jobs = export.jobs.filter { it.category == targetCat && !it.isGoblin }
            var bestName: String? = null
            var bestSavedHours = 0
            for (job in jobs) {
                val fin = engine.finishTime(job, export, state.links, state.boosts, state.activeBoosts.modifiers, state.eventSettings.events)
                val remSec = (fin - now).coerceAtLeast(0L)
                if (remSec <= Finish.GRACE_SEC) continue
                // Every 24h cycle with a helper saves ~`level` hours up to the full remaining duration.
                val cycleSpan = (23L + 1L) * 3600L
                val sessions = ((remSec / cycleSpan) + 1L).coerceAtLeast(1L)
                val estHours = minOf((sessions * dailyHours).toLong(), remSec / 3600L).toInt()
                if (estHours > bestSavedHours) {
                    bestSavedHours = estHours
                    bestName = "${names.title(job)} ➛ ${job.targetLevel}"
                }
            }
            out += HelperRoiInfo(
                role = role,
                level = h.level,
                hoursSavedPerDay = dailyHours,
                hoursSavedPerWeek = dailyHours * 7,
                bestJobName = bestName,
                bestJobSavedHours = bestSavedHours,
            )
        }
        return out
    }

    /** Estimates real calendar finish dates (with Apprentice & Lab Assistant pace) and Town Hall bottleneck. */
    fun roadForecast(road: RoadToMax, export: VillageExport?, builders: Int, now: Long): RoadForecast {
        val n = builders.coerceAtLeast(1)
        val apprenticeLvl = export?.helper(GameIds.HELPER_BUILDERS_APPRENTICE)?.level?.coerceAtLeast(0) ?: 0
        val labHelperLvl = export?.helper(GameIds.HELPER_LAB_ASSISTANT)?.level?.coerceAtLeast(0) ?: 0
        val builderRatio = (n * 23.0) / (n * 23.0 + apprenticeLvl)
        val labRatio = 23.0 / (23.0 + labHelperLvl)

        val builderSec = (road.builderSeconds(n) * builderRatio).toLong().coerceAtLeast(0L)
        val labSec = (road.lab.seconds * labRatio).toLong().coerceAtLeast(0L)
        val petSec = road.pets.seconds.coerceAtLeast(0L)
        val heroSec = (road.heroSeconds(n) * builderRatio).toLong().coerceAtLeast(0L)

        val bDays = ceil(builderSec / 86_400.0).toLong()
        val lDays = ceil(labSec / 86_400.0).toLong()
        val pDays = ceil(petSec / 86_400.0).toLong()
        val hDays = ceil(heroSec / 86_400.0).toLong()

        val sorted = listOf(bDays, lDays, pDays).sortedDescending()
        val maxDays = sorted.first()
        val secondDays = sorted.getOrElse(1) { 0L }
        val gap = (maxDays - secondDays).coerceAtLeast(0L)

        val bottleneck = when {
            maxDays == 0L -> RoadBottleneck.BALANCED
            lDays == maxDays && gap >= 3L -> RoadBottleneck.LAB
            pDays == maxDays && gap >= 3L -> RoadBottleneck.PETS
            bDays == maxDays && gap >= 3L -> {
                if (hDays > lDays && hDays >= (bDays * 0.70).toLong()) RoadBottleneck.HEROES
                else RoadBottleneck.BUILDERS
            }
            else -> RoadBottleneck.BALANCED
        }

        return RoadForecast(
            builderDaysWithHelpers = bDays,
            builderFinishEpoch = now + builderSec,
            labDaysWithHelper = lDays,
            labFinishEpoch = now + labSec,
            petDays = pDays,
            bottleneck = bottleneck,
            bottleneckGapDays = gap,
        )
    }

    /** Simulates how many lowest-level walls can be upgraded immediately with [budgetResources]. */
    fun simulateWallsForLoot(
        road: RoadToMax,
        data: MaxData,
        budgetResources: Long,
        builderPercent: Int = 0,
        reEngagement: Boolean = false,
    ): WallSimResult {
        val wallsItem = road.items.firstOrNull { it.group == 'w' }
            ?: return WallSimResult(0, 0L, 0, 0)
        val steps = data.items[wallsItem.id]?.steps.orEmpty()
        val totalLeft = wallsItem.levelsLeft
        if (totalLeft <= 0 || budgetResources <= 0L) {
            return WallSimResult(0, 0L, totalLeft, totalLeft)
        }
        val factor = GoldPassReduction(builderPercent = builderPercent, reEngagement = reEngagement).effectiveFactor(builderPercent)
        val counts = IntArray(wallsItem.maxLevel + 1)
        for (lvl in wallsItem.levels) {
            val c = lvl.coerceIn(0, wallsItem.maxLevel)
            counts[c]++
        }
        var budget = budgetResources
        var upgraded = 0
        var spent = 0L
        for (lvl in 0 until wallsItem.maxLevel) {
            val avail = counts[lvl]
            if (avail <= 0) continue
            val rawCost = steps.getOrNull(lvl)?.cost ?: continue
            val unitCost = if (factor < 0.999999) Math.round(rawCost * factor).coerceAtLeast(1L) else rawCost.coerceAtLeast(1L)
            val affordable = (budget / unitCost).toInt().coerceAtMost(avail)
            if (affordable > 0) {
                upgraded += affordable
                val used = affordable * unitCost
                spent += used
                budget -= used
                counts[lvl + 1] += affordable
            }
            if (affordable < avail) break
        }
        return WallSimResult(
            upgradedWalls = upgraded,
            spentCost = spent,
            wallsLeftAfter = (totalLeft - upgraded).coerceAtLeast(0),
            unupgradedTotal = totalLeft,
        )
    }

    private val ALCHEMIST_TIERS = listOf(
        Triple(1_500_000L, 10_000L, 1),
        Triple(2_250_000L, 15_000L, 2),
        Triple(3_000_000L, 20_000L, 4),
        Triple(4_500_000L, 30_000L, 5),
        Triple(6_000_000L, 40_000L, 7),
        Triple(7_500_000L, 50_000L, 9),
        Triple(10_500_000L, 70_000L, 10),
    )

    private val EQUIPMENT_HERO_MAP = mapOf(
        // Barbarian King
        90000000 to EquipmentHero.KING,
        90000001 to EquipmentHero.KING,
        90000008 to EquipmentHero.KING,
        90000010 to EquipmentHero.KING,
        90000011 to EquipmentHero.KING,
        90000014 to EquipmentHero.KING,
        90000032 to EquipmentHero.KING,
        90000051 to EquipmentHero.KING,
        // Archer Queen
        90000002 to EquipmentHero.QUEEN,
        90000003 to EquipmentHero.QUEEN,
        90000015 to EquipmentHero.QUEEN,
        90000016 to EquipmentHero.QUEEN,
        90000017 to EquipmentHero.QUEEN,
        90000020 to EquipmentHero.QUEEN,
        90000039 to EquipmentHero.QUEEN,
        90000048 to EquipmentHero.QUEEN,
        // Grand Warden
        90000004 to EquipmentHero.WARDEN,
        90000005 to EquipmentHero.WARDEN,
        90000019 to EquipmentHero.WARDEN,
        90000022 to EquipmentHero.WARDEN,
        90000024 to EquipmentHero.WARDEN,
        90000034 to EquipmentHero.WARDEN,
        90000041 to EquipmentHero.WARDEN,
        // Royal Champion
        90000006 to EquipmentHero.CHAMPION,
        90000007 to EquipmentHero.CHAMPION,
        90000009 to EquipmentHero.CHAMPION,
        90000012 to EquipmentHero.CHAMPION,
        90000013 to EquipmentHero.CHAMPION,
        90000040 to EquipmentHero.CHAMPION,
        90000050 to EquipmentHero.CHAMPION,
        // Minion Prince
        90000035 to EquipmentHero.PRINCE,
        90000042 to EquipmentHero.PRINCE,
        90000043 to EquipmentHero.PRINCE,
        90000044 to EquipmentHero.PRINCE,
        90000047 to EquipmentHero.PRINCE,
        90000049 to EquipmentHero.PRINCE,
        90000061 to EquipmentHero.PRINCE,
        // Dragon Duke
        90000052 to EquipmentHero.DUKE,
        90000053 to EquipmentHero.DUKE,
        90000056 to EquipmentHero.DUKE,
        90000057 to EquipmentHero.DUKE,
        90000059 to EquipmentHero.DUKE,
        90000060 to EquipmentHero.DUKE,
    )

    /** Analyzes Alchemist daily conversion capacity and highest resource demand on Road to max. */
    fun alchemistAnalysis(export: VillageExport?, road: RoadToMax?, now: Long): AlchemistPlan? {
        val helper = export?.helper(GameIds.HELPER_ALCHEMIST)?.takeIf { it.level > 0 } ?: return null
        val tier = ALCHEMIST_TIERS[(helper.level - 1).coerceIn(0, ALCHEMIST_TIERS.lastIndex)]
        val timed = if (road != null) road.builderWork + road.lab + road.pets else RoadTotals()
        val goldDays = timed.gold.toDouble() / tier.first.coerceAtLeast(1L)
        val elixirDays = timed.elixir.toDouble() / tier.first.coerceAtLeast(1L)
        val darkDays = timed.darkElixir.toDouble() / tier.second.coerceAtLeast(1L)
        val suggested = when {
            darkDays >= goldDays && darkDays >= elixirDays && timed.darkElixir > 0L -> 2
            elixirDays >= goldDays && timed.elixir > 0L -> 1
            else -> 0
        }
        val readyAt = export.timestamp + helper.cooldown.coerceAtLeast(0L)
        return AlchemistPlan(
            level = helper.level,
            readyInSec = (readyAt - now).coerceAtLeast(0L),
            maxGoldElixir = tier.first,
            maxDarkElixir = tier.second,
            bonusPercent = tier.third,
            suggestedTargetResource = suggested,
            goldLeft = timed.gold,
            elixirLeft = timed.elixir,
            darkLeft = timed.darkElixir,
        )
    }

    /** Builds a filterable Hero Equipment & Ores summary with next +3 breakpoints. */
    fun equipmentOverview(road: RoadToMax, data: MaxData, names: NameMap): EquipmentOverviewSummary {
        var totalShiny = 0L
        var totalGlowy = 0L
        var totalStarry = 0L
        val out = road.items.filter { it.group == 'e' }.map { item ->
            val maxItem = data.items[item.id]
            val steps = maxItem?.steps.orEmpty()
            val cur = item.lowest.coerceAtLeast(1)
            val cap = item.maxLevel
            val isEpic = steps.size > 18
            val nextMilestone = (((cur / 3) + 1) * 3).coerceAtMost(cap)
            var mShiny = 0L; var mGlowy = 0L; var mStarry = 0L
            var tShiny = 0L; var tGlowy = 0L; var tStarry = 0L
            for (i in cur until cap) {
                val st = steps.getOrNull(i) ?: continue
                val sh = if (st.resource == 6) st.cost else 0L
                tShiny += sh; tGlowy += st.glowyOre; tStarry += st.starryOre
                if (i < nextMilestone) {
                    mShiny += sh; mGlowy += st.glowyOre; mStarry += st.starryOre
                }
            }
            totalShiny += tShiny; totalGlowy += tGlowy; totalStarry += tStarry
            val resolvedName = names.name(item.id).let { localized ->
                if (localized.startsWith("#") && !item.name.isNullOrBlank()) item.name else localized
            }
            EquipmentItemStatus(
                id = item.id,
                name = resolvedName,
                hero = EQUIPMENT_HERO_MAP[item.id] ?: EquipmentHero.OTHER,
                level = cur,
                maxLevel = cap,
                isEpic = isEpic,
                nextMilestone = nextMilestone,
                milestoneShiny = mShiny,
                milestoneGlowy = mGlowy,
                milestoneStarry = mStarry,
                remainingShiny = tShiny,
                remainingGlowy = tGlowy,
                remainingStarry = tStarry,
            )
        }.sortedWith(compareBy<EquipmentItemStatus> { it.maxed }.thenByDescending { it.isEpic }.thenBy { it.level }.thenBy { it.id })
        return EquipmentOverviewSummary(out, totalShiny, totalGlowy, totalStarry)
    }

    /** Evaluates Town Hall upgrade readiness comparing offense & heroes against defenses and walls. */
    fun thReadinessAnalysis(road: RoadToMax): ThReadinessReport {
        val offenseDone = offenseChecklist(road).share.done ?: 1.0
        val defenseDone = (road.work.defences + road.work.traps).done ?: 1.0
        val wallsDone = road.work.walls.done ?: 1.0
        val overallDone = road.work.overall ?: 1.0
        val status = when {
            offenseDone < 0.75 -> ThReadinessStatus.RUSHED_OFFENSE
            overallDone >= 0.90 && offenseDone >= 0.90 -> ThReadinessStatus.READY
            defenseDone < 0.65 && offenseDone >= 0.80 -> ThReadinessStatus.RUSHED_DEFENSE
            else -> ThReadinessStatus.ALMOST_READY
        }
        return ThReadinessReport(
            status = status,
            offensePct = (offenseDone * 100).toInt().coerceIn(0, 100),
            defensePct = (defenseDone * 100).toInt().coerceIn(0, 100),
            wallsPct = (wallsDone * 100).toInt().coerceIn(0, 100),
            overallPct = (overallDone * 100).toInt().coerceIn(0, 100),
        )
    }

    private val GEM_MINE_RATES_PER_DAY = listOf(2.16, 2.40, 2.64, 2.88, 3.12, 3.36, 3.84, 4.32, 4.80, 5.04)
    private val APPRENTICE_GEM_COSTS = listOf(500, 500, 750, 750, 1000, 1000, 1000, 1000)
    private val LAB_ASSISTANT_GEM_COSTS = listOf(0, 500, 500, 500, 750, 750, 750, 750, 1000, 1000, 1000, 1000)
    private val ALCHEMIST_GEM_COSTS = listOf(100, 250, 500, 1000, 1000, 1500, 1500)

    /** Analyzes passive Gem Mine + Clock Tower gem income and remaining gem cost to max the Helper Hut. */
    fun gemEconomyAnalysis(export: VillageExport?): GemEconomyReport {
        val mineLvl = export?.collection?.gemMineLevel?.takeIf { it > 0 }?.coerceIn(1, GEM_MINE_RATES_PER_DAY.size)
        val baseRate = mineLvl?.let { GEM_MINE_RATES_PER_DAY[it - 1] } ?: 0.0
        val ctLvl = export?.clockTowerLevel?.takeIf { it > 0 }
        val ctBonusRatio = if (ctLvl != null && baseRate > 0.0) {
            ClockTowerData.timeSavedSec(ClockTowerData.durationSecForLevel(ctLvl)) / 86_400.0
        } else 0.0
        val effectiveDaily = baseRate * (1.0 + ctBonusRatio)
        val perMonth = Math.round(effectiveDaily * 30.0).toInt()

        val appLvl = (export?.helper(GameIds.HELPER_BUILDERS_APPRENTICE)?.level ?: 0).coerceIn(0, APPRENTICE_GEM_COSTS.size)
        val labLvl = (export?.helper(GameIds.HELPER_LAB_ASSISTANT)?.level ?: 0).coerceIn(0, LAB_ASSISTANT_GEM_COSTS.size)
        val alcLvl = (export?.helper(GameIds.HELPER_ALCHEMIST)?.level ?: 0).coerceIn(0, ALCHEMIST_GEM_COSTS.size)

        val appLeft = APPRENTICE_GEM_COSTS.drop(appLvl).sum()
        val labLeft = LAB_ASSISTANT_GEM_COSTS.drop(labLvl).sum()
        val alcLeft = ALCHEMIST_GEM_COSTS.drop(alcLvl).sum()

        val options = buildList {
            if (appLvl < APPRENTICE_GEM_COSTS.size) add(HelperRole.APPRENTICE to APPRENTICE_GEM_COSTS[appLvl])
            if (labLvl < LAB_ASSISTANT_GEM_COSTS.size) add(HelperRole.LAB_ASSISTANT to LAB_ASSISTANT_GEM_COSTS[labLvl])
            if (alcLvl < ALCHEMIST_GEM_COSTS.size) add(HelperRole.ALCHEMIST to ALCHEMIST_GEM_COSTS[alcLvl])
        }
        val best = options.minWithOrNull(compareBy<Pair<HelperRole, Int>> { it.second }.thenBy { it.first.ordinal })

        return GemEconomyReport(
            gemMineLevel = mineLvl,
            baseGemsPerDay = baseRate,
            gemsPerDayWithClockTower = effectiveDaily,
            gemsPerMonth = perMonth,
            gemsLeftApprentice = appLeft,
            gemsLeftLabAssistant = labLeft,
            gemsLeftAlchemist = alcLeft,
            totalHelperGemsLeft = appLeft + labLeft + alcLeft,
            nextBestRole = best?.first,
            nextBestCostGems = best?.second ?: 0,
        )
    }

    /** Compares Hammer of Building (120 CWL medals) vs 4 Builder Potions (30 each = 36h * builders saved). */
    fun analyzeCwlMedals(
        road: RoadToMax?,
        data: MaxData,
        names: NameMap,
        builders: Int,
        limit: Int = 5,
    ): HammerVsPotionReport {
        val n = builders.coerceAtLeast(1)
        val breakEvenSec = 36L * 3600L * n
        if (road == null) return HammerVsPotionReport(n, breakEvenSec, emptyList())
        val out = mutableListOf<HammerCandidate>()
        for (item in road.items) {
            if (item.group !in setOf('b', 'd', 't', 'g') || item.maxed) continue
            val steps = data.items[item.id]?.steps.orEmpty()
            val seenLevels = HashSet<Int>()
            for (lvl in item.levels) {
                if (lvl >= item.maxLevel) continue
                val nextLvl = lvl + 1
                if (!seenLevels.add(nextLvl)) continue
                val step = steps.getOrNull(lvl) ?: continue
                if (step.seconds > breakEvenSec) {
                    val localized = names.name(item.id)
                    val title = if (!localized.startsWith("#")) localized else (item.name ?: "#${item.id}")
                    out += HammerCandidate(
                        id = item.id,
                        name = title,
                        targetLevel = nextLvl,
                        seconds = step.seconds,
                        cost = step.cost,
                        resource = step.resource,
                        hoursSavedVsPotions = (step.seconds - breakEvenSec) / 3600L,
                    )
                }
            }
        }
        return HammerVsPotionReport(
            builders = n,
            fourPotionsTotalBuilderSec = breakEvenSec,
            candidates = out.sortedByDescending { it.seconds }.take(limit),
        )
    }
}
