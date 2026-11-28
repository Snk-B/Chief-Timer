package com.snkb.chieftimer.core

/** Raw `data` IDs from the village export that the app logic depends on. */
object GameIds {
    const val TOWN_HALL = 1000001
    const val BUILDER_HALL = 1000034
    const val BUILDERS_HUT = 1000015
    const val BOBS_HUT = 1000064
    const val CLOCK_TOWER = 1000039
    /** Home village Laboratory (`buildings`). */
    const val LABORATORY = 1000007
    /** Builder Base Star Laboratory (`buildings2`). */
    const val STAR_LABORATORY = 1000046
    /** Builder Base Gem Mine (`buildings2`) & Builder Base Wall (`buildings2`). */
    const val GEM_MINE = 1000038
    const val BB_WALL = 1000033
    /** Gem Box obstacle (`obstacles`); ignores the 45-obstacle spawn cap. */
    const val OBSTACLE_GEM_BOX = 8000030
    const val HOME_OBSTACLE_SPAWN_CAP = 45

    // Helper IDs, as listed in ClashKing's game data (assets.clashk.ing static_data.json).
    const val HELPER_BUILDERS_APPRENTICE = 93000000
    const val HELPER_LAB_ASSISTANT = 93000001
    const val HELPER_ALCHEMIST = 93000002
    const val HELPER_PROSPECTOR = 93000003
}
