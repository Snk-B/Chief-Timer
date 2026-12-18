package com.snkb.chieftimer.core

import org.junit.Assert.assertEquals
import org.junit.Test

class DurationFormatTest {
    @Test fun statsFormatUses30DayMonthsAndHours() {
        // 56mo 12d 20h = (56*30 + 12)*86400 + 20*3600
        val sec = (56L * 30L + 12L) * 86_400L + 20L * 3600L
        assertEquals("56mo 12d 20h", DurationFormat.formatStats(sec, DurationFormat.EN))
        assertEquals("56m 12d 20h", DurationFormat.formatStats(sec, DurationFormat.PT))
    }

    @Test fun statsFormatShowsMinutesUnderOneMonth() {
        val sec = 15L * 86_400L + 18L * 3600L + 24L * 60L
        assertEquals("15d 18h 24m", DurationFormat.formatStats(sec, DurationFormat.EN))
        assertEquals("15d 18h 24min", DurationFormat.formatStats(sec, DurationFormat.PT))
    }

    @Test fun compactFormatUsesYearsWhenOver365Days() {
        val sec = 365L * 86_400L + 2L * 30L * 86_400L + 26L * 86_400L
        assertEquals("1y 2mo 26d", DurationFormat.formatCompact(sec, DurationFormat.EN))
        assertEquals("1a 2m 26d", DurationFormat.formatCompact(sec, DurationFormat.PT))
        assertEquals("2d 9h", DurationFormat.formatCompact(2L * 86_400L + 9L * 3600L, DurationFormat.EN))
    }
}
