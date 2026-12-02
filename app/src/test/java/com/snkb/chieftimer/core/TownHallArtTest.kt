package com.snkb.chieftimer.core

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** A new Town Hall level in the game data must come with its picture, or the app silently shows the previous level's. */
class TownHallArtTest {

    @Test fun everyTownHallLevelInTheGameDataHasItsOwnPicture() {
        val maxDataFile = SampleExports.file("src/main/assets/max_data.json", "app/src/main/assets/max_data.json")
        val assetsDir = maxDataFile.parentFile!!
        val data = MaxData.fromJson(maxDataFile.readText())
        val missing = (1..data.maxTownHall).filter {
            val f = File(assetsDir, "townhall/th_$it.webp")
            !f.isFile || f.length() == 0L
        }
        assertTrue("No Town Hall picture (townhall/th_<level>.webp) for levels $missing", missing.isEmpty())
    }

    @Test fun everyTownHall19ThemeHasItsOwnPicture() {
        val maxDataFile = SampleExports.file("src/main/assets/max_data.json", "app/src/main/assets/max_data.json")
        val assetsDir = maxDataFile.parentFile!!
        val missing = TownHallThemes.ALL.filter { theme ->
            val f = File(assetsDir, "townhall/th_19_$theme.webp")
            !f.isFile || f.length() == 0L
        }
        assertTrue("No Town Hall 19 theme picture for $missing", missing.isEmpty())
    }
}
