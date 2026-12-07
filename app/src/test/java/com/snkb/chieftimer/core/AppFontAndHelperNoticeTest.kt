package com.snkb.chieftimer.core

import com.snkb.chieftimer.core.SampleExports.names
import com.snkb.chieftimer.notify.Notifier
import com.snkb.chieftimer.ui.theme.AppFont
import com.snkb.chieftimer.ui.theme.AppFontStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppFontAndHelperNoticeTest {
    @Test
    fun appFontKeyAndScaleWorkAsExpected() {
        assertEquals(AppFont.SUPERCELL, AppFont.fromKey("supercell"))
        assertEquals(AppFont.CLASH, AppFont.fromKey("clash"))
        assertEquals(AppFont.SYSTEM, AppFont.fromKey("system"))
        assertEquals(AppFont.CLASH, AppFont.fromKey(null))
        assertEquals(AppFont.CLASH, AppFont.fromKey("invalid"))
        assertEquals(AppFontStore.SUPERCELL_SCALE, AppFontStore.scale(AppFont.SUPERCELL), 0.001f)
        assertEquals(1f, AppFontStore.scale(AppFont.CLASH), 0.001f)
        assertEquals(1f, AppFontStore.scale(AppFont.SYSTEM), 0.001f)
    }

    @Test
    fun finishNoticesEmitSeparateApprenticeAndLabAssistantAlerts() {
        val t0 = 1_700_000_000L
        val json = """
            {
              "tag": "#TEST",
              "timestamp": $t0,
              "buildings": [],
              "helpers": [
                {"data": 93000000, "lvl": 8, "helper_cooldown": 3600},
                {"data": 93000001, "lvl": 10, "helper_cooldown": 3600}
              ]
            }
        """.trimIndent()
        val outcome = SyncLogic.apply(AppState(), json) as SyncLogic.Outcome.Synced
        val result = FinishNotices.check(
            state = outcome.state,
            settings = AppSettings(),
            names = names,
            now = t0 + 3605L,
            helperAlerts = true,
        )
        val keys = result.notices.map { it.jobKey }
        assertTrue(keys.any { it.startsWith(FinishNotices.HELPER_APPRENTICE_KEY) })
        assertTrue(keys.any { it.startsWith(FinishNotices.HELPER_LAB_KEY) })
    }

    @Test
    fun notifierInboxLinesSplitsSentencesAndAppendsVillageLine() {
        val lines = Notifier.inboxLines("Inferno Tower reached level 12. Start a new upgrade!", "Village: Snk (#ABC)")
        assertEquals(
            listOf("Inferno Tower reached level 12", "Start a new upgrade!", "Village: Snk (#ABC)"),
            lines,
        )
    }
}
