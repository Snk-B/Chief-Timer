package com.snkb.chieftimer.core

/**
 * Greedy Longest-Processing-Time (LPT) parallel builder scheduler.
 * Models Clash Ninja's category-tab builder selector (`1..6` + `G`), where each copy of a building/hero/guardian
 * (or each Crafting Station seasonal defense) upgrades serially on a single lane at a time.
 */
object BuilderScheduler {

    data class UpgradeChain(
        val id: Int,
        val label: String,
        val levelsLeft: Int,
        val totalSeconds: Long,
    )

    data class BottleneckInfo(
        val label: String,
        val levelsLeft: Int,
        val totalSeconds: Long,
    )

    data class ScheduleResult(
        val makespanSeconds: Long,
        val effectiveBuilders: Int,
        val balancePercent: Double,
        val bottlenecks: List<BottleneckInfo>,
    )

    fun schedule(
        chains: List<UpgradeChain>,
        builders: Int,
        includeGoblin: Boolean = false,
        maxLanesCap: Int? = null,
    ): ScheduleResult {
        val activeChains = chains.filter { it.totalSeconds > 0L && it.levelsLeft > 0 }
        if (activeChains.isEmpty()) {
            return ScheduleResult(0L, builders.coerceAtLeast(1), 100.0, emptyList())
        }
        val requested = (builders.coerceAtLeast(1) + if (includeGoblin) 1 else 0)
        val laneCap = maxLanesCap?.coerceAtLeast(1) ?: requested
        val effectiveBuilders = requested.coerceAtMost(laneCap).coerceAtMost(activeChains.size).coerceAtLeast(1)

        val lanes = LongArray(effectiveBuilders)
        val sorted = activeChains.sortedByDescending { it.totalSeconds }
        for (chain in sorted) {
            var minIdx = 0
            for (i in 1 until effectiveBuilders) {
                if (lanes[i] < lanes[minIdx]) minIdx = i
            }
            lanes[minIdx] += chain.totalSeconds
        }

        val makespan = lanes.maxOrNull() ?: 0L
        val totalWork = activeChains.sumOf { it.totalSeconds }
        val balance = if (makespan > 0L) {
            ((totalWork.toDouble() / (makespan.toDouble() * effectiveBuilders)) * 100.0).coerceIn(0.0, 100.0)
        } else {
            100.0
        }

        val threshold = (makespan - 3600L).coerceAtLeast(0L)
        val bottlenecks = if (effectiveBuilders > 1 || sorted.first().totalSeconds >= threshold) {
            sorted.filter { it.totalSeconds >= threshold }
                .ifEmpty { listOf(sorted.first()) }
                .take(3)
                .map { BottleneckInfo(it.label, it.levelsLeft, it.totalSeconds) }
        } else {
            emptyList()
        }

        return ScheduleResult(
            makespanSeconds = makespan,
            effectiveBuilders = effectiveBuilders,
            balancePercent = balance,
            bottlenecks = bottlenecks,
        )
    }

    /**
     * Builds per-instance serial upgrade chains from [RoadItem]s (plus an optional `itemSeconds` override per item),
     * grouping Crafting Station modules (`group == 'c'`) by their parent defense (`parentId`) so at most 3 lanes run.
     */
    fun chainsForItems(
        items: List<RoadItem>,
        data: MaxData,
        nameLookup: (RoadItem) -> String,
        factor: Double = 1.0,
        export: VillageExport? = null,
        now: Long? = null,
        subtractActiveTimers: Boolean = false,
        includeSupercharge: Boolean = false,
        superchargeOnly: Boolean = false,
    ): Pair<List<UpgradeChain>, Int?> {
        val chains = ArrayList<UpgradeChain>()
        var hasCrafted = false
        val craftedBuckets = LinkedHashMap<Int, Triple<String, Int, Long>>()

        val activeByKey = HashMap<Pair<Int, Int>, ArrayDeque<Long>>()
        val activeScById = HashMap<Int, ArrayDeque<Long>>()
        if (subtractActiveTimers && export != null && now != null) {
            val elapsed = (now - export.timestamp).coerceAtLeast(0L)
            for (job in export.jobs) {
                val rem = (job.remainingAtT0 - elapsed).coerceAtLeast(0L)
                if (job.isSupercharge) {
                    activeScById.getOrPut(job.dataId) { ArrayDeque() }.addLast(rem)
                } else {
                    activeByKey.getOrPut(job.dataId to job.currentLevel) { ArrayDeque() }.addLast(rem)
                }
            }
        }

        for (item in items) {
            val def = data.items[item.id] ?: continue
            val floor = if (item.group in setOf('l', 'x', 'm', 'e')) 1 else 0

            if (item.group == 'c' && item.parentId != null) {
                hasCrafted = true
                var sec = 0L
                var lvls = 0
                if (!superchargeOnly) {
                    for (lvl in item.levels) {
                        val start = lvl.coerceAtLeast(floor)
                        val matchedActiveRem = activeByKey[item.id to start]?.removeFirstOrNull()
                        for (i in start until item.maxLevel) {
                            val step = def.steps.getOrNull(i) ?: continue
                            val stepSec = if (i == start && matchedActiveRem != null) {
                                matchedActiveRem
                            } else {
                                Math.round(step.seconds * factor)
                            }
                            sec += stepSec
                            lvls++
                        }
                    }
                }
                if (lvls > 0 && sec > 0L) {
                    val prev = craftedBuckets[item.parentId]
                    val label = item.parentName ?: nameLookup(item)
                    craftedBuckets[item.parentId] = Triple(label, (prev?.second ?: 0) + lvls, (prev?.third ?: 0L) + sec)
                }
                continue
            }

            for ((copyIdx, lvl) in item.levels.withIndex()) {
                val start = lvl.coerceAtLeast(floor)
                var sec = 0L
                var lvls = 0
                if (!superchargeOnly) {
                    val matchedActiveRem = activeByKey[item.id to start]?.removeFirstOrNull()
                    for (i in start until item.maxLevel) {
                        val step = def.steps.getOrNull(i) ?: continue
                        val stepSec = if (i == start && matchedActiveRem != null) {
                            matchedActiveRem
                        } else {
                            Math.round(step.seconds * factor)
                        }
                        sec += stepSec
                        lvls++
                    }
                }
                if ((includeSupercharge || superchargeOnly) && item.superchargeMax > 0) {
                    val scLvl = item.superchargeLevels.getOrNull(copyIdx) ?: 0
                    val matchedScRem = if (subtractActiveTimers && scLvl < item.superchargeMax) {
                        activeScById[item.id]?.removeFirstOrNull() ?: activeByKey[item.id to item.maxLevel]?.removeFirstOrNull()
                    } else null
                    for (i in scLvl until item.superchargeMax) {
                        val step = def.superchargeSteps.getOrNull(i) ?: continue
                        val stepSec = if (i == scLvl && matchedScRem != null) matchedScRem else Math.round(step.seconds * factor)
                        sec += stepSec
                        lvls++
                    }
                }
                if (lvls > 0 && sec > 0L) {
                    val label = if (item.count > 1) "${nameLookup(item)} #${copyIdx + 1}" else nameLookup(item)
                    chains += UpgradeChain(item.id, label, lvls, sec)
                }
            }
        }

        for ((pid, info) in craftedBuckets) {
            chains += UpgradeChain(pid, info.first, info.second, info.third)
        }
        val maxLanes = if (hasCrafted && items.all { it.group == 'c' }) craftedBuckets.size.coerceIn(1, 3) else null
        return chains to maxLanes
    }
}
