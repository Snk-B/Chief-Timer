package com.snkb.chieftimer.core

import com.snkb.chieftimer.ui.GlassTint
import com.snkb.chieftimer.ui.theme.ChiefThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsThemeTest {

    @Test
    fun legacyJsonInheritsWidgetThemeForBothAppAndWidgets() {
        val global = GlobalSettings.decode("""{"widgetTheme":"black"}""")
        assertEquals("black", global.effectiveAppTheme)
        assertEquals("black", global.effectiveWidgetTheme)
        assertTrue(global.widgetFollowsAppTheme)

        val settings = AppSettings.decode("""{"widgetTheme":"dark"}""")
        assertEquals("dark", settings.effectiveAppTheme)
        assertEquals("dark", settings.effectiveWidgetTheme)
        assertTrue(settings.widgetFollowsAppTheme)
    }

    @Test
    fun linkedModeMakesWidgetsFollowAppTheme() {
        val settings = AppSettings(
            appTheme = "material_you",
            widgetTheme = "clash",
            widgetFollowsAppTheme = true,
        )
        assertEquals("material_you", settings.effectiveAppTheme)
        assertEquals("material_you", settings.effectiveWidgetTheme)
    }

    @Test
    fun unlinkedModeKeepsSeparateThemesAcrossSerialization() {
        val initial = GlobalSettings(
            widgetTheme = "black",
            appTheme = "clash",
            widgetFollowsAppTheme = false,
        )
        assertEquals("clash", initial.effectiveAppTheme)
        assertEquals("black", initial.effectiveWidgetTheme)

        val decoded = GlobalSettings.decode(initial.encode())
        assertFalse(decoded.widgetFollowsAppTheme)
        assertEquals("clash", decoded.effectiveAppTheme)
        assertEquals("black", decoded.effectiveWidgetTheme)
    }

    @Test
    fun floatingTabBarDefaultsToTrueAndRoundTripsFalse() {
        assertTrue(GlobalSettings().floatingTabBar)
        assertTrue(AppSettings().floatingTabBar)
        val decoded = GlobalSettings.decode(GlobalSettings(floatingTabBar = false).encode())
        assertFalse(decoded.floatingTabBar)
        val settings = AppSettings.decode(AppSettings(floatingTabBar = false).encode())
        assertFalse(settings.floatingTabBar)
    }

    @Test
    fun liquidGlassThemeResolvesAndRoundTrips() {
        assertEquals(ChiefThemeMode.LIQUID_GLASS, ChiefThemeMode.fromKey("liquid_glass"))
        val linked = GlobalSettings(appTheme = "liquid_glass", widgetFollowsAppTheme = true)
        assertEquals("liquid_glass", linked.effectiveAppTheme)
        assertEquals("liquid_glass", linked.effectiveWidgetTheme)

        val unlinked = GlobalSettings.decode(
            GlobalSettings(appTheme = "liquid_glass", widgetTheme = "clash", widgetFollowsAppTheme = false).encode(),
        )
        assertFalse(unlinked.widgetFollowsAppTheme)
        assertEquals("liquid_glass", unlinked.effectiveAppTheme)
        assertEquals("clash", unlinked.effectiveWidgetTheme)

        GlassTint.entries.forEach { tint ->
            assertEquals(tint, GlassTint.fromKey(tint.key))
        }
        assertEquals(GlassTint.GOLD, GlassTint.fromKey("unknown"))
        assertEquals(GlassTint.GOLD, GlassTint.fromKey(null))
    }
}
