package com.snkb.chieftimer.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/** What it takes to get to level N of an item: time, cost and the resource the cost is paid in. */
data class MaxStep(
    val seconds: Long,
    val cost: Long,
    val resource: Int,
    val townHall: Int,
    /** Hero equipment levels are paid in up to three ores: [cost] is the shiny ore (resource 6), these are the other two. */
    val glowyOre: Long = 0,
    val starryOre: Long = 0,
)

/**
 * One upgradeable item from the bundled `max_data.json`.
 * [kind]: b building/defense/trap/guardian, w wall, l lab (troop/spell/siege), h hero, p pet, e equipment.
 * [category]: d defense, a army (army buildings, troops, spells, siege, heroes, pets, equipment), r resource, p permanent (traps, guardians, other), c crafted module.
 * [counts] is how many may be owned at each Town Hall level (null = exactly one). `steps[i]` is the step TO level `i + 1`.
 */
class MaxItem(
    val kind: Char,
    val counts: List<Int>?,
    val steps: List<MaxStep>,
    val category: Char = 'p',
    /** English name, for items added after the app was built (the bundled name files don't know them). */
    val name: String? = null,
    /** Where the picture is on assets.clashk.ing, used when the app has no bundled icon for the item. */
    val icon: String? = null,
    /** Supercharge steps for max-level home defenses (`[build_time, build_cost, resource, required_townhall]`). */
    val superchargeSteps: List<MaxStep> = emptyList(),
    /** Production building for lab troops: `'b'` Barracks, `'d'` Dark Barracks, `'w'` Workshop, `'s'` Squad Barracks. */
    val prodBuilding: Char? = null,
    /** For Crafting Station modules: parent seasonal defense ID and name. */
    val parentId: Int? = null,
    val parentName: String? = null,
    /** True when Clash Ninja flags this building's current supercharges as depleting soon. */
    val depletesSoon: Boolean = false,
    /** Hero name for hero equipment (e.g. `"Barbarian King"`). */
    val heroName: String? = null,
    /** Equipment rarity (`"Common"` / `"Epic"`). */
    val rarity: String? = null,
    /** Required production building level to unlock (when > 0). */
    val prodBuildingLevel: Int? = null,
    val resourceCode: Int = steps.firstOrNull()?.resource ?: 0,
)

class MaxData(
    val maxTownHall: Int,
    val items: Map<Int, MaxItem>,
    val schemaVersion: Int = 1,
    /** Helper gem upgrade steps (`dataId -> steps`), resource `7` = Gems, `seconds = 0`. */
    val helpers: Map<Int, List<MaxStep>> = emptyMap(),
    /** Staged wall caps by wall level (e.g. `20 -> 150` at TH19). */
    val wallCaps: Map<Int, Int> = emptyMap(),
    /** Home Town Hall upgrade steps (`steps[i]` is step TO level `i + 1`). */
    val townHallSteps: List<MaxStep> = emptyList(),
) {
    companion object {
        val EMPTY = MaxData(0, emptyMap())

        private fun parseSteps(arr: JsonArray?): List<MaxStep> = arr?.map {
            val a = it.jsonArray
            MaxStep(
                a[0].jsonPrimitive.long,
                a[1].jsonPrimitive.long,
                a[2].jsonPrimitive.int,
                a[3].jsonPrimitive.int,
                a.getOrNull(4)?.jsonPrimitive?.long ?: 0,
                a.getOrNull(5)?.jsonPrimitive?.long ?: 0,
            )
        }.orEmpty()

        fun fromJson(text: String): MaxData {
            val root = Json.parseToJsonElement(text).jsonObject
            val items = root["items"]!!.jsonObject.entries.associate { (id, v) ->
                val o = v.jsonObject
                val counts = (o["n"] as? JsonArray)?.map { it.jsonPrimitive.int }
                val steps = parseSteps(o["l"]!!.jsonArray)
                id.toInt() to MaxItem(
                    o["k"]!!.jsonPrimitive.content.single(),
                    counts,
                    steps,
                    o["c"]?.jsonPrimitive?.content?.singleOrNull() ?: 'p',
                    o["nm"]?.jsonPrimitive?.content,
                    o["i"]?.jsonPrimitive?.content,
                    parseSteps(o["sc"] as? JsonArray),
                    o["pb"]?.jsonPrimitive?.content?.singleOrNull(),
                    o["pd"]?.jsonPrimitive?.intOrNull,
                    o["pn"]?.jsonPrimitive?.content,
                    depletesSoon = (o["ds"]?.jsonPrimitive?.intOrNull ?: 0) > 0,
                    heroName = o["hr"]?.jsonPrimitive?.content,
                    rarity = o["rr"]?.jsonPrimitive?.content,
                    prodBuildingLevel = o["pbl"]?.jsonPrimitive?.intOrNull,
                )
            }
            val helpers = (root["hp"] as? JsonObject)?.entries?.associate { (id, v) ->
                id.toInt() to parseSteps(v.jsonArray)
            }.orEmpty()
            val wallCaps = (root["wc"] as? JsonObject)?.entries?.associate { (lvl, v) ->
                lvl.toInt() to v.jsonPrimitive.int
            }.orEmpty()
            val thSteps = parseSteps(root["th"] as? JsonArray)
            return MaxData(
                maxTownHall = root["maxTh"]?.jsonPrimitive?.int ?: 0,
                items = items,
                schemaVersion = root["schema"]?.jsonPrimitive?.intOrNull ?: 1,
                helpers = helpers,
                wallCaps = wallCaps,
                townHallSteps = thSteps,
            )
        }
    }
}

/** Time and the resources for a group of upgrades. */
data class RoadTotals(
    val seconds: Long = 0,
    val gold: Long = 0,
    val elixir: Long = 0,
    val darkElixir: Long = 0,
    /** Walls can be paid in either Gold or Elixir. */
    val goldOrElixir: Long = 0,
    /** Hero equipment is paid in ore. */
    val shinyOre: Long = 0,
    val glowyOre: Long = 0,
    val starryOre: Long = 0,
    /** Builder Base resources (`resource == 4` Builder Gold, `resource == 5` Builder Elixir). */
    val builderGold: Long = 0,
    val builderElixir: Long = 0,
    /** Helper gem upgrades remaining (`resource == 7` Gems). */
    val gems: Long = 0,
    /** Remaining seconds already discounted from active in-flight upgrades (never re-scaled by Gold Pass). */
    val activeSeconds: Long = 0,
) {
    operator fun plus(o: RoadTotals) = RoadTotals(
        seconds + o.seconds,
        gold + o.gold,
        elixir + o.elixir,
        darkElixir + o.darkElixir,
        goldOrElixir + o.goldOrElixir,
        shinyOre + o.shinyOre,
        glowyOre + o.glowyOre,
        starryOre + o.starryOre,
        builderGold + o.builderGold,
        builderElixir + o.builderElixir,
        gems + o.gems,
        activeSeconds + o.activeSeconds,
    )

    fun add(step: MaxStep) = RoadTotals(
        seconds + step.seconds,
        gold + if (step.resource == 0) step.cost else 0,
        elixir + if (step.resource == 1) step.cost else 0,
        darkElixir + if (step.resource == 2) step.cost else 0,
        goldOrElixir + if (step.resource == 3) step.cost else 0,
        shinyOre + if (step.resource == 6) step.cost else 0,
        glowyOre + step.glowyOre,
        starryOre + step.starryOre,
        builderGold + if (step.resource == 4) step.cost else 0,
        builderElixir + if (step.resource == 5) step.cost else 0,
        gems + if (step.resource == 7) step.cost else 0,
        activeSeconds,
    )

    /** Applies a Gold Pass percentage discount to time & standard resources (never ores or gems). */
    fun scaled(percent: Int): RoadTotals {
        val p = percent.coerceIn(0, 20)
        if (p == 0) return this
        return scaledFactor((100 - p) / 100.0)
    }

    /** Applies an arbitrary multiplicative factor (e.g. Gold Pass + Re-engagement boost) to future unstarted time & standard resources. */
    fun scaledFactor(factor: Double): RoadTotals {
        if (factor >= 0.999999) return this
        val futureSeconds = (seconds - activeSeconds).coerceAtLeast(0L)
        return RoadTotals(
            seconds = Math.round(futureSeconds * factor) + activeSeconds,
            gold = Math.round(gold * factor),
            elixir = Math.round(elixir * factor),
            darkElixir = Math.round(darkElixir * factor),
            goldOrElixir = Math.round(goldOrElixir * factor),
            shinyOre = shinyOre,
            glowyOre = glowyOre,
            starryOre = starryOre,
            builderGold = Math.round(builderGold * factor),
            builderElixir = Math.round(builderElixir * factor),
            gems = gems,
            activeSeconds = activeSeconds,
        )
    }
}

/** Helper gem upgrades remaining for one helper (e.g. Apprentice, Lab Assistant, Alchemist). */
data class HelperRemaining(
    val id: Int,
    val currentLevel: Int,
    val maxLevel: Int,
    val gemsLeft: Long,
)

/** Clash Ninja resource-cost-weighted completion shares (cumulative TH1 -> target TH). */
data class CostCompletion(
    val structures: WorkShare = WorkShare(),
    val supercharge: WorkShare = WorkShare(),
    val crafted: WorkShare = WorkShare(),
    val lab: WorkShare = WorkShare(),
    val heroes: WorkShare = WorkShare(),
    val equipment: WorkShare = WorkShare(),
    val pets: WorkShare = WorkShare(),
    val walls: WorkShare = WorkShare(),
)

/** Everything left to max the current (or target) Town Hall, split the way the card shows it. */
data class RoadToMax(
    val townHall: Int,
    /** Buildings other than defences: army, resource and helper buildings. */
    val buildings: RoadTotals,
    val heroes: RoadTotals,
    /** Troops, spells and siege machines (laboratory). */
    val lab: RoadTotals,
    val pets: RoadTotals,
    val walls: RoadTotals,
    /** Levels owned against levels at the Town Hall limit, per group. */
    val levels: RoadLevels = RoadLevels(),
    /** Time the hero with the most work left needs. A hero is upgraded one level after another, so more builders cannot beat it. */
    val longestHeroSeconds: Long = 0,
    /** Defences (builders); a group of their own, as in ClashKing. */
    val defences: RoadTotals = RoadTotals(),
    /** Crafted Defenses: the Crafting Station's modules (builders). */
    val crafted: RoadTotals = RoadTotals(),
    /** Traps (builders): a group of their own, as in ClashKing. */
    val traps: RoadTotals = RoadTotals(),
    /** Every item with the levels you have, for the lists that open under each card. */
    val items: List<RoadItem> = emptyList(),
    /** Shares of the work done, weighted by upgrade time (walls, which take no time, by cost): what the percentages show. */
    val work: RoadWork = RoadWork(),
    /** The laboratory's items split the way ClashKing shows them (their sum is [lab]), and hero equipment (ore, no timer). */
    val troops: RoadTotals = RoadTotals(),
    val spells: RoadTotals = RoadTotals(),
    val siege: RoadTotals = RoadTotals(),
    val equipment: RoadTotals = RoadTotals(),
    /** Home Village Guardians (`107000000+`), tracked in their own group `'g'` while included in [builderWork]. */
    val guardians: RoadTotals = RoadTotals(),
    /** Target Town Hall used to compute this RoadToMax (equals [townHall] unless user compares against max TH). */
    val targetTownHall: Int = townHall,
    /** Army buildings (`buildings` sub-split). */
    val army: RoadTotals = RoadTotals(),
    /** Resource & helper buildings (`buildings` sub-split). */
    val resources: RoadTotals = RoadTotals(),
    /** Dark Elixir troops (`troops` sub-split). */
    val darkTroops: RoadTotals = RoadTotals(),
    /** Squad Barracks troops (`troops` sub-split). */
    val squads: RoadTotals = RoadTotals(),
    /** Supercharges (max-level defense temporary upgrades). */
    val supercharge: RoadTotals = RoadTotals(),
    /** Helpers (gem upgrades). */
    val helpers: RoadTotals = RoadTotals(),
    val helperBreakdown: List<HelperRemaining> = emptyList(),
    /** Town Hall upgrades remaining when [targetTownHall] > [townHall]. */
    val townHallUpgrade: RoadTotals = RoadTotals(),
    /** Resource-cost-weighted completion shares matching Clash Ninja's 8 bars. */
    val costCompletion: CostCompletion = CostCompletion(),
) {
    /** Standard builder work: buildings (army + resources), defences, traps, guardians, heroes, and any target TH steps. */
    val standardBuilderWork: RoadTotals get() = buildings + defences + traps + guardians + heroes + townHallUpgrade

    /** Everything a builder does: standard builder work + crafted + supercharge. */
    val builderWork: RoadTotals get() = standardBuilderWork + crafted

    /** Combined builder work including supercharge. */
    val combinedBuilderWork: RoadTotals get() = builderWork + supercharge

    /** Structures total (defences + traps + army + resources) matching Clash Ninja's Structures row. */
    val structuresWork: RoadTotals get() = defences + traps + buildings

    /** Builder time when the work is shared across [builders], but never less than the longest single hero. */
    fun builderSeconds(builders: Int): Long =
        maxOf(builderWork.seconds / builders.coerceAtLeast(1), longestHeroSeconds)

    /** Heroes alone, with the same floor. */
    fun heroSeconds(builders: Int): Long =
        maxOf(heroes.seconds / builders.coerceAtLeast(1), longestHeroSeconds)

    /**
     * Overall share done (0..1, or null when nothing to do).
     * When [includeWalls] is false, returns the weighted timed share [RoadWork.overall] (exact ClashKing match);
     * when true, blends the resource-weighted wall progress in alongside the active timed groups.
     */
    fun overallDone(includeWalls: Boolean): Double? {
        if (!includeWalls) return work.overall
        val timed = work.overall
        val wallsDone = work.walls.done ?: return timed
        if (timed == null) return wallsDone
        val activeTimedGroups = listOf(
            work.buildings,
            work.heroTime,
            work.labTime,
            work.pets,
            work.defences,
            work.crafted,
            work.traps,
            work.guardians,
        ).count { it.total > 0 }
        return ((timed * activeTimedGroups) + wallsDone) / (activeTimedGroups + 1)
    }

    /**
     * Share of the upgrade time already done across every group that has upgrade time (walls take none and are left out),
     * 0..1; null when there is nothing to do. Long upgrades count for more than short ones, as in ClashKing.
     */
    val overallDone: Double? get() = work.overall

    /**
     * Returns a view of totals reduced by the player's active [GoldPassReduction].
     * Builder discount applies to buildings, army, resources, defences, crafted, traps, heroes, supercharge, walls, TH;
     * Research discount applies to troops, darkTroops, spells, siege, squads, pets, and guardians; Equipment ores and Helpers receive 0%.
     */
    fun withGoldPass(gp: GoldPassReduction): RoadToMax {
        val bf = gp.effectiveFactor(gp.builderPercent)
        val rf = gp.effectiveFactor(gp.researchPercent)
        if (bf >= 0.999999 && rf >= 0.999999) return this
        val longest = Math.round(longestHeroSeconds * bf)
        return copy(
            buildings = buildings.scaledFactor(bf),
            army = army.scaledFactor(bf),
            resources = resources.scaledFactor(bf),
            heroes = heroes.scaledFactor(bf),
            lab = lab.scaledFactor(rf),
            walls = walls.scaledFactor(bf),
            longestHeroSeconds = longest,
            defences = defences.scaledFactor(bf),
            crafted = crafted.scaledFactor(bf),
            traps = traps.scaledFactor(bf),
            supercharge = supercharge.scaledFactor(bf),
            townHallUpgrade = townHallUpgrade.scaledFactor(bf),
            guardians = guardians.scaledFactor(rf),
            troops = troops.scaledFactor(rf),
            darkTroops = darkTroops.scaledFactor(rf),
            spells = spells.scaledFactor(rf),
            siege = siege.scaledFactor(rf),
            squads = squads.scaledFactor(rf),
            pets = pets.scaledFactor(rf),
        )
    }
}

data class BuilderBaseWork(
    val buildings: WorkShare = WorkShare(),
    val defences: WorkShare = WorkShare(),
    val traps: WorkShare = WorkShare(),
    val walls: WorkShare = WorkShare(),
    val heroes: WorkShare = WorkShare(),
    val starLab: WorkShare = WorkShare(),
    val heroTime: WorkShare = WorkShare(),
    val starLabTime: WorkShare = WorkShare(),
)

/** Everything left to max Builder Base 2.0 for the current Builder Hall. */
data class BuilderBaseRoad(
    val builderHall: Int,
    val buildings: RoadTotals,
    val defences: RoadTotals,
    val traps: RoadTotals,
    val heroes: RoadTotals,
    val starLab: RoadTotals,
    val walls: RoadTotals = RoadTotals(),
    val longestHeroSeconds: Long = 0L,
    val wallLevels: LevelShare = LevelShare(),
    val work: BuilderBaseWork = BuilderBaseWork(),
    val items: List<RoadItem> = emptyList(),
) {
    val masterBuilderWork: RoadTotals get() = buildings + defences + traps + heroes

    fun builderSeconds(bbBuilders: Int): Long =
        maxOf(masterBuilderWork.seconds / bbBuilders.coerceAtLeast(1), longestHeroSeconds)

    val overallDone: Double?
        get() = (work.buildings + work.defences + work.traps + work.heroTime + work.starLabTime).done
}

/** The work done and left in one group: upgrade seconds, or for walls (no timer) resources. */
data class WorkShare(val total: Long = 0, val left: Long = 0) {
    operator fun plus(o: WorkShare) = WorkShare(total + o.total, left + o.left)

    /** 0..1, or null when the group has no work at this Town Hall. */
    val done: Double? get() = if (total > 0) ((total - left).toDouble() / total).coerceIn(0.0, 1.0) else null
}

data class RoadWork(
    val buildings: WorkShare = WorkShare(),
    val heroes: WorkShare = WorkShare(),
    val lab: WorkShare = WorkShare(),
    val pets: WorkShare = WorkShare(),
    val walls: WorkShare = WorkShare(),
    val defences: WorkShare = WorkShare(),
    val crafted: WorkShare = WorkShare(),
    val traps: WorkShare = WorkShare(),
    val guardians: WorkShare = WorkShare(),
    val troops: WorkShare = WorkShare(),
    val spells: WorkShare = WorkShare(),
    val siege: WorkShare = WorkShare(),
    val equipment: WorkShare = WorkShare(),
    /** Heroes by time, for the overall figure (the heroes card itself counts levels, as ClashKing does). */
    val heroTime: WorkShare = WorkShare(),
    /** The laboratory by time, for the overall figure (its cards count levels). */
    val labTime: WorkShare = WorkShare(),
    val army: WorkShare = WorkShare(),
    val resources: WorkShare = WorkShare(),
    val darkTroops: WorkShare = WorkShare(),
    val squads: WorkShare = WorkShare(),
    val supercharge: WorkShare = WorkShare(),
) {
    /** Everything measured in time (all groups but walls) taken together. */
    val overall: Double? get() = (buildings + heroTime + labTime + pets + defences + crafted + traps + guardians).done

    /** Clash Ninja "Structures" completion bar (defences + traps + army + resources). */
    val structuresDone: Double? get() = (defences + traps + buildings).done
}

/** Levels owned against levels at the Town Hall limit, per group: what "done" is measured by (not owned counts as 0). */
data class RoadLevels(
    val buildings: LevelShare = LevelShare(),
    val heroes: LevelShare = LevelShare(),
    val lab: LevelShare = LevelShare(),
    val pets: LevelShare = LevelShare(),
    val walls: LevelShare = LevelShare(),
    val defences: LevelShare = LevelShare(),
    val crafted: LevelShare = LevelShare(),
    val traps: LevelShare = LevelShare(),
    val guardians: LevelShare = LevelShare(),
    val troops: LevelShare = LevelShare(),
    val spells: LevelShare = LevelShare(),
    val siege: LevelShare = LevelShare(),
    val equipment: LevelShare = LevelShare(),
    val army: LevelShare = LevelShare(),
    val resources: LevelShare = LevelShare(),
    val darkTroops: LevelShare = LevelShare(),
    val squads: LevelShare = LevelShare(),
    val supercharge: LevelShare = LevelShare(),
)

/**
 * One item (all copies of it) for the lists under the cards: [group] is b buildings, d defences, w walls,
 * h heroes, l troops, x spells, m siege machines, e hero equipment, t traps, p pets, c crafted defense modules, g guardians;
 * [subGroup] refines `b` (`a` army, `r` resources) and `l` (`k` dark troops, `s` squads);
 * [levels] are the copies' levels, best first, with copies you do not have as 0.
 */
class RoadItem(
    val id: Int,
    val group: Char,
    val levels: List<Int>,
    val maxLevel: Int,
    val name: String? = null,
    val subGroup: Char = group,
    val remainingSeconds: Long = 0,
    val remainingCost: RoadTotals = RoadTotals(),
    val superchargeLevels: List<Int> = emptyList(),
    val superchargeMax: Int = 0,
    val parentId: Int? = null,
    val parentName: String? = null,
    val activeTimers: List<Long> = emptyList(),
    val depletesSoon: Boolean = false,
    val heroName: String? = null,
    val rarity: String? = null,
    val prodBuildingLevel: Int? = null,
) {
    val count: Int get() = levels.size
    val lowest: Int get() = levels.minOrNull() ?: 0
    val levelsLeft: Int get() = levels.sumOf { (maxLevel - it).coerceAtLeast(0) }
    val maxed: Boolean get() = levelsLeft == 0
    val superchargeLevelsLeft: Int
        get() = if (superchargeMax <= 0) 0
        else (0 until count).sumOf { idx -> (superchargeMax - (superchargeLevels.getOrNull(idx) ?: 0)).coerceAtLeast(0) }
}

/** The sum of the levels you have and the sum of the levels you could have at this Town Hall. */
data class LevelShare(val have: Long = 0, val max: Long = 0) {
    operator fun plus(o: LevelShare) = LevelShare(have + o.have, max + o.max)

    /** 0..1, or null when there is nothing at this Town Hall. */
    val done: Double? get() = if (max > 0) (have.toDouble() / max).coerceIn(0.0, 1.0) else null
}

object RoadToMaxCalc {
    private const val CRAFTING_STATION = 1000097
    /** The Workshop's machines: the laboratory item ids that are siege machines, not troops. */
    private val SIEGE_MACHINES = setOf(4000051, 4000052, 4000062, 4000075, 4000087, 4000091, 4000092, 4000135, 4000188)

    /**
     * Adjusts [rawCount] for Home Village buildings consumed by merged defenses (TH16–19)
     * and the Eagle Artillery merged into Town Hall 17+.
     *
     * - Ricochet Cannon (1000085): consumes 2 × Cannon (1000008)
     * - Multi-Archer Tower (1000084): consumes 2 × Archer Tower (1000009)
     * - Multi-Gear Tower (1000079): consumes 1 × Cannon (1000008) + 1 × Archer Tower (1000009)
     * - Super Wizard Tower (1000102): consumes 2 × Wizard Tower (1000011)
     * - Firecracker Tower (1000108): consumes 1 × Archer Tower (1000009) + 1 × Scattershot (1000067)
     * - Town Hall 17+: merges Eagle Artillery (1000031) into the Town Hall
     */
    internal fun effectiveHomeCount(id: Int, townHall: Int, rawCount: Int, export: VillageExport): Int {
        if (rawCount <= 0) return 0
        fun ownedCopies(buildingId: Int): Int = export.ownedLevels[buildingId]?.size ?: 0
        val consumed = when (id) {
            1000008 -> ownedCopies(1000085) * 2 + ownedCopies(1000079)
            1000009 -> ownedCopies(1000084) * 2 + ownedCopies(1000079) + ownedCopies(1000108)
            1000011 -> ownedCopies(1000102) * 2
            1000067 -> ownedCopies(1000108)
            1000031 -> if (townHall >= 17) 1 else 0
            else -> 0
        }
        val adjusted = (rawCount - consumed).coerceAtLeast(0)
        // Builder's Hut (1000015): don't force unbought gem huts beyond what the player owns when at least one is owned.
        if (id == GameIds.BUILDERS_HUT && ownedCopies(id) > 0) {
            return ownedCopies(id).coerceAtMost(rawCount)
        }
        return maxOf(adjusted, ownedCopies(id).coerceAtMost(rawCount))
    }

    /** Null when the export has no Town Hall, no owned items, or the bundled data is empty. */
    fun compute(
        data: MaxData,
        export: VillageExport,
        targetTownHall: Int? = null,
        now: Long? = null,
        subtractActiveTimers: Boolean = false,
    ): RoadToMax? {
        val currentTh = export.townHallLevel?.coerceIn(1, data.maxTownHall.coerceAtLeast(1)) ?: return null
        val townHall = (targetTownHall ?: currentTh).coerceIn(currentTh, data.maxTownHall.coerceAtLeast(1))
        if (data.items.isEmpty() || export.ownedLevels.isEmpty()) return null
        var buildings = RoadTotals(); var army = RoadTotals(); var resources = RoadTotals()
        var heroes = RoadTotals(); var lab = RoadTotals(); var pets = RoadTotals(); var walls = RoadTotals()
        var defences = RoadTotals(); var lDefences = LevelShare(); var crafted = RoadTotals(); var lCrafted = LevelShare()
        val rows = mutableListOf<RoadItem>()
        var lBuildings = LevelShare(); var lArmy = LevelShare(); var lResources = LevelShare()
        var lHeroes = LevelShare(); var lLab = LevelShare(); var lPets = LevelShare(); var lWalls = LevelShare()
        var longestHero = 0L
        var wB = WorkShare(); var wArmy = WorkShare(); var wResources = WorkShare()
        var wH = WorkShare(); var wL = WorkShare(); var wP = WorkShare(); var wW = WorkShare()
        var wD = WorkShare(); var wC = WorkShare(); var wT = WorkShare(); var wHT = WorkShare()
        var traps = RoadTotals(); var lTraps = LevelShare()
        var troops = RoadTotals(); var darkTroops = RoadTotals(); var spells = RoadTotals(); var siege = RoadTotals(); var squads = RoadTotals()
        var equipment = RoadTotals()
        var guardians = RoadTotals(); var lGuardians = LevelShare(); var wG = WorkShare()
        var lTroops = LevelShare(); var lDarkTroops = LevelShare(); var lSpells = LevelShare(); var lSiege = LevelShare(); var lSquads = LevelShare()
        var lEquip = LevelShare()
        var wLT = WorkShare(); var wTroops = WorkShare(); var wDarkTroops = WorkShare(); var wSpells = WorkShare(); var wSiege = WorkShare(); var wSquads = WorkShare()
        var wEquip = WorkShare()
        var supercharge = RoadTotals(); var lSupercharge = LevelShare(); var wSupercharge = WorkShare()
        var cStructures = WorkShare(); var cSupercharge = WorkShare(); var cCrafted = WorkShare()
        var cLab = WorkShare(); var cHeroes = WorkShare(); var cEquipment = WorkShare()
        var cPets = WorkShare(); var cWalls = WorkShare()

        val activeByKey = HashMap<Pair<Int, Int>, ArrayDeque<Long>>()
        val activeScById = HashMap<Int, ArrayDeque<Long>>()
        if (subtractActiveTimers && now != null) {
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

        for ((id, item) in data.items) {
            if (item.kind !in "bhlpwe") continue // Builder Base items (capital letters) are handled in computeBuilderBase
            val maxLevel = item.steps.indexOfLast { it.townHall <= townHall } + 1
            if (maxLevel == 0) continue
            // Crafting Station modules only count once the Crafting Station is in the village.
            if (item.kind == 'b' && item.category == 'c' && !export.ownedLevels.containsKey(CRAFTING_STATION)) continue
            val rawCount = if (item.counts == null) 1 else item.counts.getOrElse(townHall) { item.counts.lastOrNull() ?: 0 }
            val count = effectiveHomeCount(id, townHall, rawCount, export)
            if (count == 0) continue
            // The best copies first: if the export lists more than allowed, the extra low ones are ignored.
            // An upgrade in progress is not done yet: the copy keeps its current level and the whole next level stays to do.
            val base = (export.ownedLevels[id] ?: emptyList()).toMutableList()
            for (real in export.upgradingLevels[id].orEmpty()) {
                val at = base.indexOf(real + 1)
                if (at >= 0) base[at] = real
            }
            val owned = base.sortedDescending().take(count).toMutableList()
            // Missing copies: unbuilt buildings start from nothing; troops, spells, and equipment are unlocked at level 1 (free).
            val missingLevel = if (item.kind == 'l' || item.kind == 'e') 1 else 0
            // For the share done, a copy or a troop you do not have yet counts as level 0.
            val ownedSum = owned.sumOf { it.coerceAtMost(maxLevel).toLong() } // levels above this Town Hall's cap are not counted
            val shown = owned.toList() + List((count - owned.size).coerceAtLeast(0)) { 0 }
            while (owned.size < count) owned += missingLevel

            var total = RoadTotals()
            if (item.kind == 'w') {
                // Respect staged wall level caps (e.g. TH19 allows max 150 walls at level 20).
                val countsByLvl = IntArray(maxLevel + 1)
                for (lvl in owned) countsByLvl[lvl.coerceIn(0, maxLevel)]++
                for (targetLvl in 1..maxLevel) {
                    val step = item.steps[targetLvl - 1]
                    val cap = data.wallCaps[targetLvl] ?: count
                    val alreadyAtOrAbove = (targetLvl..maxLevel).sumOf { countsByLvl[it] }
                    val canUpgrade = (cap - alreadyAtOrAbove).coerceAtLeast(0)
                    val below = (0 until targetLvl).sumOf { countsByLvl[it] }.coerceAtMost(canUpgrade)
                    if (below > 0) {
                        repeat(below) { total = total.add(step) }
                    }
                }
            } else {
                for (level in owned) {
                    var chain = 0L
                    val start = level.coerceAtLeast(missingLevel)
                    val matchedActiveRem = activeByKey[id to start]?.removeFirstOrNull()
                    for (i in start until maxLevel) {
                        val st = item.steps[i]
                        if (i == start && matchedActiveRem != null) {
                            total = total.copy(
                                seconds = total.seconds + matchedActiveRem,
                                activeSeconds = total.activeSeconds + matchedActiveRem,
                            )
                            chain += matchedActiveRem
                        } else {
                            total = total.add(st)
                            chain += st.seconds
                        }
                    }
                    if (item.kind == 'h') longestHero = maxOf(longestHero, chain)
                }
            }

            // Supercharges on home buildings at max level.
            val scSteps = item.superchargeSteps.filter { it.townHall <= townHall }
            val scMax = scSteps.size
            val scOwnedRaw = (export.superchargeLevels[id] ?: emptyList()).sortedDescending().take(count)
            val scOwned = scOwnedRaw + List((count - scOwnedRaw.size).coerceAtLeast(0)) { 0 }
            var scFullCost = 0L
            var scLeftCostVal = 0L
            if (scMax > 0) {
                var scLeftCost = RoadTotals()
                var scFull = 0L
                var scLeft = 0L
                for (st in scSteps) {
                    scFull += st.seconds
                    scFullCost += if (st.resource == 2) st.cost * 100L else st.cost
                }
                scFull *= count
                scFullCost *= count
                val scActivePool = activeScById[id]
                for (scLvl in scOwned) {
                    val scStart = scLvl.coerceIn(0, scMax)
                    val matchedScRem = if (scStart < scMax) {
                        scActivePool?.removeFirstOrNull() ?: activeByKey[id to maxLevel]?.removeFirstOrNull()
                    } else null
                    for (i in scStart until scMax) {
                        val st = scSteps[i]
                        if (i == scStart && matchedScRem != null) {
                            scLeftCost = scLeftCost.copy(
                                seconds = scLeftCost.seconds + matchedScRem,
                                activeSeconds = scLeftCost.activeSeconds + matchedScRem,
                            )
                            scLeft += matchedScRem
                        } else {
                            scLeftCost = scLeftCost.add(st)
                            scLeft += st.seconds
                        }
                        scLeftCostVal += if (st.resource == 2) st.cost * 100L else st.cost
                    }
                }
                supercharge += scLeftCost
                lSupercharge += LevelShare(scOwned.sumOf { it.coerceAtMost(scMax).toLong() }, count.toLong() * scMax)
                wSupercharge += WorkShare(scFull, scLeft.coerceAtMost(scFull))
                cSupercharge += WorkShare(scFullCost, scLeftCostVal.coerceAtMost(scFullCost))
            }

            // Cumulative resource-cost completion (matching Clash Ninja's Completion % bars).
            fun costWeight(st: MaxStep): Long = when {
                item.kind == 'e' -> st.cost + st.glowyOre * 10L + st.starryOre * 100L
                st.resource == 2 -> st.cost * 100L
                else -> st.cost
            }
            val costShare = if (item.kind == 'w') {
                var wFull = 0L
                var wLeft = 0L
                val countsByLvl = IntArray(maxLevel + 1)
                for (lvl in owned) countsByLvl[lvl.coerceIn(0, maxLevel)]++
                for (targetLvl in 1..maxLevel) {
                    val step = item.steps[targetLvl - 1]
                    val cap = data.wallCaps[targetLvl] ?: count
                    wFull += step.cost * cap
                    val alreadyAtOrAbove = (targetLvl..maxLevel).sumOf { countsByLvl[it] }
                    val canUpgrade = (cap - alreadyAtOrAbove).coerceAtLeast(0)
                    val below = (0 until targetLvl).sumOf { countsByLvl[it] }.coerceAtMost(canUpgrade)
                    wLeft += step.cost * below
                }
                WorkShare(wFull, wLeft.coerceAtMost(wFull))
            } else {
                var cFull = 0L
                for (i in missingLevel until maxLevel) cFull += costWeight(item.steps[i])
                cFull *= count
                var cLeft = 0L
                for (lvl in owned) {
                    for (i in lvl.coerceAtLeast(missingLevel) until maxLevel) {
                        cLeft += costWeight(item.steps[i])
                    }
                }
                WorkShare(cFull, cLeft.coerceAtMost(cFull))
            }

            val share = LevelShare(ownedSum, owned.size.toLong() * maxLevel)
            // Work for the time share: every step of every copy, and what is left of it. Walls have no timer, so they count resources.
            fun weight(st: MaxStep) = if (item.kind == 'w' || item.kind == 'e') st.cost else st.seconds
            fun levelWeight(st: MaxStep) = if (item.kind == 'h' || item.kind == 'l' || item.kind == 'e') 1L else weight(st)
            val (full, fullLv, left, leftLv) = if (item.kind == 'w') {
                // Respect wall caps in work share so walls % matches costCompletion.walls.
                arrayOf(costShare.total, costShare.total, costShare.left, costShare.left)
            } else {
                var f = 0L; var fLv = 0L
                for (i in missingLevel until maxLevel) {
                    f += weight(item.steps[i])
                    fLv += levelWeight(item.steps[i])
                }
                f *= count; fLv *= count
                var l = 0L; var lLv = 0L
                for (level in owned) {
                    for (i in level.coerceAtLeast(0) until maxLevel) {
                        l += weight(item.steps[i])
                        lLv += levelWeight(item.steps[i])
                    }
                }
                arrayOf(f, fLv, l, lLv)
            }
            // Heroes, troops, spells, siege machines and equipment show the levels done (an item you do not have counts as level 0), as ClashKing does.
            val work = if (item.kind == 'h' || item.kind == 'l' || item.kind == 'e') {
                WorkShare(share.max, share.max - share.have)
            } else {
                WorkShare(fullLv, leftLv.coerceAtMost(fullLv))
            }
            val timeWork = WorkShare(full, left.coerceAtMost(full))
            // Traps (ids from 12,000,000) and Guardians (107,000,000+) get dedicated groups.
            val group = if (item.kind == 'b' && item.category in "dc") item.category
            else if (item.kind == 'b' && item.category == 'p' && id in 107_000_000..107_999_999) 'g'
            else if (item.kind == 'b' && item.category == 'p' && id >= 12_000_000) 't'
            else if (item.kind == 'l' && id >= 26_000_000) 'x' // spells
            else if (item.kind == 'l' && id in SIEGE_MACHINES) 'm'
            else item.kind
            val subGroup = when {
                group == 'b' && item.category == 'a' -> 'a'
                group == 'b' -> 'r'
                group == 'l' && item.prodBuilding == 'd' -> 'k'
                group == 'l' && item.prodBuilding == 's' -> 's'
                else -> group
            }
            rows += RoadItem(
                id = id,
                group = group,
                levels = shown,
                maxLevel = maxLevel,
                name = item.name,
                subGroup = subGroup,
                remainingSeconds = total.seconds,
                remainingCost = total,
                superchargeLevels = scOwned,
                superchargeMax = scMax,
                parentId = item.parentId,
                parentName = item.parentName,
                activeTimers = if (subtractActiveTimers && now != null) {
                    val el = (now - export.timestamp).coerceAtLeast(0L)
                    export.jobs.filter { it.dataId == id }.map { (it.remainingAtT0 - el).coerceAtLeast(0L) }
                } else emptyList(),
                depletesSoon = item.depletesSoon,
                heroName = item.heroName,
                rarity = item.rarity,
                prodBuildingLevel = item.prodBuildingLevel,
            )
            when (group) {
                'c' -> { crafted += total; lCrafted += share; wC += work; cCrafted += costShare }
                'd' -> { defences += total; lDefences += share; wD += work; cStructures += costShare }
                'b' -> {
                    buildings += total; lBuildings += share; wB += work; cStructures += costShare
                    if (subGroup == 'a') { army += total; lArmy += share; wArmy += work }
                    else { resources += total; lResources += share; wResources += work }
                }
                'g' -> { guardians += total; lGuardians += share; wG += work }
                'h' -> { heroes += total; lHeroes += share; wH += work; wHT += timeWork; cHeroes += costShare }
                't' -> { traps += total; lTraps += share; wT += work; cStructures += costShare }
                'l' -> {
                    lab += total; lLab += share; wL += work; wLT += timeWork; cLab += costShare
                    when (subGroup) {
                        'k' -> { darkTroops += total; lDarkTroops += share; wDarkTroops += work }
                        's' -> { squads += total; lSquads += share; wSquads += work }
                        else -> { troops += total; lTroops += share; wTroops += work }
                    }
                }
                'x' -> { lab += total; lLab += share; wL += work; wLT += timeWork; spells += total; lSpells += share; wSpells += work; cLab += costShare }
                'm' -> { lab += total; lLab += share; wL += work; wLT += timeWork; siege += total; lSiege += share; wSiege += work; cLab += costShare }
                'e' -> { equipment += total; lEquip += share; wEquip += work; cEquipment += costShare }
                'p' -> { pets += total; lPets += share; wP += work; cPets += costShare }
                'w' -> { walls += total; lWalls += share; wW += work; cWalls += costShare }
            }
        }

        // Helpers (Gem upgrades remaining up to target Town Hall).
        var helpersTotals = RoadTotals()
        val helperList = ArrayList<HelperRemaining>()
        for ((hId, hSteps) in data.helpers) {
            val hMax = hSteps.indexOfLast { it.townHall <= townHall } + 1
            if (hMax <= 0) continue
            val hLvl = export.helper(hId)?.level?.coerceIn(0, hMax) ?: 0
            var hTotals = RoadTotals()
            for (i in hLvl until hMax) hTotals = hTotals.add(hSteps[i])
            helpersTotals += hTotals
            helperList += HelperRemaining(hId, hLvl, hMax, hTotals.gems)
        }

        // Town Hall upgrades when comparing against a higher target Town Hall.
        var thTotals = RoadTotals()
        if (townHall > currentTh && data.townHallSteps.isNotEmpty()) {
            val thMax = townHall.coerceAtMost(data.townHallSteps.size)
            for (i in currentTh until thMax) {
                thTotals = thTotals.add(data.townHallSteps[i])
            }
        }

        return RoadToMax(
            townHall = currentTh,
            buildings = buildings,
            heroes = heroes,
            lab = lab,
            pets = pets,
            walls = walls,
            levels = RoadLevels(
                lBuildings, lHeroes, lLab, lPets, lWalls, lDefences, lCrafted, lTraps, lGuardians,
                lTroops, lSpells, lSiege, lEquip, lArmy, lResources, lDarkTroops, lSquads, lSupercharge,
            ),
            longestHeroSeconds = longestHero,
            defences = defences,
            crafted = crafted,
            traps = traps,
            items = rows,
            work = RoadWork(
                wB, wH, wL, wP, wW, wD, wC, wT, wG, wTroops, wSpells, wSiege, wEquip, wHT, wLT,
                wArmy, wResources, wDarkTroops, wSquads, wSupercharge,
            ),
            troops = troops,
            spells = spells,
            siege = siege,
            equipment = equipment,
            guardians = guardians,
            targetTownHall = townHall,
            army = army,
            resources = resources,
            darkTroops = darkTroops,
            squads = squads,
            supercharge = supercharge,
            helpers = helpersTotals,
            helperBreakdown = helperList,
            townHallUpgrade = thTotals,
            costCompletion = CostCompletion(
                structures = cStructures,
                supercharge = cSupercharge,
                crafted = cCrafted,
                lab = cLab,
                heroes = cHeroes,
                equipment = cEquipment,
                pets = cPets,
                walls = cWalls,
            ),
        )
    }

    /** Computes everything left to max Builder Base 2.0 (`buildings2`, `traps2`, `units2`, `heroes2`). */
    fun computeBuilderBase(data: MaxData, export: VillageExport): BuilderBaseRoad? {
        val bh = Bedtime.builderHall(export) ?: export.ownedLevels[GameIds.BUILDER_HALL]?.maxOrNull() ?: return null
        if (bh < 1 || data.items.isEmpty() || export.ownedLevels.isEmpty()) return null
        var buildings = RoadTotals(); var defences = RoadTotals(); var traps = RoadTotals()
        var walls = RoadTotals(); var heroes = RoadTotals(); var starLab = RoadTotals()
        var wB = WorkShare(); var wD = WorkShare(); var wT = WorkShare(); var wW = WorkShare()
        var wH = WorkShare(); var wS = WorkShare(); var wHT = WorkShare(); var wST = WorkShare()
        var longestHero = 0L
        val rows = mutableListOf<RoadItem>()
        for ((id, item) in data.items) {
            if (item.kind !in "BMS") continue
            val maxLevel = item.steps.indexOfLast { it.townHall <= bh } + 1
            if (maxLevel == 0) continue
            val count = if (item.counts == null) 1 else item.counts.getOrElse(bh) { item.counts.lastOrNull() ?: 0 }
            if (count == 0) continue
            val base = (export.ownedLevels[id] ?: emptyList()).toMutableList()
            for (real in export.upgradingLevels[id].orEmpty()) {
                val at = base.indexOf(real + 1)
                if (at >= 0) base[at] = real
            }
            val owned = base.sortedDescending().take(count).toMutableList()
            // Builder Base troops/machines that unlock later have leading free padding steps so their index matches game level.
            val leadingFree = item.steps.takeWhile { it.seconds == 0L && it.cost == 0L }.size.coerceAtLeast(1)
            val missingLevel = if (item.kind == 'S' || item.kind == 'M') leadingFree else 0
            val ownedSum = owned.sumOf { it.coerceAtMost(maxLevel).toLong() }
            val shown = owned.toList() + List((count - owned.size).coerceAtLeast(0)) { 0 }
            while (owned.size < count) owned += missingLevel
            var total = RoadTotals()
            for (level in owned) {
                var chain = 0L
                for (i in level.coerceAtLeast(0) until maxLevel) {
                    total = total.add(item.steps[i])
                    chain += item.steps[i].seconds
                }
                if (item.kind == 'M') longestHero = maxOf(longestHero, chain)
            }
            val share = LevelShare(ownedSum, owned.size.toLong() * maxLevel)
            var full = 0L; var left = 0L
            for (i in missingLevel until maxLevel) full += item.steps[i].seconds
            full *= count
            for (level in owned) for (i in level.coerceAtLeast(0) until maxLevel) left += item.steps[i].seconds
            val timeWork = WorkShare(full, left.coerceAtMost(full))
            val levelWork = WorkShare(share.max, (share.max - share.have).coerceAtLeast(0L))
            val group = when {
                item.kind == 'B' && item.category == 'w' -> 'w'
                item.kind == 'B' && id >= 12_000_000 -> 't'
                item.kind == 'B' && item.category == 'd' -> 'd'
                item.kind == 'B' -> 'b'
                item.kind == 'M' -> 'h'
                else -> 'l'
            }
            rows += RoadItem(id, group, shown, maxLevel, item.name)
            when (group) {
                'b' -> { buildings += total; wB += timeWork }
                'd' -> { defences += total; wD += timeWork }
                't' -> { traps += total; wT += timeWork }
                'w' -> {
                    val fullWallCost = (0 until maxLevel).sumOf { item.steps[it].cost } * count
                    val leftWallCost = total.builderGold + total.gold
                    walls += total
                    wW += WorkShare(fullWallCost, leftWallCost.coerceAtMost(fullWallCost))
                }
                'h' -> { heroes += total; wH += levelWork; wHT += timeWork }
                'l' -> { starLab += total; wS += levelWork; wST += timeWork }
            }
        }
        val wallLvls = export.collection.bbWallLevels
        val wallShare = LevelShare(
            have = wallLvls.sumOf { it.coerceAtMost(bh).toLong() },
            max = wallLvls.size.toLong() * bh,
        )
        return BuilderBaseRoad(
            builderHall = bh,
            buildings = buildings,
            defences = defences,
            traps = traps,
            heroes = heroes,
            starLab = starLab,
            walls = walls,
            longestHeroSeconds = longestHero,
            wallLevels = wallShare,
            work = BuilderBaseWork(wB, wD, wT, wW, wH, wS, wHT, wST),
            items = rows,
        )
    }
}
