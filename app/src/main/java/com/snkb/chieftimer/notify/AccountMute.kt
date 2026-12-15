package com.snkb.chieftimer.notify

import android.content.Context

/** Accounts whose own alerts (finish, Clock Tower, idle, helper, live countdown) are muted. Timers and widgets keep running. */
object AccountMute {
    private const val PREFS = "account_mute"
    private const val KEY = "muted"

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun all(c: Context): Set<String> = prefs(c).getStringSet(KEY, emptySet()).orEmpty().toSet()
    fun isMuted(c: Context, tag: String): Boolean = tag in all(c)

    fun set(c: Context, tag: String, muted: Boolean) {
        val next = all(c).toMutableSet().apply { if (muted) add(tag) else remove(tag) }
        prefs(c).edit().putStringSet(KEY, next).apply()
    }
}
