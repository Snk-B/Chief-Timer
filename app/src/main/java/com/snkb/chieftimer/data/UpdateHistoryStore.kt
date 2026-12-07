package com.snkb.chieftimer.data

import android.content.Context
import android.os.Build

/** Records app version installs/upgrades (newest first, up to 20 entries) for Developer Options. */
object UpdateHistoryStore {
    private const val PREFS = "update_history"
    private const val KEY = "entries"
    private const val MAX_ENTRIES = 20

    data class Entry(val versionCode: Long, val versionName: String, val atSec: Long)

    fun record(context: Context) {
        runCatching {
            val app = context.applicationContext
            val info = app.packageManager.getPackageInfo(app.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
            else @Suppress("DEPRECATION") info.versionCode.toLong()
            val name = info.versionName ?: "?"
            val existing = entries(app)
            if (existing.firstOrNull()?.versionCode == code && existing.firstOrNull()?.versionName == name) return
            val nowSec = System.currentTimeMillis() / 1000
            val next = (listOf(Entry(code, name, nowSec)) + existing.filterNot { it.versionCode == code && it.versionName == name })
                .take(MAX_ENTRIES)
            val raw = next.joinToString("\n") { "${it.versionCode}|${it.versionName}|${it.atSec}" }
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, raw).apply()
        }
    }

    fun entries(context: Context): List<Entry> {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()
        return raw.lines().mapNotNull { line ->
            val parts = line.split('|', limit = 3)
            if (parts.size < 3) null
            else Entry(
                versionCode = parts[0].toLongOrNull() ?: return@mapNotNull null,
                versionName = parts[1],
                atSec = parts[2].toLongOrNull() ?: return@mapNotNull null,
            )
        }
    }
}
