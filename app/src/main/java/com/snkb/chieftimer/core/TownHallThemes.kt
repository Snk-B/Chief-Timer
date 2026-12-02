package com.snkb.chieftimer.core

/** Town Hall 19 comes in three troop themes. The export lists owned themes but not which is equipped, so the player picks. */
object TownHallThemes {
    /** Game IDs of the TH19 themes (ClashKing game data), in the order they are offered. */
    private val IDS = linkedMapOf(
        119000002 to "barbarian",
        119000001 to "archer",
        119000000 to "wizard",
    )

    /** All supported TH19 theme asset keys. */
    val ALL: List<String> = IDS.values.toList()

    /** Themes in [owned] by name; empty when the export has no list or the Town Hall is below 19. */
    fun owned(level: Int?, owned: List<Int>): List<String> =
        if ((level ?: 0) < 19) emptyList() else IDS.filterKeys { it in owned }.values.toList()

    /** The theme to draw: [chosen] when the account owns it, else the first owned one, else null (plain TH19 art). */
    fun resolve(level: Int?, owned: List<Int>, chosen: String?): String? {
        val list = owned(level, owned)
        return chosen?.takeIf { it in list } ?: list.firstOrNull()
    }
}
