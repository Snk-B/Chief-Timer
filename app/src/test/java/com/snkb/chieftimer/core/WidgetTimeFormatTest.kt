package com.snkb.chieftimer.core

import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetTimeFormatTest {

    @Test
    fun finishLabelFormatsSameDayAsClock() {
        val zone = ZoneId.of("UTC")
        val now = 1_700_000_000L // 2023-11-14T22:13:20Z
        val finish = now + 3_600L // same/next day check
        val label = Countdown.finishLabel(finish, now, zone, Locale.US)
        assertTrue("Expected non-empty finish label, got: '$label'", label.isNotBlank())
        assertTrue("Expected colon in time label, got: '$label'", label.contains(":"))
    }

    @Test
    fun finishLabelIncludesDayWhenFarInFuture() {
        val zone = ZoneId.of("UTC")
        val now = 1_700_000_000L
        val finish = now + 3 * 86_400L
        val label = Countdown.finishLabel(finish, now, zone, Locale.US)
        assertTrue("Expected day prefix or date in multi-day finish label, got: '$label'", label.length > 5)
        assertFalse(label.isBlank())
    }
}
