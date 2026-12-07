package com.snkb.chieftimer.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.snkb.chieftimer.R
import com.snkb.chieftimer.widget.NextFreeWidgetUpdater
import com.snkb.chieftimer.widget.RoadWidgetUpdater
import com.snkb.chieftimer.widget.RoadmapWidgetUpdater
import com.snkb.chieftimer.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Display font for titles, headings, and (optionally) widget labels, chosen in Settings > Personalization. */
enum class AppFont(val key: String) {
    /** Lilita One, the bundled Clash-like Open Font License typeface (default). */
    CLASH("clash"),
    /** Official Clash font from the Supercell Fan Kit (`res/font/clash_regular.ttf`, `clash_bold.ttf`). */
    SUPERCELL("supercell"),
    /** The device's system font. */
    SYSTEM("system");

    companion object {
        fun fromKey(key: String?): AppFont = entries.firstOrNull { it.key == key } ?: CLASH
    }
}

object AppFontStore {
    private const val PREFS = "app_font"
    private const val KEY_WIDGET_FONT = "widget_uses_app_font"
    private val state = mutableStateOf<AppFont?>(null)
    private val widgetFontState = mutableStateOf<Boolean?>(null)

    /** The official Clash font is taller and wider than Lilita One at the same sp/dp, so sizes scale down. */
    const val SUPERCELL_SCALE = 0.85f

    fun scale(font: AppFont): Float = if (font == AppFont.SUPERCELL) SUPERCELL_SCALE else 1f

    private val supercell = FontFamily(
        Font(R.font.clash_regular, FontWeight.Normal),
        Font(R.font.clash_bold, FontWeight.Bold),
    )

    fun init(context: Context) {
        get(context)
        widgetUsesAppFont(context)
    }

    fun get(context: Context): AppFont {
        val current by state
        current?.let { return it }
        val loaded = AppFont.fromKey(
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("font", null),
        )
        state.value = loaded
        return loaded
    }

    fun set(context: Context, font: AppFont) {
        val app = context.applicationContext
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("font", font.key).apply()
        state.value = font
        refreshWidgets(app)
    }

    fun widgetUsesAppFont(context: Context): Boolean {
        val current by widgetFontState
        current?.let { return it }
        val loaded = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_WIDGET_FONT, false)
        widgetFontState.value = loaded
        return loaded
    }

    fun setWidgetUsesAppFont(context: Context, on: Boolean) {
        val app = context.applicationContext
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_WIDGET_FONT, on).apply()
        widgetFontState.value = on
        refreshWidgets(app)
    }

    private fun refreshWidgets(app: Context) {
        CoroutineScope(Dispatchers.Default).launch {
            runCatching { WidgetUpdater.updateAll(app, "font") }
            runCatching { RoadWidgetUpdater.updateAll(app, force = true) }
            runCatching { RoadmapWidgetUpdater.updateAll(app, force = true) }
            runCatching { NextFreeWidgetUpdater.updateAll(app, force = true) }
            runCatching { com.snkb.chieftimer.widget.WarWidgetUpdater.updateAll(app, force = true) }
            runCatching { com.snkb.chieftimer.widget.RankedWidgetUpdater.updateAll(app, force = true) }
        }
    }

    fun family(context: Context): FontFamily = family(context, get(context))

    fun family(context: Context, font: AppFont): FontFamily = when (font) {
        AppFont.SUPERCELL -> supercell
        AppFont.CLASH -> LilitaOne
        AppFont.SYSTEM -> FontFamily.Default
    }
}
