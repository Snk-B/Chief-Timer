package com.snkb.chieftimer.sync

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.AnyRes
import androidx.annotation.StringRes
import com.snkb.chieftimer.R
import com.snkb.chieftimer.widget.WinterVillageGate

/**
 * Switches between Chief Timer launcher icons. Each choice is an `<activity-alias>` in `AndroidManifest.xml`
 * pointing to `MainActivity`, and exactly one stays enabled at a time.
 */
object AppIcon {
    private const val PKG = "com.snkb.chieftimer"
    const val THEMED = "$PKG.IconThemed"
    const val COLOUR = "$PKG.IconColour"
    const val FLAT = "$PKG.IconAltFlat"
    const val HAND_DRAWN = "$PKG.IconAltHandDrawn"
    const val NEON = "$PKG.IconAltNeon"
    const val CLAY = "$PKG.IconAltClaymorphism"
    const val NEUMORPHISM = "$PKG.IconAltNeumorphism"
    const val WINTER = "$PKG.IconAltWinter"

    data class Choice(
        val component: String,
        @param:StringRes val labelRes: Int,
        @param:AnyRes val iconRes: Int,
        val seasonalWinter: Boolean = false,
    )

    private val ALL: List<Choice> = listOf(
        Choice(THEMED, R.string.icon_default, R.mipmap.ic_launcher),
        Choice(COLOUR, R.string.icon_colour, R.mipmap.ic_launcher_colour),
        Choice(FLAT, R.string.icon_flat, R.mipmap.ic_launcher_alt_flat),
        Choice(HAND_DRAWN, R.string.icon_hand_drawn, R.mipmap.ic_launcher_alt_hand_drawn),
        Choice(NEON, R.string.icon_neon, R.mipmap.ic_launcher_alt_neon),
        Choice(CLAY, R.string.icon_clay, R.mipmap.ic_launcher_alt_claymorphism),
        Choice(NEUMORPHISM, R.string.icon_neumorphism, R.mipmap.ic_launcher_alt_neumorphism),
        Choice(WINTER, R.string.icon_winter, R.mipmap.ic_launcher_alt_winter, seasonalWinter = true),
    )

    fun choices(context: Context): List<Choice> {
        val showWinter = WinterVillageGate.active(context) || current(context) == WINTER
        return ALL.filter { !it.seasonalWinter || showWinter }
    }

    fun current(context: Context): String {
        val pm = context.packageManager
        for (c in ALL) {
            if (c.component == THEMED) continue
            val state = runCatching { pm.getComponentEnabledSetting(ComponentName(context, c.component)) }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return c.component
        }
        return THEMED
    }

    fun set(context: Context, component: String) {
        if (ALL.none { it.component == component }) return
        val pm = context.packageManager
        // Enable the newly selected alias first so the app always has an active launcher entry.
        runCatching {
            pm.setComponentEnabledSetting(
                ComponentName(context, component),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
        for (c in ALL) {
            if (c.component == component) continue
            val cn = ComponentName(context, c.component)
            val state = runCatching { pm.getComponentEnabledSetting(cn) }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            if (state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                runCatching {
                    pm.setComponentEnabledSetting(cn, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
                }
            }
        }
    }

    /** Backwards-compatible helper used in DeveloperOptions. */
    fun themed(context: Context): Boolean = current(context) == THEMED

    fun setThemed(context: Context, themed: Boolean) = set(context, if (themed) THEMED else COLOUR)
}
