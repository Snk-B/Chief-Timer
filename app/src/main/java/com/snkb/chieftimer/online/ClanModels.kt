package com.snkb.chieftimer.online

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PlayerAchievement(
    val name: String = "",
    val stars: Int = 0,
    val value: Int = 0,
    val target: Int = 0,
    val info: String = "",
    val completionInfo: String? = null,
    val village: String = "home",
) {
    val completed: Boolean get() = stars >= 3 || (target > 0 && value >= target) ||
        completionInfo?.trim()?.equals("Completed!", ignoreCase = true) == true
    val shownStars: Int get() = if (completed) 3 else stars.coerceIn(0, 3)
    val progress: Float get() = if (target > 0) (value.toFloat() / target).coerceIn(0f, 1f) else if (completed) 1f else 0f
}

@Serializable
data class ProfileClanRef(
    val tag: String = "",
    val name: String = "",
    @SerialName("clanLevel") val level: Int? = null,
    val badgeUrls: IconUrls? = null,
)

@Serializable
data class PlayerProfile(
    val tag: String = "",
    val name: String = "",
    val townHallLevel: Int = 0,
    val expLevel: Int = 0,
    val trophies: Int = 0,
    val bestTrophies: Int = 0,
    val builderBaseTrophies: Int = 0,
    val bestBuilderBaseTrophies: Int = 0,
    val warStars: Int = 0,
    val donations: Int = 0,
    val donationsReceived: Int = 0,
    val role: String? = null,
    val leagueTier: LeagueTier? = null,
    val clan: ProfileClanRef? = null,
    val achievements: List<PlayerAchievement> = emptyList(),
)

@Serializable
data class LeagueRef(val name: String = "")

@Serializable
data class ClanMember(
    val tag: String = "",
    val name: String = "",
    val role: String = "member",
    val clanRank: Int = 0,
    val previousClanRank: Int = 0,
    val townHallLevel: Int = 0,
    val expLevel: Int = 0,
    val builderBaseTrophies: Int = 0,
    val trophies: Int = 0,
    val donations: Int = 0,
    val donationsReceived: Int = 0,
    val leagueTier: LeagueTier? = null,
)

@Serializable
data class ClanDistrict(
    val id: Int = 0,
    val name: String = "",
    val districtHallLevel: Int = 0,
)

@Serializable
data class ClanCapitalInfo(
    val capitalHallLevel: Int = 0,
    val districts: List<ClanDistrict> = emptyList(),
)

@Serializable
data class ClanDetail(
    val tag: String = "",
    val name: String = "",
    val badgeUrls: IconUrls? = null,
    val clanLevel: Int = 0,
    val members: Int = 0,
    val warWins: Int = 0,
    val warLosses: Int = 0,
    val warTies: Int = 0,
    val warWinStreak: Int = 0,
    val isWarLogPublic: Boolean = true,
    val warLeague: LeagueRef? = null,
    val capitalLeague: LeagueRef? = null,
    val clanCapitalPoints: Int = 0,
    val clanCapital: ClanCapitalInfo? = null,
    val memberList: List<ClanMember> = emptyList(),
)

@Serializable
data class WarLogSide(
    val tag: String = "",
    val name: String = "",
    val badgeUrls: IconUrls? = null,
    val stars: Int = 0,
    val destructionPercentage: Double = 0.0,
)

@Serializable
data class WarLogEntry(
    val result: String? = null,
    val endTime: String? = null,
    val teamSize: Int = 0,
    val clan: WarLogSide? = null,
    val opponent: WarLogSide? = null,
)

@Serializable
data class WarLogResponse(val items: List<WarLogEntry> = emptyList())

@Serializable
data class RaidMember(
    val name: String = "",
    val attacks: Int = 0,
    val attackLimit: Int = 0,
    val bonusAttackLimit: Int = 0,
    val capitalResourcesLooted: Int = 0,
)

@Serializable
data class RaidAttackLog(
    val defender: ProfileClanRef? = null,
    val attackCount: Int = 0,
    val districtCount: Int = 0,
    val districtsDestroyed: Int = 0,
)

@Serializable
data class RaidSeason(
    val state: String = "",
    val startTime: String? = null,
    val endTime: String? = null,
    val capitalTotalLoot: Int = 0,
    val raidsCompleted: Int = 0,
    val totalAttacks: Int = 0,
    val enemyDistrictsDestroyed: Int = 0,
    val offensiveReward: Int = 0,
    val defensiveReward: Int = 0,
    val members: List<RaidMember> = emptyList(),
    val attackLog: List<RaidAttackLog> = emptyList(),
)

@Serializable
data class RaidSeasonsResponse(val items: List<RaidSeason> = emptyList())

@Serializable
data class GoldPassSeason(val startTime: String? = null, val endTime: String? = null)

enum class RosterSort {
    CLAN_RANK,
    TROPHIES,
    TOWN_HALL,
    DONATIONS,
    RECEIVED,
    BUILDER_TROPHIES,
    EXP_LEVEL,
    ROLE,
}

private fun roleOrder(role: String): Int = when (role) {
    "leader" -> 0
    "coLeader" -> 1
    "admin" -> 2
    else -> 3
}

fun sortMembers(members: List<ClanMember>, sort: RosterSort): List<ClanMember> = when (sort) {
    RosterSort.CLAN_RANK -> members.sortedBy { it.clanRank }
    RosterSort.TROPHIES -> members.sortedWith(compareByDescending<ClanMember> { it.trophies }.thenBy { it.clanRank })
    RosterSort.TOWN_HALL -> members.sortedWith(compareByDescending<ClanMember> { it.townHallLevel }.thenBy { it.clanRank })
    RosterSort.DONATIONS -> members.sortedWith(compareByDescending<ClanMember> { it.donations }.thenBy { it.clanRank })
    RosterSort.RECEIVED -> members.sortedWith(compareByDescending<ClanMember> { it.donationsReceived }.thenBy { it.clanRank })
    RosterSort.BUILDER_TROPHIES -> members.sortedWith(compareByDescending<ClanMember> { it.builderBaseTrophies }.thenBy { it.clanRank })
    RosterSort.EXP_LEVEL -> members.sortedWith(compareByDescending<ClanMember> { it.expLevel }.thenBy { it.clanRank })
    RosterSort.ROLE -> members.sortedWith(compareBy<ClanMember> { roleOrder(it.role) }.thenBy { it.clanRank })
}

object ClanViews {
    fun profile(cache: OnlineCache): PlayerProfile? =
        cache.doc(OnlineCache.PLAYER)?.let { runCatching { ApiJson.decodeFromString(PlayerProfile.serializer(), it) }.getOrNull() }

    fun clan(cache: OnlineCache): ClanDetail? =
        cache.doc(OnlineCache.CLAN)?.let { runCatching { ApiJson.decodeFromString(ClanDetail.serializer(), it) }.getOrNull() }

    fun warLog(cache: OnlineCache): List<WarLogEntry> =
        cache.doc(OnlineCache.WAR_LOG)
            ?.let { runCatching { ApiJson.decodeFromString(WarLogResponse.serializer(), it) }.getOrNull()?.items }
            .orEmpty()

    fun warLogPrivate(cache: OnlineCache): Boolean =
        cache.doc(OnlineCache.WAR_LOG_PRIVATE) == "1"

    fun raidSeasons(cache: OnlineCache): List<RaidSeason> =
        cache.doc(OnlineCache.RAID_SEASONS)
            ?.let { runCatching { ApiJson.decodeFromString(RaidSeasonsResponse.serializer(), it) }.getOrNull()?.items }
            .orEmpty()

    fun goldPass(cache: OnlineCache): GoldPassSeason? =
        cache.doc(OnlineCache.GOLD_PASS)?.let { runCatching { ApiJson.decodeFromString(GoldPassSeason.serializer(), it) }.getOrNull() }
}

/**
 * Fetches optional Clan profile, War Log, Raid Weekend, and official Gold Pass season dates
 * inside the existing [OnlineSync.refresh] pipeline.
 */
object ClanStep : OnlineSync.OnlineStep {
    override suspend fun run(api: CocApi, tag: String, player: PlayerSummary, cache: OnlineCache, now: Long): OnlineSync.StepResult {
        var next = cache
        val notes = mutableListOf<String>()

        when (val gp = api.get(CocPaths.goldPass())) {
            is ApiResponse.Ok -> next = next.with(OnlineCache.GOLD_PASS, gp.json, now)
            is ApiResponse.Error -> notes += "gp ${gp.reason.short}"
        }

        val clanTag = player.clan?.tag?.takeIf { it.isNotBlank() }
        if (clanTag == null) {
            next = next.copy(
                docs = next.docs - OnlineCache.CLAN - OnlineCache.WAR_LOG - OnlineCache.WAR_LOG_PRIVATE - OnlineCache.RAID_SEASONS,
            )
            return OnlineSync.StepResult(next, note = "no clan")
        }

        when (val c = api.get(CocPaths.clan(clanTag))) {
            is ApiResponse.Ok -> {
                next = next.with(OnlineCache.CLAN, c.json, now)
                notes += "clan ok"
            }
            is ApiResponse.Error -> notes += "clan ${c.reason.short}"
        }

        when (val wl = api.get(CocPaths.warLog(clanTag))) {
            is ApiResponse.Ok -> {
                next = next.with(OnlineCache.WAR_LOG, wl.json, now).with(OnlineCache.WAR_LOG_PRIVATE, "0", now)
                notes += "warlog ok"
            }
            is ApiResponse.Error -> {
                if (wl.reason == ApiError.PRIVATE) {
                    next = next.with(OnlineCache.WAR_LOG_PRIVATE, "1", now)
                }
                notes += "warlog ${wl.reason.short}"
            }
        }

        when (val rs = api.get(CocPaths.raidSeasons(clanTag))) {
            is ApiResponse.Ok -> {
                next = next.with(OnlineCache.RAID_SEASONS, rs.json, now)
                notes += "raids ok"
            }
            is ApiResponse.Error -> notes += "raids ${rs.reason.short}"
        }

        return OnlineSync.StepResult(next, note = notes.joinToString(", "))
    }
}
