package com.snkb.chieftimer.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Parses the Clash of Clans village data export (Settings → Data Export → Copy).
 * Pure Kotlin, no Android dependencies. Builder Base sections (`buildings2`, `traps2`, `heroes2`,
 * `units2`) become [JobCategory.BB_BUILDER] / [JobCategory.STAR_LAB] jobs; Builder Base boosts are ignored.
 */
object ExportParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val parseCacheLock = Any()
    private val parseCache = object : LinkedHashMap<String, ParseResult.Success>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ParseResult.Success>?): Boolean = size > 12
    }

    fun parse(text: String): ParseResult {
        val trimmed = text.trim()
        if (trimmed.length <= 250_000) {
            synchronized(parseCacheLock) { parseCache[trimmed] }?.let { return it }
        }
        val root = try {
            json.parseToJsonElement(trimmed)
        } catch (e: Exception) {
            return ParseResult.Invalid("Not JSON")
        }
        if (root !is JsonObject) return ParseResult.Invalid("Not a JSON object")

        val tag = (root["tag"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (tag == null || !tag.startsWith("#")) return ParseResult.Invalid("Missing or invalid tag")
        val timestamp = (root["timestamp"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
            ?: return ParseResult.Invalid("Missing or invalid timestamp")
        val buildings = root["buildings"] as? JsonArray
            ?: return ParseResult.Invalid("Missing buildings")

        val jobs = mutableListOf<Job>()
        val helperOnFinished = mutableSetOf<JobCategory>()

        /** Adds a job if [obj] has a `timer`; a helper link on an item without one means the helper is idle. */
        fun visit(obj: JsonObject, category: JobCategory, source: JobSource, parentId: Int? = null, typeId: Int? = null) {
            val job = obj.toJob(category, source, parentId, typeId)
            if (job != null) jobs += job
            else if (obj.flag("helper_recurrent")) helperOnFinished += category
        }
        fun visitAll(section: String, category: JobCategory, source: JobSource) =
            root.array(section).objects().forEach { visit(it, category, source) }

        // Builder jobs: buildings (incl. nested crafted-defense modules), traps, heroes, guardians.
        for (b in buildings.objects()) {
            visit(b, JobCategory.BUILDER, JobSource.BUILDING)
            val parentId = b.int("data")
            for (type in b.array("types").objects()) {
                val typeId = type.int("data")
                for (module in type.array("modules").objects()) {
                    visit(module, JobCategory.BUILDER, JobSource.MODULE, parentId, typeId)
                }
            }
        }
        visitAll("traps", JobCategory.BUILDER, JobSource.TRAP)
        visitAll("heroes", JobCategory.BUILDER, JobSource.HERO)
        visitAll("guardians", JobCategory.BUILDER, JobSource.GUARDIAN)

        // Lab: units, spells, siege machines.
        visitAll("units", JobCategory.LAB, JobSource.UNIT)
        visitAll("spells", JobCategory.LAB, JobSource.SPELL)
        visitAll("siege_machines", JobCategory.LAB, JobSource.SIEGE_MACHINE)

        // Pet house.
        visitAll("pets", JobCategory.PET, JobSource.PET)

        // Builder Base (night village). Entries without a `timer` (most of them) are skipped by `visit`.
        visitAll("buildings2", JobCategory.BB_BUILDER, JobSource.BB_BUILDING)
        visitAll("traps2", JobCategory.BB_BUILDER, JobSource.BB_TRAP)
        visitAll("heroes2", JobCategory.BB_BUILDER, JobSource.BB_HERO)
        visitAll("units2", JobCategory.STAR_LAB, JobSource.BB_UNIT)

        // Active home-village builder potion (the Builder Base `clocktower_*` timers are read below).
        val boostsObj = root["boosts"] as? JsonObject
        val builderBoost = boostsObj?.long("builder_boost")?.takeIf { it > 0 }
        // Same shape for the research potion; the pet potion's key is matched loosely (anything with "pet" and "boost").
        val labBoost = boostsObj?.long("lab_boost")?.takeIf { it > 0 }
        // Builder Bite (magic snack): `builder_consumable`, remaining seconds.
        val builderBite = boostsObj?.long("builder_consumable")?.takeIf { it > 0 }
        // Study Soup (magic snack): `lab_consumable`, remaining seconds.
        val studySoup = boostsObj?.long("lab_consumable")?.takeIf { it > 0 }
        val petBoost = boostsObj
            ?.entries
            ?.firstOrNull { it.key.contains("pet", ignoreCase = true) && it.key.contains("boost", ignoreCase = true) }
            ?.let { (it.value as? JsonPrimitive)?.longOrNull }
            ?.takeIf { it > 0 }

        // Clock Tower (Builder Base): only trusted when the building is in `buildings2`; zero / missing / negative = none.
        val starLab = root.array("buildings2").objects().firstOrNull { it.int("data") == GameIds.STAR_LABORATORY }
        val homeLab = buildings.objects().firstOrNull { it.int("data") == GameIds.LABORATORY }
        val clockTower = root.array("buildings2").objects().firstOrNull { it.int("data") == GameIds.CLOCK_TOWER }
        val clockTowerBoost = boostsObj?.long("clocktower_boost")?.takeIf { clockTower != null && it > 0 }
        val clockTowerCooldown = boostsObj?.long("clocktower_cooldown")?.takeIf { clockTower != null && it > 0 }

        val townHall = buildings.objects().firstOrNull { it.int("data") == GameIds.TOWN_HALL }?.int("lvl")
        val huts = buildings.objects()
            .filter { it.int("data") == GameIds.BUILDERS_HUT }
            .sumOf { it.int("cnt") ?: 1 }
        val bobsHut = buildings.objects().any { it.int("data") == GameIds.BOBS_HUT }
        val gearedUpIds = buildings.objects()
            .filter { (it.int("gear_up") ?: 0) > 0 || it.flag("gear_up") }
            .mapNotNull { it.int("data") }
            .toSet()
        val gearUps = gearedUpIds.size.coerceAtMost(3)

        val helpers = root.array("helpers").objects().mapNotNull { h ->
            val id = h.int("data") ?: return@mapNotNull null
            Helper(dataId = id, level = h.int("lvl") ?: 0, cooldown = h.long("helper_cooldown") ?: 0L)
        }
        val buildingVariants = root.array("building_variants")
            ?.mapNotNull { (it as? JsonPrimitive)?.intOrNull }
            .orEmpty()

        val success = ParseResult.Success(
            VillageExport(
                tag = tag,
                timestamp = timestamp,
                townHallLevel = townHall,
                builderHutCount = huts,
                hasBobsHut = bobsHut,
                helpers = helpers,
                jobs = assignOccurrences(jobs),
                helperOnFinishedItem = helperOnFinished,
                builderBoostRemaining = builderBoost,
                labBoostRemaining = labBoost,
                petBoostRemaining = petBoost,
                builderBiteRemaining = builderBite,
                studySoupRemaining = studySoup,
                clockTowerLevel = clockTower?.int("lvl"),
                clockTowerBoostRemaining = clockTowerBoost,
                clockTowerCooldownRemaining = clockTowerCooldown,
                ownedLevels = ownedLevels(root),
                upgradingLevels = upgradingLevels(root),
                gearUpCount = gearUps,
                gearedUp = gearedUpIds,
                collection = parseCollection(root),
                hasStarLab = starLab != null || root.array("units2").objects().isNotEmpty(),
                starLabLevel = starLab?.int("lvl"),
                labLevel = homeLab?.int("lvl"),
                buildingVariants = buildingVariants,
                superchargeLevels = superchargeLevels(root),
            )
        )
        if (trimmed.length <= 250_000) {
            synchronized(parseCacheLock) { parseCache[trimmed] = success }
        }
        return success
    }

    private fun parseCollection(root: JsonObject): VillageCollection {
        val homeObs = root.array("obstacles").objects()
        val bbObs = root.array("obstacles2").objects()
        val hasGemBox = homeObs.any { it.int("data") == GameIds.OBSTACLE_GEM_BOX && (it.int("cnt") ?: 1) > 0 }
        val homeObsCount = homeObs
            .filter { it.int("data") != GameIds.OBSTACLE_GEM_BOX }
            .sumOf { (it.int("cnt") ?: 1).coerceAtLeast(0) }
        val bbObsCount = bbObs.sumOf { (it.int("cnt") ?: 1).coerceAtLeast(0) }
        val distinctObs = (homeObs.mapNotNull { it.int("data") } + bbObs.mapNotNull { it.int("data") }).toSet().size
        val decosCount = (root.array("decos").objects() + root.array("decos2").objects())
            .sumOf { (it.int("cnt") ?: 1).coerceAtLeast(0) }
        val skinsCount = (root.array("skins")?.size ?: 0) + (root.array("skins2")?.size ?: 0)
        val sceneriesCount = (root.array("sceneries")?.size ?: 0) + (root.array("sceneries2")?.size ?: 0)
        val housePartsCount = root.array("house_parts")?.size ?: 0
        val buildings2 = root.array("buildings2").objects()
        val gemMineLvl = buildings2.filter { it.int("data") == GameIds.GEM_MINE }.mapNotNull { it.int("lvl") }.maxOrNull()
        val bbWalls = buildList {
            for (w in buildings2) {
                if (w.int("data") != GameIds.BB_WALL) continue
                val lvl = (w.int("lvl") ?: 0) + if (w.long("timer") != null) 1 else 0
                val copies = (w.int("cnt") ?: 1).coerceIn(1, 500)
                repeat(copies) { add(lvl) }
            }
        }
        return VillageCollection(
            hasGemBox = hasGemBox,
            homeObstacleCount = homeObsCount,
            bbObstacleCount = bbObsCount,
            distinctObstacleTypes = distinctObs,
            decoCount = decosCount,
            skinCount = skinsCount,
            sceneryCount = sceneriesCount,
            housePartCount = housePartsCount,
            gemMineLevel = gemMineLvl,
            bbWallLevels = bbWalls,
        )
    }

    /** The levels of copies that have a `timer` (being upgraded), as the export states them: per data id. */
    private fun upgradingLevels(root: JsonObject): Map<Int, List<Int>> {
        val out = HashMap<Int, MutableList<Int>>()
        for (section in listOf(
            "buildings", "traps", "guardians", "units", "spells", "siege_machines", "heroes", "pets", "equipment",
            "buildings2", "traps2", "units2", "heroes2",
        )) {
            for (e in root.array(section).objects()) {
                val id = e.int("data") ?: continue
                if (e.long("timer") == null) continue
                out.getOrPut(id) { mutableListOf() } += (e.int("lvl") ?: 0).coerceAtLeast(0)
            }
        }
        for (station in root.array("buildings").objects()) {
            for (type in station.array("types").objects()) {
                for (m in type.array("modules").objects()) {
                    val id = m.int("data") ?: continue
                    if (m.long("timer") != null) out.getOrPut(id) { mutableListOf() } += (m.int("lvl") ?: 0).coerceAtLeast(0)
                }
            }
        }
        return out
    }

    /** Owned copies per data id: `cnt` copies at `lvl`; an entry with a `timer` is being upgraded, so it counts as `lvl + 1`. */
    private fun ownedLevels(root: JsonObject): Map<Int, List<Int>> {
        val owned = HashMap<Int, MutableList<Int>>()
        for (section in listOf(
            "buildings", "traps", "guardians", "units", "spells", "siege_machines", "heroes", "pets", "equipment",
            "buildings2", "traps2", "units2", "heroes2",
        )) {
            for (e in root.array(section).objects()) {
                val id = e.int("data") ?: continue
                val level = (e.int("lvl") ?: 0).coerceAtLeast(0) + if (e.long("timer") != null) 1 else 0
                val copies = (e.int("cnt") ?: 1).coerceIn(1, 1000)
                val list = owned.getOrPut(id) { mutableListOf() }
                repeat(copies) { list += level }
            }
        }
        // Crafting Station modules: buildings > types > modules, each with its own id and level.
        for (station in root.array("buildings").objects()) {
            for (type in station.array("types").objects()) {
                for (m in type.array("modules").objects()) {
                    val id = m.int("data") ?: continue
                    owned.getOrPut(id) { mutableListOf() } += (m.int("lvl") ?: 0).coerceAtLeast(0) + if (m.long("timer") != null) 1 else 0
                }
            }
        }
        return owned
    }

    /** Supercharge levels per home building id (`supercharge` integer on owned copies). */
    private fun superchargeLevels(root: JsonObject): Map<Int, List<Int>> {
        val out = HashMap<Int, MutableList<Int>>()
        for (e in root.array("buildings").objects()) {
            val id = e.int("data") ?: continue
            val sc = e.int("supercharge") ?: continue
            val copies = (e.int("cnt") ?: 1).coerceIn(1, 1000)
            val list = out.getOrPut(id) { mutableListOf() }
            repeat(copies) { list += sc }
        }
        return out
    }

    private fun assignOccurrences(jobs: List<Job>): List<Job> {
        val seen = HashMap<Triple<JobCategory, Int, Int>, Int>()
        return jobs.map { job ->
            val k = Triple(job.category, job.dataId, job.targetLevel)
            val n = seen.getOrDefault(k, 0)
            seen[k] = n + 1
            job.copy(occurrence = n)
        }
    }

    /** Returns a job if this object carries a `timer`; `gear_up` and other fields are not timers. */
    private fun JsonObject.toJob(
        category: JobCategory,
        source: JobSource,
        parentDataId: Int? = null,
        typeDataId: Int? = null,
    ): Job? {
        val timer = long("timer") ?: return null
        val id = int("data") ?: return null
        return Job(
            category = category,
            source = source,
            dataId = id,
            currentLevel = (int("lvl") ?: 0).coerceAtLeast(0),
            remainingAtT0 = timer.coerceAtLeast(0),
            helperLinked = flag("helper_recurrent"),
            parentDataId = parentDataId,
            typeDataId = typeDataId,
            isGoblin = flag("extra"),
            helperTimer = (long("helper_timer") ?: 0L).coerceAtLeast(0),
        )
    }

    /** True only for an actual `true` value (`"helper_recurrent": false` is common). */
    private fun JsonObject.flag(key: String): Boolean = (this[key] as? JsonPrimitive)?.booleanOrNull == true
    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
    private fun JsonObject.array(key: String): JsonArray? = this[key] as? JsonArray
    private fun JsonArray?.objects(): List<JsonObject> = this?.filterIsInstance<JsonObject>() ?: emptyList()
}
