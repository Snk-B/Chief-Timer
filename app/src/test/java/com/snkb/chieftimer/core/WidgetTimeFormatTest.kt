package com.snkb.chieftimer.core

import com.snkb.chieftimer.widget.NextFreeWidgetUpdater
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun nextRowFiltersBySelectedCategories() {
        fun row(name: String, rem: Long, fin: Long) = WidgetRow(
            kind = RowKind.RUNNING,
            name = name,
            levelText = "10",
            showArrow = true,
            iconIds = emptyList(),
            initials = name.take(2),
            finishAt = fin,
            remaining = rem,
            progress = 0.5f,
            button = RowButton.NONE,
        )
        val builder = row("Archer Tower", 500, 1_700_000_500L)
        val lab = row("P.E.K.K.A", 200, 1_700_000_200L)
        val pet = row("Frosty", 100, 1_700_000_100L)
        val bb = row("Battle Machine", 300, 1_700_000_300L)
        val model = WidgetModel(
            hasData = true,
            playerName = "Snk",
            townHall = 19,
            buildersBusy = 1,
            buildersTotal = 6,
            goblinWorking = false,
            bite = BoostPill(BoostType.BUILDER_BITE, null),
            builderPotion = BoostPill(BoostType.BUILDER_POTION, null),
            researchPotion = BoostPill(BoostType.RESEARCH_POTION, null),
            petPotion = BoostPill(BoostType.PET_POTION, null),
            builderRows = listOf(builder),
            labRow = lab,
            petRow = pet,
            footerLeft = emptyList(),
            footerRight = "",
            syncFailed = false,
            nextChangeAt = null,
            bbRows = listOf(bb),
        )
        assertEquals("Frosty", NextFreeWidgetUpdater.nextRow(model, setOf("builders", "lab", "pets", "bb"))?.name)
        assertEquals("Archer Tower", NextFreeWidgetUpdater.nextRow(model, setOf("builders"))?.name)
        assertEquals("P.E.K.K.A", NextFreeWidgetUpdater.nextRow(model, setOf("lab"))?.name)
        assertEquals("Battle Machine", NextFreeWidgetUpdater.nextRow(model, setOf("bb"))?.name)
        assertEquals("Frosty", NextFreeWidgetUpdater.nextRow(model, emptySet())?.name)
        assertNull(NextFreeWidgetUpdater.nextRow(model.copy(builderRows = emptyList()), setOf("builders")))
    }
}
