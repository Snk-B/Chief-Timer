package com.snkb.chieftimer.core

import kotlin.math.floor

/**
 * Exact Clash of Clans / Clash Ninja gem-to-finish piecewise linear formula.
 * Verified against live Clash Ninja values:
 * 5d 13h 18m (479,880s) -> 821, 3d 8h 7m (288,420s) -> 548, 1d 9h 28m (120,480s) -> 308.
 */
object GemCost {
    fun forSeconds(seconds: Long): Int {
        if (seconds <= 0L) return 0
        val s = seconds.toDouble()
        return when {
            seconds <= 60L -> 1
            seconds <= 3600L -> floor(1.0 + (s - 60.0) * 19.0 / 3540.0).toInt()
            seconds <= 86_400L -> floor(20.0 + (s - 3600.0) * 240.0 / 82_800.0).toInt()
            seconds <= 604_800L -> floor(260.0 + (s - 86_400.0) * 740.0 / 518_400.0).toInt()
            else -> floor(1000.0 + (s - 604_800.0) * 740.0 / 518_400.0).toInt()
        }
    }
}
