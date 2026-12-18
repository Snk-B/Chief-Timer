package com.snkb.chieftimer.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Formats durations using Clash Ninja's 30-day month convention (`1mo = 30d`, `1y = 365d` when `useYears = true`).
 * Keeps output deterministic across locales while accepting localized short unit labels.
 */
object DurationFormat {
    private const val MINUTE_SEC = 60L
    private const val HOUR_SEC = 3600L
    private const val DAY_SEC = 86_400L
    private const val MONTH_SEC = 30L * DAY_SEC
    private const val YEAR_SEC = 365L * DAY_SEC

    data class Units(
        val year: String = "y",
        val month: String = "mo",
        val day: String = "d",
        val hour: String = "h",
        val minute: String = "m",
    )

    val EN = Units()
    val PT = Units(year = "a", month = "m", day = "d", hour = "h", minute = "min")

    /**
     * Stats-style format (months/days/hours, or days/hours/minutes when under 1 month):
     * e.g. `56mo 12d 20h`, `15d 18h 24m`, `2d 9h`.
     */
    fun formatStats(seconds: Long, units: Units = EN): String {
        val s = seconds.coerceAtLeast(0L)
        if (s == 0L) return "0${units.hour}"
        val months = s / MONTH_SEC
        val remAfterMo = s % MONTH_SEC
        val days = remAfterMo / DAY_SEC
        val remAfterDay = remAfterMo % DAY_SEC
        val hours = remAfterDay / HOUR_SEC
        val mins = (remAfterDay % HOUR_SEC) / MINUTE_SEC

        val parts = ArrayList<String>(3)
        if (months > 0) parts += "$months${units.month}"
        if (days > 0) parts += "$days${units.day}"
        if (hours > 0 && parts.size < 3) parts += "$hours${units.hour}"
        if (months == 0L && mins > 0 && parts.size < 3) parts += "$mins${units.minute}"
        if (parts.isEmpty()) return if (mins > 0) "$mins${units.minute}" else "0${units.hour}"
        return parts.joinToString(" ")
    }

    /**
     * Compact category/item format (uses years when >= 365d):
     * e.g. `1y 2mo 26d`, `4mo 21d 8h`, `2d 9h`, `45m`.
     */
    fun formatCompact(seconds: Long, units: Units = EN): String {
        val s = seconds.coerceAtLeast(0L)
        if (s == 0L) return "0${units.hour}"
        val years = s / YEAR_SEC
        val remAfterYr = s % YEAR_SEC
        val months = remAfterYr / MONTH_SEC
        val remAfterMo = remAfterYr % MONTH_SEC
        val days = remAfterMo / DAY_SEC
        val remAfterDay = remAfterMo % DAY_SEC
        val hours = remAfterDay / HOUR_SEC
        val mins = (remAfterDay % HOUR_SEC) / MINUTE_SEC

        val parts = ArrayList<String>(3)
        if (years > 0) parts += "$years${units.year}"
        if (months > 0 && parts.size < 3) parts += "$months${units.month}"
        if (days > 0 && parts.size < 3) parts += "$days${units.day}"
        if (years == 0L && hours > 0 && parts.size < 3) parts += "$hours${units.hour}"
        if (years == 0L && months == 0L && days == 0L && mins > 0 && parts.size < 3) {
            parts += "$mins${units.minute}"
        }
        if (parts.isEmpty()) return "<1${units.minute}"
        return parts.joinToString(" ")
    }

    /** Rounds down like Clash of Clans / Clash Ninja (`>= 1d` to whole hours, `>= 1h` to 10-min steps). */
    fun roundClashTime(seconds: Long): Long {
        val s = seconds.coerceAtLeast(0L)
        return when {
            s >= DAY_SEC -> (s / HOUR_SEC) * HOUR_SEC
            s >= HOUR_SEC -> (s / 600L) * 600L
            else -> (s / MINUTE_SEC) * MINUTE_SEC
        }
    }

    /** Formats a single upgrade step or subtotal (e.g. `4h 40m`, `5d 19h`, `14d 4h`). */
    fun formatStep(seconds: Long, units: Units = EN): String =
        formatCompact(roundClashTime(seconds), units)

    private val etaFormatters = java.util.concurrent.ConcurrentHashMap<Locale, DateTimeFormatter>()

    /** Formats an ETA timestamp like `Wed 23 Dec · 23:08`. */
    fun formatEta(finishEpochSec: Long): String {
        val zdt = Instant.ofEpochSecond(finishEpochSec).atZone(ZoneId.systemDefault())
        val locale = Locale.getDefault()
        val fmt = etaFormatters.getOrPut(locale) { DateTimeFormatter.ofPattern("EEE d MMM · HH:mm", locale) }
        return fmt.format(zdt)
    }
}
