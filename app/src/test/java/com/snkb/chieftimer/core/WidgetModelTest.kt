package com.snkb.chieftimer.core

import com.snkb.chieftimer.core.SampleExports.export2
import com.snkb.chieftimer.core.SampleExports.names
import com.snkb.chieftimer.core.SampleExports.times
import com.snkb.chieftimer.core.WidgetModelBuilder.COMPLETED
import com.snkb.chieftimer.core.WidgetModelBuilder.formatAgo
import com.snkb.chieftimer.core.WidgetModelBuilder.formatRemaining
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetModelTest {

    private val state2: AppState = (SyncLogic.apply(AppState(), SampleExports.text("export_2.json"))
        as SyncLogic.Outcome.Synced).state
    private val t0 = export2.timestamp
    private val settings = AppSettings()

    private fun build(now: Long, state: AppState = state2, s: AppSettings = settings, t: UpgradeTimes = times) =
        WidgetModelBuilder.build(state, s, names, t, now)

    @Test fun oneHourAfterExport2() {
        val m = build(t0 + 3600)
        assertTrue(m.hasData)
        assertEquals("Chief TH18", m.title)
        assertEquals("BUILDERS 6/6", m.buildersLabel)
        assertFalse(m.goblinWorking)
        // Sorted by finish time; the module (Apprentice) finishes first at T0 + 74607.
        assertEquals(
            listOf(
                "Cake-A-Pult Damage → 8" to "19:43:27",   // 74607 − 3600 = 71007 s
                "Wizard Tower → 17" to "1d 02:23:22",     // 98602 − 3600 = 95002 s
                "Wizard Tower → 17" to "1d 05:17:15",
                "Super Wizard Tower (new)" to "5d 06:02:38",
                "Firespitter → 3" to "6d 21:14:06",
                "Firespitter → 3" to "10d 03:48:03",
            ),
            m.builderRows.map { it.label to Countdown.text(it.remaining) },
        )
        assertEquals(RowButton.APPRENTICE, m.builderRows[0].button)
        assertTrue(m.builderRows.drop(1).all { it.button == RowButton.LINK })
        // Name and level are separate on the widget (the arrow is drawn as an image).
        assertEquals(Triple("Cake-A-Pult Damage", "8", true), m.builderRows[0].let { Triple(it.name, it.levelText, it.showArrow) })
        assertEquals(Triple("Super Wizard Tower", "(new)", false), m.builderRows[3].let { Triple(it.name, it.levelText, it.showArrow) })
        assertEquals(listOf(102000040, 103000013, 1000097), m.builderRows[0].iconIds) // module, defense, station

        // Dragon with Lab Assistant: T0 + 78685 − 3600 = 75085 s.
        assertEquals("Dragon → 13" to "20:51:25", m.labRow.let { it.label to Countdown.text(it.remaining) })
        assertEquals(RowButton.LAB_ASSISTANT, m.labRow.button)
        assertEquals("Spirit Fox → 8" to "2d 17h", m.petRow.let { it.label to it.staticStatus })

        assertEquals(
            listOf(
                FooterPart("Apprentice: Auto recurring", FooterTone.NORMAL),
                FooterPart("\n"),
                FooterPart("Assistant: Auto recurring", FooterTone.NORMAL),
            ),
            m.footerLeft,
        )
        assertEquals("synced 1h ago", m.footerRight)
        assertFalse(m.syncFailed)
    }

    @Test fun progressFromGameData() {
        // Dragon 12 → 13 takes 11d 12h (993600 s); 121885 s were left at T0.
        val atT0 = build(t0)
        assertEquals(1 - 121885 / 993600f, atT0.labRow.progress, 1e-4f)
        // An hour later at 1× (helper hour not started yet) it has moved by 3600 s of work.
        assertEquals(1 - (121885 - 3600) / 993600f, build(t0 + 3600).labRow.progress, 1e-4f)
        // During the Lab Assistant's hour the bar moves 13× as fast (work left drops 13 s per second).
        val helperStart = t0 + 72189
        val workAtStart = 121885 - 72189
        assertEquals(1 - (workAtStart - 13 * 600) / 993600f, build(helperStart + 600).labRow.progress, 1e-4f)
    }

    @Test fun progressFallsBackToRemainingAtFirstSync() {
        fun export(ts: Long, timer: Long) =
            """{"tag":"#T","timestamp":$ts,"buildings":[{"data":1000999,"lvl":3,"timer":$timer}]}"""
        val first = (SyncLogic.apply(AppState(), export(1000, 8000)) as SyncLogic.Outcome.Synced).state
        assertEquals(0f, build(1000, first).builderRows.single().progress, 1e-6f) // unknown ID, first sight
        assertEquals(0.25f, build(3000, first).builderRows.single().progress, 1e-6f)
        val second = (SyncLogic.apply(first, export(5000, 4000)) as SyncLogic.Outcome.Synced).state
        assertEquals(mapOf("BUILDER:1000999:4#0" to 8000L), second.firstRemaining)
        assertEquals(0.5f, build(5000, second).builderRows.single().progress, 1e-6f)
        // No game data at all → the same fallback.
        assertEquals(0.5f, build(5000, second, t = UpgradeTimes.EMPTY).builderRows.single().progress, 1e-6f)
    }

    @Test fun afterModuleFinishes() {
        val m = build(t0 + 74607)
        assertEquals("BUILDERS 5/6", m.buildersLabel)
        val module = m.builderRows.first()
        assertEquals(RowKind.COMPLETED, module.kind)
        assertEquals(COMPLETED, module.staticStatus)
        assertEquals(1f, module.progress)
        assertEquals(RowButton.NONE, module.button)
        assertEquals(
            listOf(FooterPart("Apprentice: Free", FooterTone.IDLE), FooterPart("\n"), FooterPart("Assistant: Auto recurring", FooterTone.NORMAL)),
            m.footerLeft,
        )
        assertEquals("synced 20h ago", m.footerRight)
        // Within Finish.GRACE_SEC (2 s) it is already done; 3 s before it is still running (FinishRedrawTest).
        val before = build(t0 + 74604)
        assertEquals("0:00:03", Countdown.text(before.builderRows.first().remaining))
        assertEquals("BUILDERS 6/6", before.buildersLabel)
    }

    @Test fun everythingFinished() {
        val m = build(t0 + 30L * 86400)
        assertEquals("BUILDERS 0/6", m.buildersLabel)
        assertEquals(6, m.builderRows.size) // finished jobs stay until the next sync; free builders get no rows
        // Everything that was running is done; the free Star Laboratory only has its idle row.
        assertTrue(m.allRows.filter { it.kind != RowKind.IDLE }.all { it.kind == RowKind.COMPLETED })
        assertEquals(RowKind.IDLE, m.starLabRow?.kind)
        assertEquals("Apprentice: Free\nAssistant: Free", m.footerLeft.joinToString("") { it.text })
        assertEquals("synced 30d ago", m.footerRight)
        assertNull(m.nextChangeAt?.takeIf { it < t0 + 30L * 86400 })
    }

    @Test fun heroesUseShortNamesInTheFooter() {
        val text = """{"tag":"#T","timestamp":100,"buildings":[],
            "heroes":[{"data":28000000,"lvl":98,"timer":5000,"helper_recurrent":true}],
            "units":[{"data":4000023,"lvl":11,"timer":9000,"helper_recurrent":true}]}"""
        val s = (SyncLogic.apply(AppState(), text) as SyncLogic.Outcome.Synced).state
        assertEquals(listOf(FooterPart("Helpers: King · Baby Dragon")), build(100, s).footerLeft)
    }

    @Test fun nonRecurringHelperShowsAvailableIn() {
        val text = """{"tag":"#T","timestamp":1000,
            "helpers":[{"data":93000000,"lvl":8,"helper_cooldown":7200}],
            "buildings":[{"data":1000011,"lvl":3,"timer":50000}]}"""
        val s = (SyncLogic.apply(AppState(), text) as SyncLogic.Outcome.Synced).state
        assertEquals(
            listOf(FooterPart("Apprentice: in 2h", FooterTone.NORMAL)),
            build(1000, s).footerLeft,
        )
    }

    @Test fun noLabOrPetJobShowsIdleRows() {
        val text = """{"tag":"#T","timestamp":100,"buildings":[{"data":1000001,"lvl":12,"cnt":1},
            {"data":1000015,"lvl":1,"cnt":2},{"data":1000011,"lvl":3,"timer":7200}]}"""
        val s = (SyncLogic.apply(AppState(), text) as SyncLogic.Outcome.Synced).state
        val m = build(100, s)
        assertEquals("Chief TH12", m.title)
        assertEquals("BUILDERS 1/2", m.buildersLabel)
        assertEquals(1, m.builderRows.size)
        assertEquals(Triple("Laboratory", RowKind.IDLE, "Idle"), m.labRow.let { Triple(it.label, it.kind, it.staticStatus) })
        assertEquals(Triple("Pet House", RowKind.IDLE, "Idle"), m.petRow.let { Triple(it.label, it.kind, it.staticStatus) })
        assertEquals(RowButton.NONE, m.labRow.button)
    }

    @Test fun noDataAndSyncFailed() {
        val empty = build(0, AppState())
        assertFalse(empty.hasData)
        assertEquals("Chief", empty.title)

        val failed = build(t0 + 60, state2.copy(syncFailed = true))
        assertTrue(failed.hasData) // old data still shown
        assertEquals(listOf(FooterPart(WidgetModelBuilder.SYNC_FAILED, FooterTone.ERROR)), failed.footerLeft)
    }

    @Test fun potionsAreReflected() {
        val potion = state2.copy(boosts = listOf(BoostUse(BoostType.RESEARCH_POTION, t0, t0 + 3600)))
        // Dragon: 121885 − 23 h (82800) = 39085 s → before the helper hour; helper never needed.
        val m = build(t0, potion)
        assertEquals("10:51:25", Countdown.text(m.labRow.remaining))
        assertEquals("1h" to true, m.researchPotion.text to m.researchPotion.active)
        assertFalse(m.petPotion.active)
    }

    @Test fun initials() {
        assertEquals("IT", WidgetModelBuilder.initials("Inferno Tower"))
        assertEquals("S", WidgetModelBuilder.initials("Scattershot"))
        assertEquals("CD", WidgetModelBuilder.initials("Cake-A-Pult Damage"))
        assertEquals("BH", WidgetModelBuilder.initials("B.O.B's Hut"))
        assertEquals("SW", WidgetModelBuilder.initials("Super Wizard Tower"))
    }

    @Test fun formatting() {
        assertEquals("1m", formatRemaining(1))
        assertEquals("1m", formatRemaining(60))
        assertEquals("2m", formatRemaining(61))
        assertEquals("59m", formatRemaining(3540))
        assertEquals("1h 0m", formatRemaining(3541))
        assertEquals("23h 59m", formatRemaining(86340))
        assertEquals("1d 0h", formatRemaining(86400))
        assertEquals("1d 20h", formatRemaining(86400 + 20 * 3600 + 1800))
        assertEquals("just now", formatAgo(-5))
        assertEquals("just now", formatAgo(59))
        assertEquals("4m ago", formatAgo(240))
        assertEquals("4h ago", formatAgo(4 * 3600 + 59 * 60))
        assertEquals("47h ago", formatAgo(47 * 3600))
        assertEquals("2d ago", formatAgo(2 * 86400))
    }

    @Test fun topTimersSelectionAndSorting() {
        val m = build(t0 + 3600)
        val (selected, hidden) = m.topTimers(2)
        assertEquals(2, selected.size)
        assertTrue(selected[0].finishAt!! <= selected[1].finishAt!!)
        assertTrue(hidden > 0)

        val homeTimers = (m.builderRows + m.labRows + listOf(m.petRow)).count { it.kind == RowKind.RUNNING }
        val (allSelected, allHidden) = m.topTimers(100)
        assertEquals(homeTimers, allSelected.size)
        assertEquals(0, allHidden)
        assertTrue(allSelected.none { it in m.bbRows || it == m.starLabRow })

        val empty = build(0, AppState())
        val (emptySelected, emptyHidden) = empty.topTimers(3)
        assertTrue(emptySelected.isEmpty())
        assertEquals(0, emptyHidden)

        // Completed rows are not "soonest finishing running timers".
        val finished = build(t0 + 30L * 86400)
        val (finishedSelected, finishedHidden) = finished.topTimers(3)
        assertTrue(finishedSelected.isEmpty())
        assertEquals(0, finishedHidden)
    }
}

/** Two lab jobs at once: a regular research plus the Goblin researcher's (`"extra": true`). */
class GoblinLabTest {
    private val json = SampleExports.text("export_2.json").also {
        require("\"data\":4000000,\"lvl\":10}" in it)
    }.replaceFirst(
        "\"data\":4000000,\"lvl\":10}",
        "\"data\":4000000,\"lvl\":10,\"timer\":50000,\"extra\":true}",
    )
    private val state = (SyncLogic.apply(AppState(), json) as SyncLogic.Outcome.Synced).state
    private val t0 = SampleExports.export2.timestamp

    @Test fun bothLabJobsAreShownSoonestFirst() {
        val m = WidgetModelBuilder.build(state, AppSettings(), SampleExports.names, SampleExports.times, t0)
        assertEquals(2, m.labRows.size)
        // The Goblin's Barbarian (50,000 s) finishes before the regular Dragon (121,885 s).
        assertEquals(listOf("Barbarian → 11", "Dragon → 13"), m.labRows.map { it.label })
        assertTrue(m.labRows[0].goblin)
        assertFalse(m.labRows[1].goblin)
        assertEquals(m.labRows, listOf(m.labRow) + m.extraLabRows)
        assertEquals(2, m.allRows.count { it.kind == RowKind.RUNNING && it in m.labRows })
    }

    @Test fun labAssistantLinksToTheRegularJobNotTheGoblin() {
        val e = state.export!!
        assertEquals(2, e.labJobs.size)
        assertFalse(e.labJob!!.isGoblin)
        assertEquals(e.labJob!!.key, state.links.labAssistantJobKey)
    }

    @Test fun syncMessageListsBothLabJobs() {
        val outcome = SyncLogic.apply(AppState(), json) as SyncLogic.Outcome.Synced
        val text = outcome.describe(SampleExports.names)
        assertTrue(text, "lab: Barbarian → 11 + Dragon → 13" in text || "lab: Dragon → 13 + Barbarian → 11" in text)
    }
}
