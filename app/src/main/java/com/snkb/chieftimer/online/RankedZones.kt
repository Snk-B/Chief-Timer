package com.snkb.chieftimer.online

import kotlin.math.roundToInt

enum class RankedZone { PROMOTE, STAY, DEMOTE }

object RankedZones {
    const val TIER_BASE = 105_000_000

    private val PERCENT: Map<Int, Pair<Int, Int>> = buildMap {
        put(1, 50 to 0)
        for (l in 2..7) put(l, 50 to 5)
        put(8, 40 to 5)
        put(9, 40 to 10)
        put(10, 35 to 10)
        put(11, 40 to 15)
        put(12, 35 to 15)
        put(13, 30 to 15)
        put(14, 40 to 15)
        put(15, 35 to 15)
        put(16, 30 to 15)
        put(17, 40 to 15)
        put(18, 35 to 15)
        put(19, 30 to 15)
        put(20, 35 to 20)
        put(21, 30 to 20)
        put(22, 30 to 20)
        put(23, 35 to 20)
        put(24, 30 to 20)
        put(25, 25 to 20)
        put(26, 35 to 20)
        put(27, 30 to 20)
        put(28, 25 to 20)
        for (l in 29..32) put(l, 20 to 20)
        put(33, 15 to 15)
        put(34, 5 to 15)
        put(35, 3 to 15)
    }

    private val FLOOR = mapOf(
        7 to 1, 8 to 2, 9 to 3, 10 to 4, 11 to 6, 12 to 8,
        13 to 11, 14 to 14, 15 to 17, 16 to 20, 17 to 23, 18 to 26,
    )

    fun floor(townHall: Int): Int = when {
        townHall <= 0 -> 0
        townHall < 7 -> 0
        townHall > 18 -> FLOOR.getValue(18)
        else -> FLOOR.getValue(townHall)
    }

    fun percents(tierId: Int): Pair<Int, Int>? = PERCENT[tierId - TIER_BASE]

    fun counts(tierId: Int, groupSize: Int): Pair<Int, Int>? {
        val (up, down) = percents(tierId) ?: return null
        if (groupSize <= 0) return null
        return (groupSize * up / 100.0).roundToInt() to (groupSize * down / 100.0).roundToInt()
    }

    fun zone(tierId: Int, rank: Int, groupSize: Int, townHall: Int = 0): RankedZone? {
        val (up, down) = counts(tierId, groupSize) ?: return null
        val atFloor = tierId - TIER_BASE <= floor(townHall)
        return when {
            rank <= up -> RankedZone.PROMOTE
            down > 0 && rank > groupSize - down && !atFloor -> RankedZone.DEMOTE
            else -> RankedZone.STAY
        }
    }
}
