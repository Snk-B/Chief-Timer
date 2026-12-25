package com.snkb.chieftimer.widget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetGlassWrapperTest {
    @Test
    fun treatsSystemAndOemImageWrappersAsStaticCapable() {
        assertTrue(WidgetGlass.isSystemImageWrapper("android", "com.android.internal.app.ImageWallpaper"))
        assertTrue(WidgetGlass.isSystemImageWrapper("com.android.systemui", "com.android.systemui.wallpapers.ImageWallpaper"))
        assertTrue(WidgetGlass.isSystemImageWrapper("com.samsung.android.wallpaper.live", "com.samsung.android.wallpaper.live.ImageWallpaper"))
        assertTrue(WidgetGlass.isSystemImageWrapper("com.samsung.android.app.dressroom", "com.samsung.android.app.dressroom.WallpaperService"))
        assertTrue(WidgetGlass.isSystemImageWrapper("com.miui.miwallpaper", "com.miui.miwallpaper.MiuiWallpaper"))
        assertTrue(WidgetGlass.isSystemImageWrapper("com.example.oem", "com.example.oem.ImageWallpaper"))
    }

    @Test
    fun keepsThirdPartyLiveWallpapersFlaggedAsLive() {
        assertFalse(WidgetGlass.isSystemImageWrapper("net.nurik.roman.muzei", "com.google.android.apps.muzei.MuzeiWallpaperService"))
        assertFalse(WidgetGlass.isSystemImageWrapper("com.wallpaperengine.mobile", "com.wallpaperengine.mobile.LiveWallpaper"))
    }
}
