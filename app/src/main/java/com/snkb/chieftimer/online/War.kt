package com.snkb.chieftimer.online

import com.snkb.chieftimer.core.FinishNotice
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.Serializable

@Serializable
data class WarAttack(
    val attackerTag: String = "",
    val defenderTag: String = "",
    val stars: Int = 0,
    val destructionPercentage: Double = 0.0,
    val order: Int = 0,
)

@Serializable
data class WarMember(val tag: String = "", val name: String = "", val mapPosition: Int = 0, val attacks: List<WarAttack> = emptyList())

@Serializable
data class WarClan(
    val tag: String = "",
    val name: String = "",
    val stars: Int = 0,
    val destructionPercentage: Double = 0.0,
    val attacks: Int = 0,
    val members: List<WarMember> = emptyList(),
)

@Serializable
data class War(
    val state: String = "",
    val teamSize: Int = 0,
    val attacksPerMember: Int? = null,
    val preparationStartTime: String? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val clan: WarClan = WarClan(),
    val opponent: WarClan = WarClan(),
) {
    val active: Boolean get() = state == PREPARATION || state == IN_WAR || state == ENDED

    fun has(clanTag: String): Boolean = same(clan.tag, clanTag) || same(opponent.tag, clanTag)

    companion object {
        const val NOT_IN_WAR = "notInWar"
        const val PREPARATION = "preparation"
        const val IN_WAR = "inWar"
        const val ENDED = "warEnded"

        fun decode(json: String?): War? = json?.let { runCatching { ApiJson.decodeFromString(serializer(), it) }.getOrNull() }
    }
}

@Serializable
data class CwlRound(val warTags: List<String> = emptyList())

@Serializable
data class CwlGroup(val state: String = "", val season: String = "", val rounds: List<CwlRound> = emptyList()) {
    companion object {
        fun decode(json: String?): CwlGroup? = json?.let { runCatching { ApiJson.decodeFromString(serializer(), it) }.getOrNull() }
    }
}

@Serializable
data class CwlIndex(val season: String = "", val ours: Map<Int, String> = emptyMap(), val others: List<String> = emptyList()) {
    fun encode(): String = ApiJson.encodeToString(serializer(), this)

    companion object {
        fun decode(json: String?): CwlIndex? = json?.let { runCatching { ApiJson.decodeFromString(serializer(), it) }.getOrNull() }
    }
}

private fun same(a: String, b: String) = a.isNotEmpty() && b.isNotEmpty() && CocClient.normalizeTag(a) == CocClient.normalizeTag(b)

private val API_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss.SSSX", Locale.ROOT)

fun parseApiTime(s: String?): Long? = s?.let { runCatching { OffsetDateTime.parse(it, API_TIME).toEpochSecond() }.getOrNull() }

data class WarView(
    val name: String,
    val stats: Stats?,
    val message: String?,
    val footer: String,
    val hasKey: Boolean,
) {
    enum class Phase { PREPARATION, IN_WAR, ENDED }
    enum class Outcome(val text: String) { WIN("Victory"), LOSE("Defeat"), TIE("Draw") }

    data class Side(val name: String, val stars: Int, val destruction: Double, val attacksUsed: Int) {
        val destructionText: String get() = pct(destruction)
    }

    data class AttackLine(val ours: Boolean, val attacker: String, val defender: String, val stars: Int, val destruction: Double, val order: Int) {
        val destructionText: String get() = "${destruction.toInt()}%"
    }

    data class Stats(
        val warId: String,
        val cwl: Boolean,
        val day: Int,
        val days: Int,
        val phase: Phase,
        val startAt: Long,
        val endAt: Long,
        val outcome: Outcome?,
        val us: Side,
        val them: Side,
        val teamSize: Int,
        val attacksPerMember: Int,
        val inLineup: Boolean,
        val myAttacks: List<AttackLine>,
        val seasonStars: Int?,
        val seasonMax: Int? = null,
        val attacks: List<AttackLine>,
        val unusedMembers: List<String> = emptyList(),
    ) {
        val myAttacksLeft: Int get() = if (inLineup && phase != Phase.ENDED) (attacksPerMember - myAttacks.size).coerceAtLeast(0) else 0
        val clanAttacksLeft: Int get() = if (phase == Phase.ENDED) 0 else (teamSize * attacksPerMember - us.attacksUsed).coerceAtLeast(0)
        val scoreText: String get() = "${us.stars} : ${them.stars}"
        val leading: Boolean get() = us.stars > them.stars || (us.stars == them.stars && us.destruction > them.destruction)
        val titleText: String get() = if (cwl) "CWL · Day $day/$days" else "War"
        val clanAttacksTotal: Int get() = teamSize * attacksPerMember
        val myAttacksText: String get() = if (inLineup) "Attacks ${myAttacks.size}/$attacksPerMember" else "Not in war"
        val clanAttacksText: String get() = "Clan attacks ${us.attacksUsed}/$clanAttacksTotal"
        val clanDefensesText: String get() = "Clan defenses ${them.attacksUsed}/$clanAttacksTotal"
        val seasonText: String get() = "Season ${seasonStars ?: 0}/${seasonMax ?: 0}"

        fun secondsLeft(now: Long): Long = when (phase) {
            Phase.PREPARATION -> startAt - now
            Phase.IN_WAR -> endAt - now
            Phase.ENDED -> 0
        }.coerceAtLeast(0)

        fun stateText(now: Long): String = when (phase) {
            Phase.PREPARATION -> "Preparation · ${left(secondsLeft(now))}"
            Phase.IN_WAR -> "In war · ${left(secondsLeft(now))} left"
            Phase.ENDED -> "Ended · ${outcome?.text.orEmpty()}"
        }

        fun shortState(now: Long): String = when (phase) {
            Phase.PREPARATION -> "Prep ${left(secondsLeft(now))}"
            Phase.IN_WAR -> "${left(secondsLeft(now))} left"
            Phase.ENDED -> outcome?.text.orEmpty()
        }

        fun nextEdge(now: Long): Long? {
            if (phase == Phase.ENDED) return null
            val r = secondsLeft(now)
            return now + (r % 60) + 1
        }
    }

    companion object {
        const val NO_KEY = "Add your API key in Clash → War & Ranked"
        const val LOADING = "Loading war data…"
        const val NO_DATA = "No war data yet"
        const val NOT_IN_CLAN = "Not in a clan"
        const val PRIVATE = "War log is private"
        const val NOT_IN_WAR = "Not in war"

        fun left(sec: Long): String {
            val s = sec.coerceAtLeast(0)
            return when {
                s >= 86_400 -> "${s / 86_400}d" + ((s % 86_400) / 3600).let { if (it > 0) " ${it}h" else "" }
                s >= 3600 -> "${s / 3600}h" + ((s % 3600) / 60).let { if (it > 0) " ${it}m" else "" }
                else -> "${maxOf(1, (s + 59) / 60)}m"
            }
        }

        fun pct(d: Double): String = String.format(Locale.ROOT, "%.1f%%", d)

        fun build(name: String, cache: OnlineCache, hasKey: Boolean, now: Long): WarView {
            val footer = OnlineStatus.text(cache, now)
            if (!hasKey) return WarView(name, null, NO_KEY, footer, false)
            val player = cache.player ?: return WarView(name, null, cache.error ?: if (cache.lastSuccessAt == 0L) LOADING else NO_DATA, footer, true)
            val clanTag = player.clan?.tag ?: return WarView(name, null, NOT_IN_CLAN, footer, true)
            if (cache.doc(OnlineCache.WAR_PRIVATE) != null) return WarView(name, null, PRIVATE, footer, true)
            val regular = War.decode(cache.doc(OnlineCache.WAR))
            if (regular != null && regular.active && regular.has(clanTag)) {
                val id = listOf(regular.clan.tag, regular.opponent.tag, regular.preparationStartTime.orEmpty()).joinToString("|")
                return WarView(name, stats(regular, id, clanTag, player.tag, false, 0, 0, null, now), null, footer, true)
            }
            cwl(cache, clanTag, player.tag, now)?.let { return WarView(name, it, null, footer, true) }
            val why = if (regular == null) cache.error ?: if (cache.lastSuccessAt == 0L) LOADING else NO_DATA else NOT_IN_WAR
            return WarView(name, null, why, footer, true)
        }

        private fun cwl(cache: OnlineCache, clanTag: String, me: String, now: Long): Stats? {
            val group = CwlGroup.decode(cache.doc(OnlineCache.LEAGUE_GROUP)) ?: return null
            val index = CwlIndex.decode(cache.doc(OnlineCache.CWL_INDEX))?.takeIf { it.season == group.season } ?: return null
            val wars = index.ours.toSortedMap().mapNotNull { (round, tag) ->
                War.decode(cache.doc(OnlineCache.cwlWar(tag)))?.takeIf { it.has(clanTag) }?.let { Triple(round, tag, it) }
            }
            if (wars.isEmpty()) return null
            val seasonStars = wars.sumOf { (_, _, w) -> ourSide(w, clanTag).members.firstOrNull { same(it.tag, me) }?.attacks?.sumOf { it.stars } ?: 0 }
            val phases = wars.map { phase(it.third, now) }
            val seasonMax = wars.withIndex().sumOf { (i, w) ->
                val inIt = ourSide(w.third, clanTag).members.any { same(it.tag, me) }
                if (inIt && phases[i] != Phase.PREPARATION) 3 * (w.third.attacksPerMember ?: 1) else 0
            }
            val pick = phases.indexOf(Phase.IN_WAR).takeIf { it >= 0 }
                ?: phases.indexOf(Phase.PREPARATION).takeIf { it >= 0 }
                ?: wars.lastIndex
            val (round, tag, war) = wars[pick]
            return stats(war, tag, clanTag, me, true, round + 1, group.rounds.size, seasonStars, now).copy(seasonMax = seasonMax)
        }

        private fun ourSide(w: War, clanTag: String) = if (same(w.clan.tag, clanTag)) w.clan else w.opponent

        private fun phase(w: War, now: Long): Phase {
            val start = parseApiTime(w.startTime)
            val end = parseApiTime(w.endTime)
            return when {
                w.state == War.ENDED -> Phase.ENDED
                end != null && now >= end -> Phase.ENDED
                w.state == War.IN_WAR -> Phase.IN_WAR
                start != null && now >= start -> Phase.IN_WAR
                else -> Phase.PREPARATION
            }
        }

        private fun stats(
            w: War, id: String, clanTag: String, me: String, cwl: Boolean, day: Int, days: Int, seasonStars: Int?, now: Long,
        ): Stats {
            val us = ourSide(w, clanTag)
            val them = if (us === w.clan) w.opponent else w.clan
            val names = (us.members + them.members).associate { CocClient.normalizeTag(it.tag) to it.name }
            fun nameOf(tag: String) = names[CocClient.normalizeTag(tag)] ?: tag
            fun lines(side: WarClan, ours: Boolean) = side.members.flatMap { m ->
                m.attacks.map { AttackLine(ours, nameOf(it.attackerTag), nameOf(it.defenderTag), it.stars, it.destructionPercentage, it.order) }
            }
            val attacks = (lines(us, true) + lines(them, false)).sortedByDescending { it.order }
            val mine = us.members.firstOrNull { same(it.tag, me) }
            val phase = phase(w, now)
            val outcome = if (phase != Phase.ENDED) null else when {
                us.stars != them.stars -> if (us.stars > them.stars) Outcome.WIN else Outcome.LOSE
                us.destructionPercentage != them.destructionPercentage ->
                    if (us.destructionPercentage > them.destructionPercentage) Outcome.WIN else Outcome.LOSE
                else -> Outcome.TIE
            }
            return Stats(
                warId = id,
                cwl = cwl,
                day = day,
                days = days,
                phase = phase,
                startAt = parseApiTime(w.startTime) ?: 0,
                endAt = parseApiTime(w.endTime) ?: 0,
                outcome = outcome,
                us = Side(us.name, us.stars, us.destructionPercentage, us.attacks),
                them = Side(them.name, them.stars, them.destructionPercentage, them.attacks),
                teamSize = w.teamSize,
                attacksPerMember = w.attacksPerMember ?: 1,
                inLineup = mine != null,
                myAttacks = mine?.attacks.orEmpty().sortedBy { it.order }
                    .map { AttackLine(true, mine!!.name, nameOf(it.defenderTag), it.stars, it.destructionPercentage, it.order) },
                seasonStars = seasonStars,
                attacks = attacks,
                unusedMembers = if (phase == Phase.IN_WAR) {
                    val allowed = w.attacksPerMember ?: 1
                    us.members
                        .filter { it.attacks.size < allowed && it.name.isNotBlank() }
                        .sortedBy { it.mapPosition }
                        .map { it.name }
                } else emptyList(),
            )
        }
    }
}

object WarStep : OnlineSync.OnlineStep {
    override suspend fun run(api: CocApi, tag: String, player: PlayerSummary, cache: OnlineCache, now: Long): OnlineSync.StepResult {
        val clanTag = player.clan?.tag ?: return OnlineSync.StepResult(withoutWar(cache, keepRegular = false))
        val war = when (val r = api.get(CocPaths.currentWar(clanTag))) {
            is ApiResponse.Error -> {
                if (r.reason != ApiError.PRIVATE) return OnlineSync.StepResult(cache, r.reason, "currentwar ${r.reason.short}${r.httpCode?.let { " ($it)" } ?: ""}")
                return OnlineSync.StepResult(withoutWar(cache, keepRegular = false).with(OnlineCache.WAR_PRIVATE, "true", now), r.reason, "war log private")
            }
            is ApiResponse.Ok -> {
                val w = War.decode(r.json) ?: return OnlineSync.StepResult(cache, ApiError.BAD_DATA, "currentwar unreadable")
                Pair(w, r.json)
            }
        }
        var c = cache.copy(docs = cache.docs - OnlineCache.WAR_PRIVATE).with(OnlineCache.WAR, war.second, now)
        if (war.first.state != War.NOT_IN_WAR) return OnlineSync.StepResult(withoutWar(c, keepRegular = true), note = war.first.state)

        val group = when (val r = api.get(CocPaths.leagueGroup(clanTag))) {
            is ApiResponse.Error ->
                return if (r.reason == ApiError.NOT_FOUND) OnlineSync.StepResult(withoutWar(c, keepRegular = true), note = "not in war, no CWL")
                else OnlineSync.StepResult(c, r.reason, "CWL group ${r.reason.short}${r.httpCode?.let { " ($it)" } ?: ""}")
            is ApiResponse.Ok -> CwlGroup.decode(r.json)?.let { it to r.json } ?: return OnlineSync.StepResult(c, ApiError.BAD_DATA, "CWL group unreadable")
        }
        val saved = CwlIndex.decode(c.doc(OnlineCache.CWL_INDEX))?.takeIf { it.season == group.first.season }
        if (saved == null) c = withoutWar(c, keepRegular = true)
        var index: CwlIndex = saved ?: CwlIndex(group.first.season)
        c = c.with(OnlineCache.LEAGUE_GROUP, group.second, now)
        var error: ApiError? = null
        rounds@ for ((round, r) in group.first.rounds.withIndex()) {
            val tags = r.warTags.filter { it != "#0" && it.isNotBlank() }
            if (tags.isEmpty()) continue
            val known = index.ours[round]
            if (known != null) {
                if (War.decode(c.doc(OnlineCache.cwlWar(known)))?.state == War.ENDED) continue
                when (val w = api.get(CocPaths.cwlWar(known))) {
                    is ApiResponse.Ok -> c = c.with(OnlineCache.cwlWar(known), w.json, now)
                    is ApiResponse.Error -> { error = error ?: w.reason; break@rounds }
                }
                continue
            }
            for (t in tags) {
                if (t in index.others) continue
                when (val w = api.get(CocPaths.cwlWar(t))) {
                    is ApiResponse.Error -> { error = error ?: w.reason; break@rounds }
                    is ApiResponse.Ok -> {
                        val parsed = War.decode(w.json)
                        if (parsed != null && parsed.has(clanTag)) {
                            index = index.copy(ours = index.ours + (round to t))
                            c = c.with(OnlineCache.cwlWar(t), w.json, now)
                            break
                        }
                        index = index.copy(others = index.others + t)
                    }
                }
            }
        }
        c = c.with(OnlineCache.CWL_INDEX, index.encode(), now)
        return OnlineSync.StepResult(c, error, "CWL ${index.ours.size} rounds")
    }

    private fun withoutWar(cache: OnlineCache, keepRegular: Boolean): OnlineCache = cache.copy(
        docs = cache.docs.filterKeys {
            !(it == OnlineCache.LEAGUE_GROUP || it == OnlineCache.CWL_INDEX || it.startsWith(OnlineCache.CWL_WAR_PREFIX) ||
                (!keepRegular && (it == OnlineCache.WAR || it == OnlineCache.WAR_PRIVATE)))
        },
    )
}

object WarNotices {
    const val WAR_KEY_PREFIX = "war:"
    const val WARN_SEC = 2 * 3600L
    const val FRESH_SEC = 15 * 60L
    const val WAIT_SEC = 20 * 60L
    private const val KEEP = 20

    data class Result(val notices: List<FinishNotice>, val store: OnlineStore, val refresh: Boolean)

    fun check(store: OnlineStore, names: Map<String, String>, now: Long): Result {
        var out = store
        val notices = mutableListOf<FinishNotice>()
        var refresh = false
        for ((tag, name) in names) {
            val cache = store.of(tag)
            val s = WarView.build(name, cache, true, now).stats ?: continue
            if (s.phase != WarView.Phase.IN_WAR || s.myAttacksLeft == 0 || s.warId in cache.warNotified) continue
            val from = s.endAt - WARN_SEC
            if (now < from || now >= s.endAt) continue
            if (now - cache.lastSuccessAt > FRESH_SEC && now - from < WAIT_SEC) { refresh = true; continue }
            val n = s.myAttacksLeft
            val text = "${s.us.name} vs ${s.them.name}" + (if (s.cwl) " · CWL day ${s.day}/${s.days}" else "") +
                (if (names.size > 1) " · $name" else "")
            notices += FinishNotice(
                "$WAR_KEY_PREFIX$tag:${s.warId}",
                "War ends in ${WarView.left(s.endAt - now)}, $n attack${if (n == 1) "" else "s"} left",
                text,
            )
            out = out.copy(byTag = out.byTag + (tag to cache.copy(warNotified = (cache.warNotified + s.warId).takeLast(KEEP))))
        }
        return Result(notices, out, refresh)
    }

    fun alarmAt(store: OnlineStore, tags: Collection<String>, now: Long): Long? = tags.mapNotNull { tag ->
        val cache = store.of(tag)
        val s = WarView.build("", cache, true, now).stats ?: return@mapNotNull null
        if (s.phase == WarView.Phase.ENDED || !s.inLineup || s.myAttacksLeft == 0 || s.warId in cache.warNotified) return@mapNotNull null
        val from = s.endAt - WARN_SEC
        when {
            now < from -> from
            now < from + WAIT_SEC -> from + WAIT_SEC
            else -> null
        }
    }.minOrNull()
}
