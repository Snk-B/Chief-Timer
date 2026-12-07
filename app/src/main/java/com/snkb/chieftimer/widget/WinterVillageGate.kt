package com.snkb.chieftimer.widget

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import com.snkb.chieftimer.core.Decor
import com.snkb.chieftimer.core.SeasonDecor
import com.snkb.chieftimer.core.WinterVillage
import java.time.LocalDate
import java.time.ZonedDateTime

/** Controls user opt-in/out, dev previews, and fallback widget theme restoration for Seasonal & Winter Village. */
object WinterVillageGate {
    private const val PREFS = "winter_village"
    private val seasonalState = mutableStateOf<Boolean?>(null)
    private val forcedWinterState = mutableStateOf<Boolean?>(null)
    private val forcedDecorState = mutableStateOf<Decor?>(null)
    private var forcedDecorLoaded = false

    private fun p(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun seasonalEnabled(c: Context): Boolean {
        seasonalState.value?.let { return it }
        val loaded = p(c).getBoolean("seasonal_enabled", true)
        seasonalState.value = loaded
        return loaded
    }

    fun setSeasonalEnabled(c: Context, on: Boolean) {
        p(c).edit().putBoolean("seasonal_enabled", on).apply()
        seasonalState.value = on
    }

    fun forcedWinter(c: Context): Boolean {
        forcedWinterState.value?.let { return it }
        val loaded = p(c).getBoolean("debug_force", false)
        forcedWinterState.value = loaded
        return loaded
    }

    fun setForcedWinter(c: Context, on: Boolean) {
        p(c).edit().putBoolean("debug_force", on).apply()
        forcedWinterState.value = on
    }

    fun forcedDecor(c: Context): Decor? {
        if (!forcedDecorLoaded) {
            val raw = p(c).getString("debug_decor", null)
            forcedDecorState.value = Decor.entries.firstOrNull { it.name == raw }
            forcedDecorLoaded = true
        }
        return forcedDecorState.value
    }

    fun setForcedDecor(c: Context, decor: Decor?) {
        p(c).edit().putString("debug_decor", decor?.name).apply()
        forcedDecorState.value = decor
        forcedDecorLoaded = true
    }

    fun active(c: Context, now: ZonedDateTime = ZonedDateTime.now()): Boolean =
        seasonalEnabled(c) && (forcedWinter(c) || WinterVillage.inWindow(now))

    fun activeDecor(c: Context, today: LocalDate = LocalDate.now()): Decor? {
        if (!seasonalEnabled(c)) return null
        return forcedDecor(c) ?: if (forcedWinter(c)) Decor.SANTA_HAT else SeasonDecor.forDate(today)
    }

    fun rememberPrevious(c: Context, appWidgetId: Int, theme: String) {
        if (WinterVillage.isWinter(theme)) return
        p(c).edit().putString("prev_$appWidgetId", theme).apply()
    }

    fun previous(c: Context, appWidgetId: Int): String =
        p(c).getString("prev_$appWidgetId", null) ?: p(c).getString("prev_0", null) ?: "clash"
}
