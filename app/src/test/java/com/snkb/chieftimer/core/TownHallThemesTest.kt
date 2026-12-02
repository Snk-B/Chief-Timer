package com.snkb.chieftimer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TownHallThemesTest {
    private val both = listOf(119000001, 119000002)

    @Test fun ownedThemesFollowTheGameIds() {
        assertEquals(listOf("barbarian", "archer"), TownHallThemes.owned(19, both))
        assertEquals(listOf("wizard"), TownHallThemes.owned(19, listOf(119000000)))
    }

    @Test fun belowTownHall19OrWithoutAListThereIsNoTheme() {
        assertNull(TownHallThemes.resolve(18, both, "archer"))
        assertNull(TownHallThemes.resolve(19, emptyList(), "archer"))
        assertNull(TownHallThemes.resolve(null, both, null))
    }

    @Test fun theChosenThemeWinsOnlyWhenOwned() {
        assertEquals("archer", TownHallThemes.resolve(19, both, "archer"))
        assertEquals("barbarian", TownHallThemes.resolve(19, both, "wizard"))
        assertEquals("barbarian", TownHallThemes.resolve(19, both, null))
    }

    @Test fun exportListIsParsedAndDefaultsToEmptyWhenAbsent() {
        val json = """{"tag":"#T","timestamp":1,"buildings":[{"data":1000001,"lvl":19,"cnt":1}],"building_variants":[119000001,119000002]}"""
        val ok = ExportParser.parse(json) as ParseResult.Success
        assertEquals(listOf(119000001, 119000002), ok.export.buildingVariants)

        val noVariants = """{"tag":"#T","timestamp":1,"buildings":[{"data":1000001,"lvl":19,"cnt":1}]}"""
        val ok2 = ExportParser.parse(noVariants) as ParseResult.Success
        assertTrue(ok2.export.buildingVariants.isEmpty())
    }
}
