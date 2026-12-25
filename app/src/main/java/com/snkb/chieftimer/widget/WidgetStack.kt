package com.snkb.chieftimer.widget

import android.content.Context

/** Per-widget toggle for tapping the header name to cycle synced accounts (default true to preserve Chief Timer behavior). */
object WidgetStack {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("widget_stack", Context.MODE_PRIVATE)
    fun enabled(c: Context, id: Int): Boolean = prefs(c).getBoolean("on_$id", true)
    fun setEnabled(c: Context, id: Int, on: Boolean) {
        prefs(c).edit().putBoolean("on_$id", on).apply()
    }
    fun forget(c: Context, id: Int) {
        prefs(c).edit().remove("on_$id").apply()
    }
}
