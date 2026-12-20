package com.snkb.chieftimer.core

import com.snkb.chieftimer.online.WarView

/** Pure helper data for the scrollable clan war widget derived from [WarView.Stats]. */
data class WarWidgetInfo(
    val hasMe: Boolean,
    val myAllowed: Int,
    val myUsed: Int,
    val myLeft: Int,
    val myBestStars: Int,
    val myBestPercent: Int,
    val ourUsed: Int,
    val ourTotal: Int,
    val theirUsed: Int,
    val theirTotal: Int,
    val starShare: Float,
    val unused: List<String>,
    val myAttacks: List<WarView.AttackLine>,
    val others: List<WarView.AttackLine>,
)

object WarWidgetLogic {
    fun build(stats: WarView.Stats): WarWidgetInfo {
        val total = stats.clanAttacksTotal.coerceAtLeast(0)
        val sumStars = stats.us.stars + stats.them.stars
        val myOrders = stats.myAttacks.map { it.order to it.defender }.toSet()
        val best = stats.myAttacks.maxWithOrNull(compareBy({ it.stars }, { it.destruction }))
        val others = if (!stats.inLineup) stats.attacks else stats.attacks.filterNot { it.ours && (it.order to it.defender) in myOrders }
        return WarWidgetInfo(
            hasMe = stats.inLineup,
            myAllowed = stats.attacksPerMember,
            myUsed = stats.myAttacks.size.coerceAtMost(stats.attacksPerMember),
            myLeft = stats.myAttacksLeft,
            myBestStars = best?.stars ?: 0,
            myBestPercent = best?.destruction?.toInt() ?: 0,
            ourUsed = stats.us.attacksUsed,
            ourTotal = total,
            theirUsed = stats.them.attacksUsed,
            theirTotal = total,
            starShare = if (sumStars == 0) 0.5f else stats.us.stars.toFloat() / sumStars,
            unused = stats.unusedMembers,
            myAttacks = stats.myAttacks,
            others = others,
        )
    }

    /** "Alice, Bob, Cara +4" for a one-line list; empty when everyone has attacked. */
    fun unusedLine(names: List<String>, show: Int = 3): String {
        if (names.isEmpty()) return ""
        val shown = names.take(show).joinToString(", ")
        val more = names.size - show
        return if (more > 0) "$shown +$more" else shown
    }
}
