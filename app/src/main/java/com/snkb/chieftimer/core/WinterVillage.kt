package com.snkb.chieftimer.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The Winter Village seasonal window: 20 December 00:00:00 to 31 December 23:59:59.999, device-local.
 */
object WinterVillage {
    const val DEFAULT_ID = "winter_village"

    private const val MONTH = 12
    private const val FIRST_DAY = 20
    private const val LAST_DAY = 31

    fun inWindow(now: LocalDateTime): Boolean = now.monthValue == MONTH && now.dayOfMonth in FIRST_DAY..LAST_DAY

    fun inWindow(now: ZonedDateTime): Boolean = inWindow(now.toLocalDateTime())

    fun inWindowNow(zone: ZoneId = ZoneId.systemDefault()): Boolean = inWindow(ZonedDateTime.now(zone))

    fun isWinter(themeId: String?): Boolean = themeId != null && themeId.startsWith(DEFAULT_ID)

    fun closesAt(now: ZonedDateTime): ZonedDateTime? =
        if (inWindow(now)) LocalDate.of(now.year, MONTH, LAST_DAY).plusDays(1).atStartOfDay(now.zone) else null

    fun start(year: Int): LocalDate = LocalDate.of(year, MONTH, FIRST_DAY)
}
