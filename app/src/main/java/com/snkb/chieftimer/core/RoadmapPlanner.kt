package com.snkb.chieftimer.core

import kotlin.math.ceil

enum class RoadmapStyle(val defaultHeroBuilders: Int) {
    /** Anti-rush: levels lagging/Lv1 defenses and core buildings first while keeping heroes steady. */
    CATCH_UP(2),
    /** War / CWL focus: offensive buildings, Hero Hall, Clan Castle, Lab, and primary war heroes first. */
    OFFENSE_WAR(2),
    /** Balanced progression across offense, heroes, guardians, and defenses. */
    BALANCED(1),
    /** Heavy core defenses first (Monolith, Scattershots, Spell Towers, Eagle, TH17+ merged/new defenses). */
    HEAVY_DEFENSE(0),
}

enum class RoadmapReason {
    PINNED,
    HERO_SLOT,
    NEW_OR_LOW,
    OFFENSE_CORE,
    HEAVY_DEFENSE,
    GUARDIAN,
    CATCH_UP_GAP,
    STORAGE_FARM,
    BALANCED_STEP,
}

enum class ApprenticeAction {
    ACTIVE_KEEP,
    MOVE_TO_NEXT,
    ASSIGN_HERE,
}

data class RoadmapRecommendation(
    val style: RoadmapStyle,
    val offensePct: Int,
    val defensePct: Int,
    val overallPct: Int,
    val laggingDefenses: Int,
)

data class ActiveSlotInfo(
    val dataId: Int,
    val name: String,
    val fromLevel: Int,
    val toLevel: Int,
    val remainingSec: Long,
    val finishAt: Long,
    val isHero: Boolean,
    val hasApprentice: Boolean,
)

data class PlannedUpgrade(
    val dataId: Int,
    val name: String,
    val fromLevel: Int,
    val toLevel: Int,
    val maxLevel: Int,
    val seconds: Long,
    val cost: Long,
    val resource: Int,
    val reason: RoadmapReason,
    val isPinned: Boolean = false,
    val isHero: Boolean = false,
)

data class BuilderLanePlan(
    val slotNumber: Int,
    val current: ActiveSlotInfo?,
    val immediateNext: PlannedUpgrade?,
    val followUps: List<PlannedUpgrade>,
    val apprenticeAction: ApprenticeAction?,
    val apprenticeNextTarget: String? = null,
)

data class LabRoadmap(
    val activeJobId: Int?,
    val activeJobName: String?,
    val activeTargetLevel: Int?,
    val activeRemainingSec: Long?,
    val assistantLevel: Int,
    val assistantLinked: Boolean,
    val nextResearch: List<PlannedUpgrade>,
)

sealed interface RoadmapRule {
    data class HeroAllocationRule(
        val heroSlots: Int,
        val heroNames: List<String>,
        val style: RoadmapStyle,
    ) : RoadmapRule

    data class ApprenticeFocusRule(
        val level: Int,
        val activeName: String?,
        val nextTargetName: String?,
        val nextTargetMax: Int?,
    ) : RoadmapRule

    data class WallOverflowRule(
        val count: Int,
        val level: Int,
        val unitCost: Long,
        val goldPassPct: Int,
    ) : RoadmapRule

    data class MagicItemsRule(
        val topHeroName: String?,
        val topHeroLevel: Int?,
        val topHeroSec: Long?,
        val topBuildingName: String?,
        val topBuildingLevel: Int?,
        val topBuildingSec: Long?,
        val hammerBreakEvenDays: Int,
    ) : RoadmapRule

    data class CwlCautionRule(
        val daysAway: Int,
        val activeNow: Boolean,
    ) : RoadmapRule
}

data class HelperLevelImpact(
    val level: Int,
    val hoursSavedPerCycle: Int,
    val stepGemCost: Int,
    val totalDays: Long,
    val savedVsZeroDays: Long,
    val deltaDaysFromPrev: Long,
    val gainVsCurrentDays: Long,
)

data class HelperImpactSummary(
    val role: HelperRole,
    val currentLevel: Int,
    val maxLevel: Int,
    val baseDaysNoHelper: Long,
    val currentDays: Long,
    val maxLevelDays: Long,
    val gemsToNextLevel: Int?,
    val gemsToMax: Int,
    val levels: List<HelperLevelImpact>,
)

data class VillageRoadmap(
    val townHall: Int,
    val style: RoadmapStyle,
    val recommended: RoadmapRecommendation,
    val totalBuilders: Int,
    val busyBuilders: Int,
    val heroBuilders: Int,
    val goldPassBuilderPct: Int,
    val goldPassResearchPct: Int,
    val apprenticeLevel: Int,
    val labAssistantLevel: Int,
    val firstFreeSec: Long?,
    val lastFreeSec: Long?,
    val lanes: List<BuilderLanePlan>,
    val lab: LabRoadmap,
    val rules: List<RoadmapRule>,
    val apprenticeImpact: HelperImpactSummary,
    val labAssistantImpact: HelperImpactSummary,
)

/**
 * Pure-Kotlin builder-by-builder Village Roadmap planner.
 * Computes active builder release order, adaptive playstyle recommendations, next upgrades per slot,
 * Apprentice / Lab Assistant guidance, and dynamic Golden Rules from any synced Home Village export.
 */
object RoadmapPlanner {
    private val OFFENSE_TIER1 = setOf(
        1000014, // Clan Castle
        1000071, // Hero Hall
        1000000, // Army Camp
        1000007, // Laboratory
        1000070, // Blacksmith
        1000068, // Pet House
    )

    private val OFFENSE_TIER2 = setOf(
        1000006, // Barracks
        1000026, // Dark Barracks
        1000020, // Spell Factory
        1000029, // Dark Spell Factory
        1000059, // Workshop
        1000106, // Squad Barracks
        1000105, // Guardian Shrine
    )

    private val HEAVY_CORE_DEFENSES = setOf(
        1000077, // Monolith
        1000067, // Scattershot
        1000072, // Spell Tower
        1000031, // Eagle Artillery
        1000079, // Multi-Gear Tower
        1000084, // Multi-Archer Tower
        1000085, // Ricochet Cannon
        1000086, // Revenge Tower
        1000089, // Firespitter
        1000102, // Super Wizard Tower
        1000107, // Spiky Tower
        1000108, // Firecracker Tower
        1000027, // Inferno Tower
        1000021, // X-Bow
    )

    private val MID_DEFENSES = setOf(
        1000012, // Air Defense
        1000011, // Wizard Tower
        1000019, // Hidden Tesla
        1000032, // Bomb Tower
        1000028, // Air Sweeper
    )

    private val GUARDIAN_IDS = setOf(
        107000000, // Longshot
        107000001, // Smasher
        107000008, // Logger
    )

    private val STORAGE_IDS = setOf(
        1000003, // Elixir Storage
        1000005, // Gold Storage
        1000024, // Dark Elixir Storage
    )

    private val EXCLUDED_IDS = setOf(
        1000001, // Town Hall
        1000093, // Helper Hut
        1000097, // Crafting Station
    )

    private val HERO_ORDER_WAR = mapOf(
        28000007 to 0, // Dragon Duke
        28000004 to 1, // Royal Champion
        28000002 to 2, // Grand Warden
        28000001 to 3, // Archer Queen
        28000000 to 4, // Barbarian King
        28000006 to 5, // Minion Prince
    )

    private val BUILDER_GROUPS = setOf('b', 'd', 't', 'g', 'h')
    private val LAB_GROUPS = setOf('l', 'x', 'm')
    private val APPRENTICE_GEM_COSTS = listOf(500, 500, 750, 750, 1000, 1000, 1000, 1000)
    private val LAB_ASSISTANT_GEM_COSTS = listOf(0, 500, 500, 500, 750, 750, 750, 750, 1000, 1000, 1000, 1000)

    internal fun computeHelperImpact(
        role: HelperRole,
        currentLevel: Int,
        remainingSeconds: Long,
        parallelSlots: Int,
        gemCosts: List<Int>,
    ): HelperImpactSummary {
        val maxLevel = gemCosts.size
        val cur = currentLevel.coerceIn(0, maxLevel)
        val slots = parallelSlots.coerceAtLeast(1)
        val baseSec = remainingSeconds.coerceAtLeast(0L)
        fun daysAt(lvl: Int): Long {
            if (baseSec == 0L) return 0L
            val ratio = (slots * 23.0) / (slots * 23.0 + lvl)
            return ceil((baseSec * ratio) / 86_400.0).toLong()
        }
        val baseDays = daysAt(0)
        val curDays = daysAt(cur)
        val maxDays = daysAt(maxLevel)
        val levels = (0..maxLevel).map { lvl ->
            val days = daysAt(lvl)
            val prevDays = if (lvl == 0) days else daysAt(lvl - 1)
            HelperLevelImpact(
                level = lvl,
                hoursSavedPerCycle = lvl,
                stepGemCost = if (lvl == 0) 0 else gemCosts[lvl - 1],
                totalDays = days,
                savedVsZeroDays = (baseDays - days).coerceAtLeast(0L),
                deltaDaysFromPrev = (prevDays - days).coerceAtLeast(0L),
                gainVsCurrentDays = (curDays - days).coerceAtLeast(0L),
            )
        }
        return HelperImpactSummary(
            role = role,
            currentLevel = cur,
            maxLevel = maxLevel,
            baseDaysNoHelper = baseDays,
            currentDays = curDays,
            maxLevelDays = maxDays,
            gemsToNextLevel = if (cur < maxLevel) gemCosts[cur] else null,
            gemsToMax = gemCosts.drop(cur).sum(),
            levels = levels,
        )
    }

    /** Recommends the best [RoadmapStyle] for the current village based on offense/defense balance and lagging items. */
    fun recommendStyle(road: RoadToMax): RoadmapRecommendation {
        val readiness = StrategyPlanner.thReadinessAnalysis(road)
        var lagging = 0
        for (item in road.items) {
            if (item.group !in setOf('d', 'g') || item.maxLevel <= 0) continue
            for (lvl in item.levels) {
                if (lvl < item.maxLevel * 0.65 || (road.townHall >= 14 && lvl <= 2 && item.maxLevel >= 3)) {
                    lagging++
                }
            }
        }
        val style = when {
            readiness.overallPct < 65 || (readiness.defensePct < 60 && lagging >= 5) -> RoadmapStyle.CATCH_UP
            readiness.offensePct < 75 -> RoadmapStyle.OFFENSE_WAR
            readiness.defensePct < 75 && readiness.offensePct >= 85 -> RoadmapStyle.HEAVY_DEFENSE
            else -> RoadmapStyle.BALANCED
        }
        return RoadmapRecommendation(
            style = style,
            offensePct = readiness.offensePct,
            defensePct = readiness.defensePct,
            overallPct = readiness.overallPct,
            laggingDefenses = lagging,
        )
    }

    private data class CopyCandidate(
        val id: Int,
        val group: Char,
        val name: String,
        var currentLevel: Int,
        val maxLevel: Int,
        var inProgress: Boolean = false,
    )

    private data class ScoredCandidate(
        val copy: CopyCandidate,
        val nextLevel: Int,
        val seconds: Long,
        val cost: Long,
        val resource: Int,
        val score: Double,
        val reason: RoadmapReason,
        val isPinned: Boolean,
        val isHero: Boolean,
    )

    private fun scaleCost(cost: Long, percent: Int, reEngagement: Boolean = false): Long {
        if (cost <= 0L) return cost
        val factor = GoldPassReduction(builderPercent = percent, reEngagement = reEngagement).effectiveFactor(percent)
        if (factor >= 0.999999) return cost
        return Math.round(cost * factor).coerceAtLeast(1L)
    }

    private fun scaleSeconds(seconds: Long, percent: Int, reEngagement: Boolean = false): Long {
        if (seconds <= 0L) return seconds
        val factor = GoldPassReduction(builderPercent = percent, reEngagement = reEngagement).effectiveFactor(percent)
        if (factor >= 0.999999) return seconds
        return Math.round(seconds * factor).coerceAtLeast(1L)
    }

    private fun resolveName(item: RoadItem, names: NameMap): String {
        val localized = names.name(item.id)
        return if (!localized.startsWith("#")) localized else (item.name ?: localized)
    }

    fun compute(
        export: VillageExport,
        data: MaxData,
        names: NameMap,
        engine: TimerEngine,
        state: AppState,
        totalBuilders: Int,
        now: Long,
        goldPass: GoldPassReduction,
        selectedStyle: RoadmapStyle? = null,
        heroBuildersOverride: Int? = null,
        pinnedIds: List<Pair<Int, Int>> = emptyList(),
        cwlEvent: GameEvent? = null,
    ): VillageRoadmap? {
        val road = RoadToMaxCalc.compute(data, export) ?: return null
        val recommended = recommendStyle(road)
        val style = selectedStyle ?: recommended.style
        val builders = totalBuilders.coerceAtLeast(1)
        val heroSlotsCount = (heroBuildersOverride ?: style.defaultHeroBuilders).coerceIn(0, minOf(3, builders))

        val apprenticeLvl = export.helper(GameIds.HELPER_BUILDERS_APPRENTICE)?.level?.coerceAtLeast(0) ?: 0
        val labAssistantLvl = export.helper(GameIds.HELPER_LAB_ASSISTANT)?.level?.coerceAtLeast(0) ?: 0
        val apprenticeKey = state.links.apprenticeJobKey

        // Active regular builder jobs sorted soonest-to-finish first
        val activeJobs = export.regularBuilderJobs
            .map { job ->
                val finishAt = engine.finishTime(job, export, state.links, state.boosts, state.activeBoosts.modifiers, state.eventSettings.events)
                val rem = (finishAt - now).coerceAtLeast(0L)
                Triple(job, finishAt, rem)
            }
            .filter { (_, finishAt, _) -> !Finish.isDone(finishAt, now) }
            .sortedBy { it.second }

        val freeSlots = (builders - activeJobs.size).coerceAtLeast(0)
        val rawSlots: List<ActiveSlotInfo?> = List(freeSlots) { null } + activeJobs.take(builders).map { (job, finishAt, rem) ->
            ActiveSlotInfo(
                dataId = job.dataId,
                name = names.title(job),
                fromLevel = if (job.isNewBuilding) 0 else (job.targetLevel - 1).coerceAtLeast(0),
                toLevel = job.targetLevel,
                remainingSec = rem,
                finishAt = finishAt,
                isHero = job.source == JobSource.HERO,
                hasApprentice = apprenticeLvl > 0 && job.key == apprenticeKey,
            )
        }

        // Build per-copy mutable candidates, locking currently running copies so they aren't double-booked
        val copies = mutableListOf<CopyCandidate>()
        for (item in road.items) {
            if (item.group !in BUILDER_GROUPS || item.id in EXCLUDED_IDS) continue
            val itemName = resolveName(item, names)
            for (lvl in item.levels) {
                copies += CopyCandidate(
                    id = item.id,
                    group = item.group,
                    name = itemName,
                    currentLevel = lvl,
                    maxLevel = item.maxLevel,
                )
            }
        }
        for ((job, _, _) in activeJobs) {
            val match = copies.firstOrNull { !it.inProgress && it.id == job.dataId && it.currentLevel < job.targetLevel }
                ?: copies.firstOrNull { !it.inProgress && it.id == job.dataId && it.currentLevel == job.targetLevel }
            if (match != null) {
                match.currentLevel = job.targetLevel.coerceAtMost(match.maxLevel)
                match.inProgress = true
            }
        }

        // Choose which builder slots are dedicated to Heroes (prefer slots already upgrading a hero, then earliest)
        val heroSlotIndices = buildSet {
            if (heroSlotsCount > 0) {
                rawSlots.forEachIndexed { idx, slot ->
                    if (size < heroSlotsCount && slot?.isHero == true) add(idx)
                }
                rawSlots.forEachIndexed { idx, _ ->
                    if (size < heroSlotsCount) add(idx)
                }
            }
        }

        val pinnedSet = pinnedIds.toSet()

        fun scoreCandidate(
            copy: CopyCandidate,
            heroLane: Boolean,
            preferredHeroId: Int?,
        ): ScoredCandidate? {
            if (copy.currentLevel >= copy.maxLevel) return null
            val step = data.items[copy.id]?.steps?.getOrNull(copy.currentLevel) ?: return null
            if (step.seconds <= 0L) return null
            val nextLvl = copy.currentLevel + 1
            val isHero = copy.group == 'h'
            val isPinned = (copy.id to nextLvl) in pinnedSet || pinnedIds.any { it.first == copy.id && it.second <= nextLvl }
            val ratio = copy.currentLevel.toDouble() / copy.maxLevel.coerceAtLeast(1)

            if (heroLane) {
                if (!isHero) return null
                var score = 10_000.0
                if (preferredHeroId == copy.id) score += 2_000.0
                val warRank = HERO_ORDER_WAR[copy.id] ?: 9
                score += (10 - warRank) * 120.0
                score += (1.0 - ratio) * 400.0
                if (isPinned) score += 1_500.0
                return ScoredCandidate(
                    copy = copy,
                    nextLevel = nextLvl,
                    seconds = scaleSeconds(step.seconds, goldPass.builderPercent, goldPass.reEngagement),
                    cost = scaleCost(step.cost, goldPass.builderPercent, goldPass.reEngagement),
                    resource = step.resource,
                    score = score,
                    reason = if (isPinned) RoadmapReason.PINNED else RoadmapReason.HERO_SLOT,
                    isPinned = isPinned,
                    isHero = true,
                )
            }

            if (isHero) return null

            var score = 0.0
            var reason = RoadmapReason.BALANCED_STEP

            if (isPinned) {
                score += 50_000.0
                reason = RoadmapReason.PINNED
            } else {
                val isNewOrVeryLow = copy.currentLevel == 0 || (road.townHall >= 14 && copy.currentLevel <= 1 && copy.maxLevel >= 3)
                when (style) {
                    RoadmapStyle.CATCH_UP -> {
                        when {
                            copy.id in OFFENSE_TIER1 && ratio < 1.0 -> {
                                score += 9_200.0 + (1.0 - ratio) * 900.0
                                reason = RoadmapReason.OFFENSE_CORE
                            }
                            isNewOrVeryLow && copy.group in setOf('d', 'g', 'b') -> {
                                score += 8_700.0 + (if (copy.currentLevel == 0) 400.0 else 0.0)
                                reason = RoadmapReason.NEW_OR_LOW
                            }
                            copy.group == 'g' -> {
                                score += 8_000.0 + (1.0 - ratio) * 800.0
                                reason = RoadmapReason.GUARDIAN
                            }
                            copy.id in HEAVY_CORE_DEFENSES -> {
                                score += 7_500.0 + (1.0 - ratio) * 1_100.0
                                reason = RoadmapReason.HEAVY_DEFENSE
                            }
                            copy.id in STORAGE_IDS -> {
                                score += 6_800.0 + (1.0 - ratio) * 600.0
                                reason = RoadmapReason.STORAGE_FARM
                            }
                            copy.group == 'd' -> {
                                score += 5_800.0 + (1.0 - ratio) * 1_400.0
                                reason = RoadmapReason.CATCH_UP_GAP
                            }
                            copy.id in OFFENSE_TIER2 -> {
                                score += 5_200.0 + (1.0 - ratio) * 500.0
                                reason = RoadmapReason.OFFENSE_CORE
                            }
                            copy.group == 't' -> {
                                score += 2_600.0 + (1.0 - ratio) * 600.0
                                reason = RoadmapReason.CATCH_UP_GAP
                            }
                            else -> {
                                score += 3_200.0 + (1.0 - ratio) * 500.0
                                reason = RoadmapReason.BALANCED_STEP
                            }
                        }
                    }

                    RoadmapStyle.OFFENSE_WAR -> {
                        when {
                            copy.id in OFFENSE_TIER1 -> {
                                score += 11_000.0 + (1.0 - ratio) * 700.0
                                reason = RoadmapReason.OFFENSE_CORE
                            }
                            copy.id in OFFENSE_TIER2 -> {
                                score += 9_500.0 + (1.0 - ratio) * 600.0
                                reason = RoadmapReason.OFFENSE_CORE
                            }
                            copy.id in STORAGE_IDS -> {
                                score += 8_200.0 + (1.0 - ratio) * 500.0
                                reason = RoadmapReason.STORAGE_FARM
                            }
                            copy.group == 'g' -> {
                                score += 7_400.0 + (1.0 - ratio) * 600.0
                                reason = RoadmapReason.GUARDIAN
                            }
                            copy.id in HEAVY_CORE_DEFENSES -> {
                                score += 6_700.0 + (1.0 - ratio) * 700.0
                                reason = RoadmapReason.HEAVY_DEFENSE
                            }
                            isNewOrVeryLow -> {
                                score += 5_800.0
                                reason = RoadmapReason.NEW_OR_LOW
                            }
                            copy.group == 'd' -> {
                                score += 4_600.0 + (1.0 - ratio) * 600.0
                                reason = RoadmapReason.BALANCED_STEP
                            }
                            else -> {
                                score += 2_400.0 + (1.0 - ratio) * 400.0
                                reason = RoadmapReason.BALANCED_STEP
                            }
                        }
                    }

                    RoadmapStyle.BALANCED -> {
                        when {
                            copy.id in OFFENSE_TIER1 -> {
                                score += 9_200.0 + (1.0 - ratio) * 600.0
                                reason = RoadmapReason.OFFENSE_CORE
                            }
                            isNewOrVeryLow && copy.group in setOf('d', 'g') -> {
                                score += 8_400.0
                                reason = RoadmapReason.NEW_OR_LOW
                            }
                            copy.id in HEAVY_CORE_DEFENSES -> {
                                score += 7_800.0 + (1.0 - ratio) * 700.0
                                reason = RoadmapReason.HEAVY_DEFENSE
                            }
                            copy.group == 'g' -> {
                                score += 7_500.0 + (1.0 - ratio) * 700.0
                                reason = RoadmapReason.GUARDIAN
                            }
                            copy.id in OFFENSE_TIER2 -> {
                                score += 7_100.0 + (1.0 - ratio) * 500.0
                                reason = RoadmapReason.OFFENSE_CORE
                            }
                            copy.id in MID_DEFENSES -> {
                                score += 6_200.0 + (1.0 - ratio) * 700.0
                                reason = RoadmapReason.BALANCED_STEP
                            }
                            copy.id in STORAGE_IDS -> {
                                score += 5_600.0 + (1.0 - ratio) * 500.0
                                reason = RoadmapReason.STORAGE_FARM
                            }
                            copy.group == 'd' -> {
                                score += 4_900.0 + (1.0 - ratio) * 700.0
                                reason = RoadmapReason.BALANCED_STEP
                            }
                            else -> {
                                score += 2_500.0 + (1.0 - ratio) * 500.0
                                reason = RoadmapReason.BALANCED_STEP
                            }
                        }
                    }

                    RoadmapStyle.HEAVY_DEFENSE -> {
                        when {
                            copy.id in HEAVY_CORE_DEFENSES -> {
                                score += 10_500.0 + (1.0 - ratio) * 800.0
                                reason = RoadmapReason.HEAVY_DEFENSE
                            }
                            copy.group == 'g' -> {
                                score += 9_300.0 + (1.0 - ratio) * 700.0
                                reason = RoadmapReason.GUARDIAN
                            }
                            isNewOrVeryLow && copy.group == 'd' -> {
                                score += 8_600.0
                                reason = RoadmapReason.NEW_OR_LOW
                            }
                            copy.id in MID_DEFENSES -> {
                                score += 7_800.0 + (1.0 - ratio) * 700.0
                                reason = RoadmapReason.HEAVY_DEFENSE
                            }
                            copy.id in OFFENSE_TIER1 -> {
                                score += 6_900.0 + (1.0 - ratio) * 500.0
                                reason = RoadmapReason.OFFENSE_CORE
                            }
                            copy.group == 'd' -> {
                                score += 6_000.0 + (1.0 - ratio) * 700.0
                                reason = RoadmapReason.HEAVY_DEFENSE
                            }
                            copy.group == 't' -> {
                                score += 4_200.0 + (1.0 - ratio) * 500.0
                                reason = RoadmapReason.BALANCED_STEP
                            }
                            else -> {
                                score += 3_000.0 + (1.0 - ratio) * 400.0
                                reason = RoadmapReason.BALANCED_STEP
                            }
                        }
                    }
                }
            }

            return ScoredCandidate(
                copy = copy,
                nextLevel = nextLvl,
                seconds = scaleSeconds(step.seconds, goldPass.builderPercent, goldPass.reEngagement),
                cost = scaleCost(step.cost, goldPass.builderPercent, goldPass.reEngagement),
                resource = step.resource,
                score = score,
                reason = reason,
                isPinned = isPinned,
                isHero = false,
            )
        }

        fun pickImmediate(slotIdx: Int, slot: ActiveSlotInfo?): Pair<ScoredCandidate?, CopyCandidate?> {
            val isHeroLane = slotIdx in heroSlotIndices
            // First try matching lane type (hero vs non-hero); if a hero lane runs out of heroes, fall back to general
            val preferredHero = if (isHeroLane && slot?.isHero == true) slot.dataId else null
            // If this slot is already upgrading a hero that isn't maxed, that hero's own copy can continue on this slot
            val ownContinuingHero: CopyCandidate? = if (isHeroLane && slot?.isHero == true && slot.toLevel < (data.items[slot.dataId]?.steps?.size ?: 0)) {
                copies.firstOrNull { it.inProgress && it.id == slot.dataId && it.currentLevel == slot.toLevel }
            } else null

            val available = copies.filter { !it.inProgress || it === ownContinuingHero }
            val primary = available.mapNotNull { scoreCandidate(it, isHeroLane, preferredHero) }
                .maxByOrNull { it.score }
            if (primary != null) {
                primary.copy.inProgress = true
                primary.copy.currentLevel = primary.nextLevel
                return primary to primary.copy
            }
            if (isHeroLane) {
                val fallback = available.mapNotNull { scoreCandidate(it, heroLane = false, preferredHeroId = null) }
                    .maxByOrNull { it.score }
                if (fallback != null) {
                    fallback.copy.inProgress = true
                    fallback.copy.currentLevel = fallback.nextLevel
                    return fallback to fallback.copy
                }
            }
            return null to null
        }

        val immediateChoices = rawSlots.mapIndexed { idx, slot -> pickImmediate(idx, slot) }

        // Pick 2 follow-up steps per lane using a virtual continuation pass
        val followUpsPerLane = rawSlots.mapIndexed { idx, _ ->
            val isHeroLane = idx in heroSlotIndices
            val (first, firstCopy) = immediateChoices[idx]
            if (first == null) return@mapIndexed emptyList()
            val chain = mutableListOf<PlannedUpgrade>()
            var preferredId: Int? = first.copy.id
            repeat(2) {
                val pool = copies.filter { c -> !c.inProgress || c === firstCopy }
                val next = pool.mapNotNull { scoreCandidate(it, isHeroLane && it.group == 'h', preferredId) }
                    .maxByOrNull { it.score }
                    ?: pool.mapNotNull { scoreCandidate(it, heroLane = false, preferredHeroId = null) }.maxByOrNull { it.score }
                if (next != null) {
                    chain += PlannedUpgrade(
                        dataId = next.copy.id,
                        name = next.copy.name,
                        fromLevel = next.nextLevel - 1,
                        toLevel = next.nextLevel,
                        maxLevel = next.copy.maxLevel,
                        seconds = next.seconds,
                        cost = next.cost,
                        resource = next.resource,
                        reason = next.reason,
                        isPinned = next.isPinned,
                        isHero = next.isHero,
                    )
                    next.copy.inProgress = true
                    next.copy.currentLevel = next.nextLevel
                    preferredId = next.copy.id
                }
            }
            chain
        }

        // Determine Apprentice migration target (prefer top hero immediate next if hero slots > 0, else longest next upgrade)
        val bestApprenticeMigration = if (apprenticeLvl > 0) {
            immediateChoices
                .mapNotNull { it.first }
                .sortedWith(compareByDescending<ScoredCandidate> { if (heroSlotsCount > 0) it.isHero else false }.thenByDescending { it.seconds })
                .firstOrNull()
        } else null

        val lanes = rawSlots.mapIndexed { idx, slot ->
            val imm = immediateChoices[idx].first?.let {
                PlannedUpgrade(
                    dataId = it.copy.id,
                    name = it.copy.name,
                    fromLevel = it.nextLevel - 1,
                    toLevel = it.nextLevel,
                    maxLevel = it.copy.maxLevel,
                    seconds = it.seconds,
                    cost = it.cost,
                    resource = it.resource,
                    reason = it.reason,
                    isPinned = it.isPinned,
                    isHero = it.isHero,
                )
            }
            val appAction = when {
                apprenticeLvl <= 0 -> null
                slot?.hasApprentice == true -> {
                    val sameTarget = imm != null && imm.dataId == slot.dataId && imm.isHero
                    if (sameTarget) ApprenticeAction.ACTIVE_KEEP else ApprenticeAction.MOVE_TO_NEXT
                }
                rawSlots.none { it?.hasApprentice == true } &&
                    bestApprenticeMigration != null &&
                    imm?.dataId == bestApprenticeMigration.copy.id -> ApprenticeAction.ASSIGN_HERE
                else -> null
            }
            val migrationLabel = if (appAction == ApprenticeAction.MOVE_TO_NEXT) {
                bestApprenticeMigration?.let { "${it.copy.name} (${it.nextLevel})" }
            } else null

            BuilderLanePlan(
                slotNumber = idx + 1,
                current = slot,
                immediateNext = imm,
                followUps = followUpsPerLane[idx],
                apprenticeAction = appAction,
                apprenticeNextTarget = migrationLabel,
            )
        }

        // Laboratory roadmap
        val activeLabJob = export.labJobs.firstOrNull { !it.isGoblin }
        val activeLabFinish = activeLabJob?.let {
            engine.finishTime(it, export, state.links, state.boosts, state.activeBoosts.modifiers, state.eventSettings.events)
        }
        val activeLabRem = activeLabFinish?.let { (it - now).coerceAtLeast(0L) }?.takeIf { it > 0L }
        val labNext = road.items
            .filter { it.group in LAB_GROUPS && !it.maxed && it.id != activeLabJob?.dataId }
            .mapNotNull { item ->
                val cur = item.lowest.coerceAtLeast(0)
                val step = data.items[item.id]?.steps?.getOrNull(cur) ?: return@mapNotNull null
                if (step.seconds <= 0L) return@mapNotNull null
                val upgrade = PlannedUpgrade(
                    dataId = item.id,
                    name = resolveName(item, names),
                    fromLevel = cur,
                    toLevel = cur + 1,
                    maxLevel = item.maxLevel,
                    seconds = scaleSeconds(step.seconds, goldPass.researchPercent, goldPass.reEngagement),
                    cost = scaleCost(step.cost, goldPass.researchPercent, goldPass.reEngagement),
                    resource = step.resource,
                    reason = if (item.group == 'x') RoadmapReason.OFFENSE_CORE else RoadmapReason.BALANCED_STEP,
                )
                Triple(item.group == 'm', upgrade.fromLevel.toDouble() / upgrade.maxLevel.coerceAtLeast(1), upgrade)
            }
            .sortedWith(
                compareBy<Triple<Boolean, Double, PlannedUpgrade>> { it.first }
                    .thenBy { it.second }
                    .thenByDescending { it.third.seconds },
            )
            .map { it.third }
            .take(3)

        val labRoadmap = LabRoadmap(
            activeJobId = activeLabJob?.dataId,
            activeJobName = activeLabJob?.let(names::title),
            activeTargetLevel = activeLabJob?.targetLevel,
            activeRemainingSec = activeLabRem,
            assistantLevel = labAssistantLvl,
            assistantLinked = labAssistantLvl > 0 && activeLabJob?.key == state.links.labAssistantJobKey,
            nextResearch = labNext,
        )

        // Dynamic Golden Rules
        val rules = buildList {
            val heroNames = lanes.mapNotNull { it.immediateNext?.takeIf { u -> u.isHero }?.name }.distinct()
            add(RoadmapRule.HeroAllocationRule(heroSlotsCount, heroNames, style))

            if (apprenticeLvl > 0) {
                val activeSlot = lanes.firstOrNull { it.current?.hasApprentice == true }
                val targetHero = lanes.firstOrNull { it.immediateNext?.isHero == true }?.immediateNext
                add(
                    RoadmapRule.ApprenticeFocusRule(
                        level = apprenticeLvl,
                        activeName = activeSlot?.current?.name,
                        nextTargetName = bestApprenticeMigration?.copy?.name ?: targetHero?.name,
                        nextTargetMax = bestApprenticeMigration?.copy?.maxLevel ?: targetHero?.maxLevel,
                    ),
                )
            }

            val wallItem = road.items.firstOrNull { it.group == 'w' && !it.maxed }
            if (wallItem != null) {
                val minLvl = wallItem.lowest.coerceAtLeast(0)
                val countAtMin = wallItem.levels.count { it == minLvl }
                val rawWallCost = data.items[wallItem.id]?.steps?.getOrNull(minLvl)?.cost ?: 0L
                if (countAtMin > 0 && rawWallCost > 0L) {
                    add(
                        RoadmapRule.WallOverflowRule(
                            count = countAtMin,
                            level = minLvl,
                            unitCost = scaleCost(rawWallCost, goldPass.builderPercent, goldPass.reEngagement),
                            goldPassPct = goldPass.effectivePercent(goldPass.builderPercent),
                        ),
                    )
                }
            }

            val longestHero = road.items
                .filter { it.group == 'h' && !it.maxed }
                .mapNotNull { item ->
                    val cur = item.lowest.coerceAtLeast(0)
                    val sec = data.items[item.id]?.steps?.getOrNull(cur)?.seconds ?: return@mapNotNull null
                    Triple(resolveName(item, names), cur + 1, scaleSeconds(sec, goldPass.builderPercent, goldPass.reEngagement))
                }
                .maxByOrNull { it.third }

            val longestBuilding = road.items
                .filter { it.group in setOf('b', 'd', 'g') && it.id !in EXCLUDED_IDS && !it.maxed }
                .mapNotNull { item ->
                    val cur = item.lowest.coerceAtLeast(0)
                    val sec = data.items[item.id]?.steps?.getOrNull(cur)?.seconds ?: return@mapNotNull null
                    Triple(resolveName(item, names), cur + 1, scaleSeconds(sec, goldPass.builderPercent, goldPass.reEngagement))
                }
                .maxByOrNull { it.third }

            val breakEvenDays = ((36L * builders) / 24L).toInt().coerceAtLeast(1)
            if (longestHero != null || longestBuilding != null) {
                add(
                    RoadmapRule.MagicItemsRule(
                        topHeroName = longestHero?.first,
                        topHeroLevel = longestHero?.second,
                        topHeroSec = longestHero?.third,
                        topBuildingName = longestBuilding?.first,
                        topBuildingLevel = longestBuilding?.second,
                        topBuildingSec = longestBuilding?.third,
                        hammerBreakEvenDays = breakEvenDays,
                    ),
                )
            }

            if (cwlEvent != null) {
                val daysAway = ceil(((cwlEvent.startsAt - now).coerceAtLeast(0L)) / 86_400.0).toInt()
                if (cwlEvent.active || daysAway <= 10) {
                    add(RoadmapRule.CwlCautionRule(daysAway = daysAway, activeNow = cwlEvent.active))
                }
            }
        }

        val gpRoad = road.withGoldPass(goldPass)
        val apprenticeImpact = computeHelperImpact(
            role = HelperRole.APPRENTICE,
            currentLevel = apprenticeLvl,
            remainingSeconds = gpRoad.builderSeconds(builders),
            parallelSlots = builders,
            gemCosts = APPRENTICE_GEM_COSTS,
        )
        val labAssistantImpact = computeHelperImpact(
            role = HelperRole.LAB_ASSISTANT,
            currentLevel = labAssistantLvl,
            remainingSeconds = gpRoad.lab.seconds,
            parallelSlots = 1,
            gemCosts = LAB_ASSISTANT_GEM_COSTS,
        )

        val busyTimes = rawSlots.mapNotNull { it?.remainingSec }
        return VillageRoadmap(
            townHall = road.townHall,
            style = style,
            recommended = recommended,
            totalBuilders = builders,
            busyBuilders = activeJobs.size,
            heroBuilders = heroSlotsCount,
            goldPassBuilderPct = goldPass.builderPercent,
            goldPassResearchPct = goldPass.researchPercent,
            apprenticeLevel = apprenticeLvl,
            labAssistantLevel = labAssistantLvl,
            firstFreeSec = if (freeSlots > 0) 0L else busyTimes.minOrNull(),
            lastFreeSec = busyTimes.maxOrNull(),
            lanes = lanes,
            lab = labRoadmap,
            rules = rules,
            apprenticeImpact = apprenticeImpact,
            labAssistantImpact = labAssistantImpact,
        )
    }
}
