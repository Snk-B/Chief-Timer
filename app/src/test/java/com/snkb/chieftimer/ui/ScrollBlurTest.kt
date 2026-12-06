package com.snkb.chieftimer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollBlurTest {
    @Test
    fun movingTracksSpeedAndClampsToMax() {
        val fast = ScrollBlurMath.nextSpeed(0f, delta = 200f, dtMs = 16f, moving = true)
        assertTrue(fast > 0f)
        assertTrue(fast <= ScrollBlurMath.MAX_SPEED)
    }

    @Test
    fun stationaryDecaysToZero() {
        var s = 2.0f
        repeat(20) {
            s = ScrollBlurMath.nextSpeed(s, delta = 0f, dtMs = 16f, moving = false)
        }
        assertEquals(0f, s, 0.0001f)
    }

    @Test
    fun invalidDtResetsToZero() {
        assertEquals(0f, ScrollBlurMath.nextSpeed(1.5f, delta = 20f, dtMs = 0.5f, moving = true), 0.0001f)
        assertEquals(0f, ScrollBlurMath.nextSpeed(1.5f, delta = 20f, dtMs = 150f, moving = true), 0.0001f)
    }

    @Test
    fun scalesMatchOffLowHigh() {
        assertEquals(0f, ScrollBlurSetting.scaleFor(ScrollBlurSetting.OFF), 0.0001f)
        assertEquals(0.5f, ScrollBlurSetting.scaleFor(ScrollBlurSetting.LOW), 0.0001f)
        assertEquals(1f, ScrollBlurSetting.scaleFor(ScrollBlurSetting.HIGH), 0.0001f)
    }

    @Test
    fun glassSettingBlurAndTintStayInBounds() {
        assertEquals(1.2f, GlassSetting.blurDp(GlassSetting.LOW), 0.0001f)
        assertEquals(2.2f, GlassSetting.blurDp(GlassSetting.MEDIUM), 0.0001f)
        assertEquals(3.8f, GlassSetting.blurDp(GlassSetting.HIGH), 0.0001f)
        assertTrue(GlassSetting.tintAlpha(GlassSetting.LOW) < 0.15f && GlassSetting.tintAlpha(GlassSetting.HIGH) < 0.2f)
        assertTrue(GlassSetting.refractDp(GlassSetting.HIGH) > GlassSetting.refractDp(GlassSetting.LOW))
        assertTrue(GlassSetting.vibrancy(GlassSetting.HIGH) > 1f)
        assertTrue(GlassSetting.dropletRefractDp(GlassSetting.HIGH) > GlassSetting.dropletRefractDp(GlassSetting.LOW))
        assertTrue(GlassSetting.dropletChroma(GlassSetting.HIGH) > GlassSetting.dropletChroma(GlassSetting.LOW))
    }
}
