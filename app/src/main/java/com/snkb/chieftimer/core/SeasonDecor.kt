package com.snkb.chieftimer.core

import java.time.LocalDate
import java.time.MonthDay

/** Small header decorations, each with its own device-local date window. */
enum class Decor(val label: String) {
    SANTA_HAT("Winter cap"),
    DIYA("Lamp"),
    LANTERN("Lantern"),
    PARTY_HAT("Party cap"),
    WITCH_HAT("Autumn hat"),
}

object SeasonDecor {
    private val diwaliDates: Map<Int, MonthDay> = mapOf(
        2025 to MonthDay.of(10, 20),
        2026 to MonthDay.of(11, 8),
        2027 to MonthDay.of(10, 29),
        2028 to MonthDay.of(10, 17),
        2029 to MonthDay.of(11, 5),
        2030 to MonthDay.of(10, 26),
        2031 to MonthDay.of(11, 14),
        2032 to MonthDay.of(11, 2),
        2033 to MonthDay.of(10, 22),
        2034 to MonthDay.of(11, 10),
        2035 to MonthDay.of(10, 30),
    )

    private val lunarNewYearDates: Map<Int, MonthDay> = mapOf(
        2025 to MonthDay.of(1, 29),
        2026 to MonthDay.of(2, 17),
        2027 to MonthDay.of(2, 6),
        2028 to MonthDay.of(1, 26),
        2029 to MonthDay.of(2, 13),
        2030 to MonthDay.of(2, 3),
        2031 to MonthDay.of(1, 23),
        2032 to MonthDay.of(2, 11),
        2033 to MonthDay.of(1, 31),
        2034 to MonthDay.of(2, 19),
        2035 to MonthDay.of(2, 8),
    )

    private fun inRange(date: LocalDate, from: MonthDay, to: MonthDay): Boolean {
        val md = MonthDay.from(date)
        return if (from <= to) md in from..to else md >= from || md <= to
    }

    private fun around(date: LocalDate, anchor: MonthDay?, before: Long, after: Long): Boolean {
        val md = anchor ?: return false
        val target = md.atYear(date.year)
        return !date.isBefore(target.minusDays(before)) && !date.isAfter(target.plusDays(after))
    }

    fun forDate(date: LocalDate): Decor? = when {
        inRange(date, MonthDay.of(12, 20), MonthDay.of(12, 26)) -> Decor.SANTA_HAT
        around(date, diwaliDates[date.year], before = 1, after = 2) -> Decor.DIYA
        around(date, lunarNewYearDates[date.year], before = 1, after = 4) -> Decor.LANTERN
        inRange(date, MonthDay.of(12, 31), MonthDay.of(1, 2)) -> Decor.PARTY_HAT
        inRange(date, MonthDay.of(10, 24), MonthDay.of(11, 1)) -> Decor.WITCH_HAT
        else -> null
    }
}
