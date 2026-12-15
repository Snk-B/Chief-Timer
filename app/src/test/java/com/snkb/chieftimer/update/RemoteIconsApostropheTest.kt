package com.snkb.chieftimer.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteIconsApostropheTest {
    @Test
    fun safePathAllowsAndEncodesApostrophes() {
        assertTrue(RemoteIcons.safePath("buildings/otto's_outpost_1.webp"))
        assertTrue(RemoteIcons.safePath("buildings/builder's_hut_5.webp"))
        assertFalse(RemoteIcons.safePath("../secret.webp"))
        assertFalse(RemoteIcons.safePath("buildings/foo.png"))
        assertEquals(
            "https://assets.clashk.ing/buildings/otto%27s_outpost_1.webp",
            RemoteIcons.url("buildings/otto's_outpost_1.webp"),
        )
    }
}
