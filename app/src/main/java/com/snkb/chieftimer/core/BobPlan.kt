package com.snkb.chieftimer.core

/**
 * Planner for unlocking the 6th builder (B.O.B.):
 * - Three Home Village gear-ups (Cannon, Archer Tower, Mortar)
 * - Any Star Laboratory troop at level 18 (picks quickest remaining)
 * - Any Builder Base defence at level 9 (picks quickest remaining)
 * - Builder Base Heroes (Battle Machine + Battle Copter) summing to level 45 (optimal minimum-time split)
 * - B.O.B Control at level 5 (Builder Hall 9)
 */
enum class BobKind { GEAR_UP, TROOP, DEFENCE, HEROES, CONTROL }

data class BobRow(
    val kind: BobKind,
    val itemId: Int,
    val done: Boolean,
    val have: Int,
    val need: Int,
    val seconds: Long = 0L,
    val cost: Long = 0L,
    /** 0 = Home Gold, 4 = Builder Gold. */
    val resource: Int = 4,
    val needsBuilderHall: Int? = null,
    val machineTarget: Int = 0,
    val copterTarget: Int = 0,
)

data class BobPlan(
    val unlocked: Boolean,
    val builderHall: Int,
    val rows: List<BobRow>,
) {
    val doneCount: Int get() = if (unlocked) rows.size else rows.count { it.done }
    val remainingSeconds: Long get() = if (unlocked) 0L else rows.filter { !it.done }.sumOf { it.seconds }
    val builderGold: Long get() = if (unlocked) 0L else rows.filter { !it.done && it.resource == 4 }.sumOf { it.cost }
    val gold: Long get() = if (unlocked) 0L else rows.filter { !it.done && it.resource == 0 }.sumOf { it.cost }
    val next: BobRow? get() = if (unlocked) null else rows.firstOrNull { !it.done }
}

object BobPlanner {
    const val TROOP_LEVEL = 18
    const val DEFENCE_LEVEL = 9
    const val HERO_TOTAL = 45
    const val CONTROL_LEVEL = 5
    const val CONTROL_BUILDER_HALL = 9

    const val BOB_CONTROL = 1000065
    const val BATTLE_MACHINE = 28000003
    const val BATTLE_COPTER = 28000005

    private val GEAR_UPS = listOf(
        Triple(1000008, 1_000_000L, 2L), // Cannon
        Triple(1000009, 3_000_000L, 7L), // Archer Tower
        Triple(1000013, 6_000_000L, 14L), // Mortar
    )

    private fun climb(item: MaxItem, from: Int, to: Int): Triple<Long, Long, Int> {
        var seconds = 0L
        var cost = 0L
        var hall = 0
        for (i in from.coerceAtLeast(0) until to.coerceAtMost(item.steps.size)) {
            seconds += item.steps[i].seconds
            cost += item.steps[i].cost
            hall = maxOf(hall, item.steps[i].townHall)
        }
        return Triple(seconds, cost, hall)
    }

    /**
     * Like [climb], but when game data lists fewer levels than [to] while the player is already beyond them,
     * estimates missing levels using the last known step so the troop can still be compared.
     */
    private fun climbOrEstimate(item: MaxItem, from: Int, to: Int): Triple<Long, Long, Int> {
        val size = item.steps.size
        if (size >= to) return climb(item, from, to)
        val known = if (from < size) climb(item, from, size) else Triple(0L, 0L, 0)
        val last = item.steps.lastOrNull() ?: return known
        val missing = (to - maxOf(from, size)).coerceAtLeast(0)
        return Triple(known.first + last.seconds * missing, known.second + last.cost * missing, maxOf(known.third, last.townHall))
    }

    /** Computes detailed 6th-builder progress and quickest next steps; null when no Builder Base exists. */
    fun compute(data: MaxData, export: VillageExport): BobPlan? {
        val bh = Bedtime.builderHall(export) ?: return null
        fun owned(id: Int) = export.ownedLevels[id].orEmpty()
        fun gate(hall: Int) = hall.takeIf { it > bh }
        val rows = ArrayList<BobRow>(7)

        for ((index, entry) in GEAR_UPS.withIndex()) {
            val (id, gold, days) = entry
            val done = export.hasBobsHut || id in export.gearedUp ||
                (export.gearedUp.isEmpty() && export.gearUpCount > index)
            rows += BobRow(
                kind = BobKind.GEAR_UP,
                itemId = id,
                done = done,
                have = if (done) 1 else 0,
                need = 1,
                seconds = if (done) 0L else days * 86_400L,
                cost = if (done) 0L else gold,
                resource = 0,
            )
        }

        // Quickest Star Laboratory troop to Lv 18 (owned first, falling back to any Star Lab troop if none built).
        val ownedTroops = data.items.filter {
            it.value.kind == 'S' && owned(it.key).isNotEmpty() &&
                (it.value.steps.size >= TROOP_LEVEL || (owned(it.key).maxOrNull() ?: 0) > it.value.steps.size)
        }
        val troopCandidates = ownedTroops.ifEmpty { data.items.filter { it.value.kind == 'S' && it.value.steps.size >= TROOP_LEVEL } }
        val bestTroop = troopCandidates.minByOrNull { (id, item) ->
            val have = owned(id).maxOrNull() ?: 0
            if (have >= TROOP_LEVEL) -1L else climbOrEstimate(item, have, TROOP_LEVEL).first
        }
        rows += if (bestTroop == null) {
            BobRow(BobKind.TROOP, 0, export.hasBobsHut, 0, TROOP_LEVEL)
        } else {
            val have = owned(bestTroop.key).maxOrNull() ?: 0
            val (s, c, h) = climbOrEstimate(bestTroop.value, have, TROOP_LEVEL)
            val done = export.hasBobsHut || have >= TROOP_LEVEL
            BobRow(
                kind = BobKind.TROOP,
                itemId = bestTroop.key,
                done = done,
                have = have,
                need = TROOP_LEVEL,
                seconds = if (done) 0L else s,
                cost = if (done) 0L else c,
                needsBuilderHall = gate(h),
            )
        }

        // Quickest Builder Base defense to Lv 9.
        val ownedDefs = data.items.filter { it.value.kind == 'B' && it.value.category == 'd' && owned(it.key).isNotEmpty() && it.value.steps.size >= DEFENCE_LEVEL }
        val defCandidates = ownedDefs.ifEmpty { data.items.filter { it.value.kind == 'B' && it.value.category == 'd' && it.value.steps.size >= DEFENCE_LEVEL } }
        val bestDefence = defCandidates.minByOrNull { (id, item) ->
            val have = owned(id).maxOrNull() ?: 0
            if (have >= DEFENCE_LEVEL) -1L else climb(item, have, DEFENCE_LEVEL).first
        }
        rows += if (bestDefence == null) {
            BobRow(BobKind.DEFENCE, 0, export.hasBobsHut, 0, DEFENCE_LEVEL)
        } else {
            val have = owned(bestDefence.key).maxOrNull() ?: 0
            val (s, c, h) = climb(bestDefence.value, have, DEFENCE_LEVEL)
            val done = export.hasBobsHut || have >= DEFENCE_LEVEL
            BobRow(
                kind = BobKind.DEFENCE,
                itemId = bestDefence.key,
                done = done,
                have = have,
                need = DEFENCE_LEVEL,
                seconds = if (done) 0L else s,
                cost = if (done) 0L else c,
                needsBuilderHall = gate(h),
            )
        }

        // Battle Machine + Battle Copter: pick the target split summing to 45 with minimum upgrade seconds.
        val machine = data.items[BATTLE_MACHINE]
        val copter = data.items[BATTLE_COPTER]
        val bm = owned(BATTLE_MACHINE).maxOrNull() ?: 0
        val bc = owned(BATTLE_COPTER).maxOrNull() ?: 0
        rows += if (machine == null || copter == null) {
            BobRow(BobKind.HEROES, BATTLE_MACHINE, export.hasBobsHut || bm + bc >= HERO_TOTAL, bm + bc, HERO_TOTAL)
        } else if (export.hasBobsHut || bm + bc >= HERO_TOTAL) {
            BobRow(BobKind.HEROES, BATTLE_MACHINE, true, bm + bc, HERO_TOTAL, machineTarget = bm, copterTarget = bc)
        } else {
            var best: BobRow? = null
            for (a in bm..machine.steps.size) {
                val b = maxOf(bc, HERO_TOTAL - a)
                if (b > copter.steps.size) continue
                val (s1, c1, h1) = climb(machine, bm, a)
                val (s2, c2, h2) = climb(copter, bc, b)
                val candidate = BobRow(
                    kind = BobKind.HEROES,
                    itemId = BATTLE_MACHINE,
                    done = false,
                    have = bm + bc,
                    need = HERO_TOTAL,
                    seconds = s1 + s2,
                    cost = c1 + c2,
                    needsBuilderHall = gate(maxOf(h1, h2)),
                    machineTarget = a,
                    copterTarget = b,
                )
                if (best == null || candidate.seconds < best.seconds) best = candidate
            }
            best ?: BobRow(BobKind.HEROES, BATTLE_MACHINE, false, bm + bc, HERO_TOTAL)
        }

        // B.O.B Control Lv 5 (unlocked at Builder Hall 9).
        val control = data.items[BOB_CONTROL]
        val controlLvl = owned(BOB_CONTROL).maxOrNull() ?: 0
        rows += if (control == null) {
            BobRow(BobKind.CONTROL, BOB_CONTROL, export.hasBobsHut || controlLvl >= CONTROL_LEVEL, controlLvl, CONTROL_LEVEL, needsBuilderHall = gate(CONTROL_BUILDER_HALL))
        } else {
            val done = export.hasBobsHut || controlLvl >= CONTROL_LEVEL
            val (s, c, _) = climb(control, controlLvl, CONTROL_LEVEL)
            BobRow(
                kind = BobKind.CONTROL,
                itemId = BOB_CONTROL,
                done = done,
                have = controlLvl,
                need = CONTROL_LEVEL,
                seconds = if (done) 0L else s,
                cost = if (done) 0L else c,
                needsBuilderHall = gate(CONTROL_BUILDER_HALL),
            )
        }

        return BobPlan(export.hasBobsHut, bh, rows)
    }
}
