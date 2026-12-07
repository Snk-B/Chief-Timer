package com.snkb.chieftimer.online

import java.time.Instant
import kotlinx.serialization.Serializable

@Serializable
data class IconUrls(val tiny: String? = null, val small: String? = null, val medium: String? = null, val large: String? = null) {
    val best: String? get() = large ?: medium ?: small ?: tiny
}

@Serializable
data class LeagueTier(val id: Int = 0, val name: String = "", val iconUrls: IconUrls? = null)

@Serializable
data class RankedPlayer(
    val tag: String = "",
    val name: String = "",
    val townHallLevel: Int = 0,
    val leagueTier: LeagueTier? = null,
    val currentLeagueGroupTag: String? = null,
    val currentLeagueSeasonId: Long? = null,
)

@Serializable
data class GroupMember(
    val playerTag: String = "",
    val playerName: String = "",
    val leagueTrophies: Int = 0,
    val attackWinCount: Int = 0,
    val attackLoseCount: Int = 0,
    val defenseWinCount: Int = 0,
    val defenseLoseCount: Int = 0,
) {
    val attacks: Int get() = attackWinCount + attackLoseCount
    val defenses: Int get() = defenseWinCount + defenseLoseCount
}

@Serializable
data class RankedBattle(
    val opponentPlayerTag: String = "",
    val opponentName: String = "",
    val stars: Int = 0,
    val destructionPercentage: Int = 0,
    val trophies: Int = 0,
    val creationTime: String = "",
) {
    val id: String get() = "$opponentPlayerTag@$creationTime"
    val at: Long get() = runCatching { Instant.parse(creationTime).epochSecond }.getOrDefault(0L)
}

@Serializable
data class LeagueGroup(
    val members: List<GroupMember> = emptyList(),
    val attackLogs: List<RankedBattle> = emptyList(),
    val defenseLogs: List<RankedBattle> = emptyList(),
)

@Serializable
data class RankedLog(
    val seasonId: Long = 0,
    val groupTag: String = "",
    val attacks: Map<String, RankedBattle> = emptyMap(),
    val defenses: Map<String, RankedBattle> = emptyMap(),
) {
    fun merge(seasonId: Long, groupTag: String, group: LeagueGroup): RankedLog {
        val base = if (seasonId == this.seasonId && groupTag == this.groupTag) this else RankedLog(seasonId, groupTag)
        return base.copy(
            attacks = base.attacks + group.attackLogs.associateBy { it.id },
            defenses = base.defenses + group.defenseLogs.associateBy { it.id },
        )
    }

    fun encode(): String = ApiJson.encodeToString(serializer(), this)

    companion object {
        fun decode(json: String?): RankedLog? =
            json?.let { runCatching { ApiJson.decodeFromString(serializer(), it) }.getOrNull() }
    }
}

@Serializable
data class TieBreak(
    val tag: String = "",
    val trophies: Int = 0,
    val attackAvg: Double? = null,
    val defenseAvg: Double? = null,
    val attacksComplete: Boolean = false,
    val defensesComplete: Boolean = false,
) {
    fun above(other: TieBreak): Boolean? {
        val attack = compare(attackAvg, other.attackAvg, attacksComplete && other.attacksComplete) ?: return null
        if (attack != 0) return attack > 0
        val defense = compare(other.defenseAvg, defenseAvg, defensesComplete && other.defensesComplete) ?: return null
        if (defense != 0) return defense > 0
        return null
    }

    companion object {
        private const val EPS = 1e-9

        private fun compare(x: Double?, y: Double?, complete: Boolean): Int? = when {
            x == null && y == null -> 0
            x == null || y == null || !complete -> null
            kotlin.math.abs(x - y) < EPS -> 0
            x > y -> 1
            else -> -1
        }

        fun of(member: GroupMember, group: LeagueGroup): TieBreak = TieBreak(
            tag = member.playerTag,
            trophies = member.leagueTrophies,
            attackAvg = group.attackLogs.takeIf { it.isNotEmpty() }?.map { it.destructionPercentage }?.average(),
            defenseAvg = group.defenseLogs.takeIf { it.isNotEmpty() }?.map { it.destructionPercentage }?.average(),
            attacksComplete = group.attackLogs.size >= member.attacks,
            defensesComplete = group.defenseLogs.size >= member.defenses,
        )
    }
}

@Serializable
data class RankedTies(val seasonId: Long = 0, val groupTag: String = "", val players: List<TieBreak> = emptyList()) {
    fun encode(): String = ApiJson.encodeToString(serializer(), this)

    companion object {
        const val MAX_LOOKUPS = 5
        fun decode(json: String?): RankedTies? =
            json?.let { runCatching { ApiJson.decodeFromString(serializer(), it) }.getOrNull() }
    }
}

data class RankedLine(val attack: Boolean, val opponent: String, val stars: Int, val trophies: Int, val at: Long)

data class RankedView(
    val name: String,
    val stats: Stats?,
    val message: String?,
    val footer: String,
    val hasKey: Boolean,
) {
    data class Stats(
        val tierId: Int,
        val tierName: String,
        val tierIconUrl: String?,
        val rank: Int,
        val groupSize: Int,
        val trophies: Int,
        val attackTrophies: Int,
        val defenseTrophies: Int,
        val attacks: Int,
        val defenses: Int,
        val attacksPartial: Boolean,
        val defensesPartial: Boolean,
        val defenseStars: List<Int>,
        val last: List<RankedLine>,
        val zone: RankedZone? = null,
        val endsAt: Long = 0,
        val secondsLeft: Long = 0,
        val tiedWith: Int = 0,
    ) {
        val worstRank: Int get() = rank + tiedWith
        val weekLeftText: String
            get() = when {
                endsAt <= 0 -> ""
                secondsLeft <= 0 -> "Week over"
                else -> "${WarView.left(secondsLeft)} left"
            }

        val weekEndsText: String
            get() = when {
                endsAt <= 0 -> ""
                secondsLeft <= 0 -> "week over"
                else -> "ends in ${WarView.left(secondsLeft)}"
            }

        fun nextEdge(now: Long): Long? {
            if (endsAt <= 0 || now >= endsAt) return null
            val left = endsAt - now
            val step = if (left >= 86_400) 3600 else 60
            return now + (left % step) + 1
        }

        val rankText: String get() = if (tiedWith > 0) "#$rank–$worstRank" else "#$rank"
        val rankOfText: String get() = "$rankText / $groupSize"
        val attackText: String get() = (if (attacksPartial) "~" else "") + attackTrophies
        val defenseText: String get() = (if (defensesPartial) "~" else "") + signed(defenseTrophies)
        fun starsText(stars: Int): String = (if (defensesPartial) "~" else "") + defenseStars[stars]
    }

    companion object {
        const val LAST_BATTLES = 5
        const val NO_KEY = "Add your API key in Clash → War & Ranked"
        const val LOADING = "Loading ranked data…"
        const val NO_DATA = "No ranked data yet"
        const val NOT_RANKED = "Not in a Ranked group this week"
        const val WEEK_SEC = 7 * 86_400L

        fun weekEnd(seasonId: Long?): Long = if (seasonId != null && seasonId > 1_000_000_000L) seasonId + WEEK_SEC else 0

        fun signed(n: Int): String = if (n > 0) "+$n" else if (n < 0) "−${-n}" else "0"

        fun build(name: String, cache: OnlineCache, hasKey: Boolean, now: Long): RankedView {
            val footer = OnlineStatus.text(cache, now)
            if (!hasKey) return RankedView(name, null, NO_KEY, footer, false)
            val player = cache.doc(OnlineCache.PLAYER)?.let { runCatching { ApiJson.decodeFromString(RankedPlayer.serializer(), it) }.getOrNull() }
                ?: return RankedView(name, null, cache.error ?: if (cache.lastSuccessAt == 0L) LOADING else NO_DATA, footer, true)
            val group = cache.doc(OnlineCache.RANKED_GROUP)?.let { runCatching { ApiJson.decodeFromString(LeagueGroup.serializer(), it) }.getOrNull() }
            val me = group?.members?.firstOrNull { CocClient.normalizeTag(it.playerTag) == CocClient.normalizeTag(player.tag) }
            if (player.currentLeagueGroupTag == null || group == null || me == null) {
                val why = if (player.currentLeagueGroupTag == null) NOT_RANKED else cache.error ?: if (cache.lastSuccessAt == 0L) LOADING else NO_DATA
                return RankedView(name, null, why, footer, true)
            }
            val log = RankedLog.decode(cache.doc(OnlineCache.RANKED_LOG))
                ?.takeIf { it.seasonId == player.currentLeagueSeasonId && it.groupTag == player.currentLeagueGroupTag }
                ?: RankedLog().merge(player.currentLeagueSeasonId ?: 0, player.currentLeagueGroupTag, group)
            val attacks = log.attacks.values
            val defenses = log.defenses.values
            val stars = MutableList(4) { 0 }
            defenses.forEach { stars[it.stars.coerceIn(0, 3)]++ }
            val tier = player.leagueTier
            val last = (attacks.map { RankedLine(true, it.opponentName, it.stars, it.trophies, it.at) } +
                defenses.map { RankedLine(false, it.opponentName, it.stars, it.trophies, it.at) })
                .sortedByDescending { it.at }
                .take(LAST_BATTLES)
            val tierId = tier?.id ?: 0
            val level = group.members.filter { it.leagueTrophies == me.leagueTrophies && it.playerTag != me.playerTag }
                .takeIf { it.size < group.members.size - 1 }.orEmpty()
            val ties = RankedTies.decode(cache.doc(OnlineCache.RANKED_TIES))
                ?.takeIf { it.seasonId == player.currentLeagueSeasonId && it.groupTag == player.currentLeagueGroupTag }
                ?.players?.filter { it.trophies == me.leagueTrophies }?.associateBy { CocClient.normalizeTag(it.tag) }.orEmpty()
            val mine = ties[CocClient.normalizeTag(me.playerTag)]
            val verdicts = level.map { o -> mine?.let { m -> ties[CocClient.normalizeTag(o.playerTag)]?.above(m) } }
            val rank = 1 + group.members.count { it.leagueTrophies > me.leagueTrophies } + verdicts.count { it == true }
            val tiedWith = verdicts.count { it == null }
            val played = me.attacks + me.defenses > 0 || attacks.isNotEmpty() || defenses.isNotEmpty()
            val stats = Stats(
                tierId = tierId,
                tierName = tier?.name.orEmpty(),
                tierIconUrl = tier?.iconUrls?.best,
                rank = rank,
                groupSize = group.members.size,
                trophies = me.leagueTrophies,
                attackTrophies = attacks.sumOf { it.trophies },
                defenseTrophies = defenses.sumOf { it.trophies },
                attacks = maxOf(me.attacks, attacks.size),
                defenses = maxOf(me.defenses, defenses.size),
                attacksPartial = attacks.size < me.attacks,
                defensesPartial = defenses.size < me.defenses,
                defenseStars = stars,
                last = last,
                zone = if (played) RankedZones.zone(tierId, rank + tiedWith, group.members.size, player.townHallLevel) else null,
                endsAt = weekEnd(player.currentLeagueSeasonId),
                secondsLeft = (weekEnd(player.currentLeagueSeasonId) - now).coerceAtLeast(0),
                tiedWith = tiedWith,
            )
            return RankedView(name, stats, null, footer, true)
        }
    }
}

object RankedStep : OnlineSync.OnlineStep {
    override suspend fun run(api: CocApi, tag: String, player: PlayerSummary, cache: OnlineCache, now: Long): OnlineSync.StepResult {
        val ranked = cache.doc(OnlineCache.PLAYER)?.let { runCatching { ApiJson.decodeFromString(RankedPlayer.serializer(), it) }.getOrNull() }
        val groupTag = ranked?.currentLeagueGroupTag
        val season = ranked?.currentLeagueSeasonId
        if (groupTag == null || season == null) {
            val why = if (ranked == null) "player data unreadable" else "not in a ranked group"
            return OnlineSync.StepResult(cache.copy(docs = cache.docs - OnlineCache.RANKED_GROUP), note = why)
        }
        return when (val r = api.get(CocPaths.rankedGroup(groupTag, season, tag))) {
            is ApiResponse.Error -> OnlineSync.StepResult(cache, r.reason, "group ${r.reason.short}${r.httpCode?.let { " ($it)" } ?: ""}")
            is ApiResponse.Ok -> {
                val group = runCatching { ApiJson.decodeFromString(LeagueGroup.serializer(), r.json) }.getOrNull()
                    ?: return OnlineSync.StepResult(cache, ApiError.BAD_DATA, "group unreadable")
                val log = (RankedLog.decode(cache.doc(OnlineCache.RANKED_LOG)) ?: RankedLog()).merge(season, groupTag, group)
                var next = cache.with(OnlineCache.RANKED_GROUP, r.json, now).with(OnlineCache.RANKED_LOG, log.encode(), now)
                val ties = ties(api, groupTag, season, tag, group)
                next = if (ties == null) next.copy(docs = next.docs - OnlineCache.RANKED_TIES)
                else next.with(OnlineCache.RANKED_TIES, ties.encode(), now)
                val tieNote = ties?.let { ", tie with ${it.players.size - 1} looked up" }.orEmpty()
                OnlineSync.StepResult(next, note = "${group.members.size} players$tieNote")
            }
        }
    }

    private suspend fun ties(api: CocApi, groupTag: String, season: Long, tag: String, group: LeagueGroup): RankedTies? {
        val me = group.members.firstOrNull { CocClient.normalizeTag(it.playerTag) == CocClient.normalizeTag(tag) } ?: return null
        val level = group.members.filter { it.leagueTrophies == me.leagueTrophies && it !== me }
        if (level.isEmpty() || level.size >= group.members.size - 1 || level.size > RankedTies.MAX_LOOKUPS) return null
        val players = mutableListOf(TieBreak.of(me, group))
        for (other in level) {
            val r = api.get(CocPaths.rankedGroup(groupTag, season, other.playerTag)) as? ApiResponse.Ok ?: continue
            val theirs = runCatching { ApiJson.decodeFromString(LeagueGroup.serializer(), r.json) }.getOrNull() ?: continue
            val now = theirs.members.firstOrNull { it.playerTag == other.playerTag } ?: continue
            players += TieBreak.of(now, theirs)
        }
        return RankedTies(season, groupTag, players)
    }
}
