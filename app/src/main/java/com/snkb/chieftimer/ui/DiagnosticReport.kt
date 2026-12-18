package com.snkb.chieftimer.ui

import android.content.Context
import android.os.Build
import android.os.PowerManager
import com.snkb.chieftimer.core.AppState
import com.snkb.chieftimer.core.SyncLog
import com.snkb.chieftimer.core.WidgetModel
import com.snkb.chieftimer.core.formatTimestamp
import com.snkb.chieftimer.crash.CrashReporter
import com.snkb.chieftimer.notify.Notifier
import com.snkb.chieftimer.sync.ClockTowerTracking
import com.snkb.chieftimer.widget.RoadWidgetUpdater
import com.snkb.chieftimer.widget.WidgetAlarm
import com.snkb.chieftimer.widget.WidgetIcons
import com.snkb.chieftimer.widget.WidgetUpdater

/** One row of the health checklist: a short label and whether it is fine. */
data class HealthCheck(val label: String, val ok: Boolean, val detail: String = "")

object DiagnosticReport {
    private const val LOG_LINES = 30
    private const val CRASH_LINES = 40
    private val PLAYER_TAG_REGEX = Regex("""#[0-9A-Za-z]{4,}""")
    private val BEARER_REGEX = Regex("""(?i)\bBearer\s+\S+""")
    private val JWT_REGEX = Regex("""eyJ[A-Za-z0-9_-]{4,}\.[A-Za-z0-9_-]{4,}\.[A-Za-z0-9_-]{4,}""")

    internal fun redactPersonalData(
        text: String,
        playerName: String? = null,
        playerTag: String? = null,
        extraNames: Collection<String> = emptyList(),
        extraTags: Collection<String> = emptyList(),
    ): String {
        var out = text
        val allTags = buildList {
            if (!playerTag.isNullOrBlank()) add(playerTag)
            addAll(extraTags)
        }
        for (t in allTags) {
            if (t.isNotBlank()) out = out.replace(t, "#REDACTED", ignoreCase = true)
        }
        out = PLAYER_TAG_REGEX.replace(out, "#REDACTED")
        out = BEARER_REGEX.replace(out, "Bearer <REDACTED>")
        out = JWT_REGEX.replace(out, "<JWT_REDACTED>")
        val allNames = buildList {
            if (!playerName.isNullOrBlank()) add(playerName)
            addAll(extraNames)
        }
        for (n in allNames) {
            val trimmedName = n.trim()
            if (trimmedName.length >= 2) {
                out = out.replace(Regex(Regex.escape(trimmedName), RegexOption.IGNORE_CASE), "<player>")
            }
        }
        return out
    }

    /** Phone state that decides whether timers, alerts and widgets keep running (memory, storage, power, network, locale). */
    private fun deviceReport(context: Context): List<String> {
        val out = mutableListOf<String>()
        runCatching {
            val am = context.getSystemService(android.app.ActivityManager::class.java)
            val mi = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            out += "Memory: ${mi.availMem shr 20} MB free of ${mi.totalMem shr 20} MB, low memory: ${mi.lowMemory}, app limit ${am.memoryClass} MB"
            if (Build.VERSION.SDK_INT >= 28) {
                out += "Background restricted: ${am.isBackgroundRestricted}"
            }
        }
        runCatching {
            val st = android.os.StatFs(context.filesDir.path)
            out += "Storage free: ${(st.availableBytes shr 20)} MB"
        }
        runCatching {
            val pm = context.getSystemService(PowerManager::class.java)
            out += "Battery saver: ${pm.isPowerSaveMode}; idle mode: ${pm.isDeviceIdleMode}; ignoring optimisations: ${pm.isIgnoringBatteryOptimizations(context.packageName)}"
        }
        if (Build.VERSION.SDK_INT >= 28) {
            runCatching {
                val um = context.getSystemService(android.app.usage.UsageStatsManager::class.java)
                val bucket = when (um.appStandbyBucket) {
                    android.app.usage.UsageStatsManager.STANDBY_BUCKET_ACTIVE -> "active"
                    android.app.usage.UsageStatsManager.STANDBY_BUCKET_WORKING_SET -> "working set"
                    android.app.usage.UsageStatsManager.STANDBY_BUCKET_FREQUENT -> "frequent"
                    android.app.usage.UsageStatsManager.STANDBY_BUCKET_RARE -> "rare"
                    android.app.usage.UsageStatsManager.STANDBY_BUCKET_RESTRICTED -> "restricted"
                    else -> "other (${um.appStandbyBucket})"
                }
                out += "Standby bucket: $bucket"
            }
        }
        runCatching {
            val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
            val net = cm.activeNetwork
            val caps = net?.let { cm.getNetworkCapabilities(it) }
            val kind = when {
                caps == null -> "none"
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile data"
                else -> "other"
            }
            val ok = caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            val saver = when (cm.restrictBackgroundStatus) {
                android.net.ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED -> "on (app restricted)"
                android.net.ConnectivityManager.RESTRICT_BACKGROUND_STATUS_WHITELISTED -> "on (app allowed)"
                else -> "off"
            }
            out += "Network: $kind, internet verified: $ok, metered: ${cm.isActiveNetworkMetered}, data saver: $saver"
        }
        runCatching {
            val c = context.resources.configuration
            val dm = context.resources.displayMetrics
            out += "Locale: ${c.locales[0]}, time zone: ${java.util.TimeZone.getDefault().id}, 24-hour: ${android.text.format.DateFormat.is24HourFormat(context)}"
            out += "Screen: ${dm.widthPixels}x${dm.heightPixels} px, density ${dm.density}, font scale ${c.fontScale}, dark: ${(c.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES}"
        }
        runCatching {
            val cr = context.contentResolver
            fun scale(name: String) = android.provider.Settings.Global.getFloat(cr, name, 1f)
            out += "Animation scales: window ${scale(android.provider.Settings.Global.WINDOW_ANIMATION_SCALE)}, animator ${scale(android.provider.Settings.Global.ANIMATOR_DURATION_SCALE)}"
        }
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val installer = if (Build.VERSION.SDK_INT >= 30) {
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName ?: "none"
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(context.packageName) ?: "none"
            }
            out += "Installed: ${formatTimestamp(info.firstInstallTime / 1000)}, updated ${formatTimestamp(info.lastUpdateTime / 1000)}; installer $installer"
        }
        return out
    }

    /** What decides whether a widget keeps its pictures: screen size, the launcher's picture budget, and the icon files. */
    private fun widgetEnvReport(context: Context): List<String> {
        val out = mutableListOf<String>()
        val manager = android.appwidget.AppWidgetManager.getInstance(context)
        val dm = context.resources.displayMetrics
        val budgetMb = (dm.widthPixels.toLong() * dm.heightPixels * 4 * 3 / 2) shr 20
        out += "Picture budget per update: about $budgetMb MB"
        val providers = listOf(
            "Timer" to com.snkb.chieftimer.widget.ChiefWidgetReceiver::class.java,
            "Road to max" to com.snkb.chieftimer.widget.RoadWidgetReceiver::class.java,
            "Roadmap" to com.snkb.chieftimer.widget.RoadmapWidgetReceiver::class.java,
            "Overview" to com.snkb.chieftimer.widget.OverviewWidgetReceiver::class.java,
            "Next free" to com.snkb.chieftimer.widget.NextFreeWidgetReceiver::class.java,
            "Clan war" to com.snkb.chieftimer.widget.WarWidgetReceiver::class.java,
            "Ranked" to com.snkb.chieftimer.widget.RankedWidgetReceiver::class.java,
        )
        out += "Placed: " + providers.joinToString(", ") { (n, c) ->
            "$n ${runCatching { manager.getAppWidgetIds(android.content.ComponentName(context, c)).size }.getOrDefault(-1)}"
        }
        runCatching {
            val icons = WidgetIcons.get(context)
            val remote = java.io.File(context.filesDir, "remote_icons").list()?.size ?: 0
            out += "Icon files: ${icons.available.size} available, $remote downloaded"
        }
        runCatching {
            val bmp = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
            bmp.recycle()
            out += "Bitmap test: ok"
        }.onFailure { out += "Bitmap test: FAILED (${it.javaClass.simpleName})" }
        return out
    }

    /** Settings that commonly stop timers and alerts, checked right now. */
    fun health(context: Context, state: AppState): List<HealthCheck> {
        val iconCount = runCatching { WidgetIcons.get(context).available.size }.getOrDefault(0)
        val battery = runCatching {
            context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
        }.getOrDefault(false)
        return listOf(
            HealthCheck("Saved village", state.export != null, if (state.export == null) "paste your export first" else ""),
            HealthCheck("Notifications allowed", Notifier.allowed(context), "finish alerts need this"),
            HealthCheck("Exact alarms allowed", WidgetAlarm.canScheduleExact(context), "alerts may be late without it"),
            HealthCheck("Battery: not restricted", battery, "restricted apps can stop updating"),
            HealthCheck("Icons bundled", iconCount > 0, "$iconCount files"),
        )
    }

    /** A plain-text summary for a GitHub issue. It never includes the player tag or name. */
    fun build(context: Context, state: AppState, model: WidgetModel, log: SyncLog, now: Long): String = buildString {
        appendLine("Chief Timer diagnostic report")
        appendLine("App: ${appVersion(context)}")
        appendLine("Font: ${com.snkb.chieftimer.ui.theme.AppFontStore.get(context).key}")
        appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("System: ${Build.DISPLAY}")
        runCatching {
            val home = context.packageManager.resolveActivity(
                android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME),
                android.content.pm.PackageManager.MATCH_DEFAULT_ONLY,
            )?.activityInfo?.packageName
            if (home != null) appendLine("Launcher: $home")
        }
        appendLine("Time: ${formatTimestamp(now)}")
        appendLine()
        runCatching { deviceReport(context) }.getOrNull()?.let { lines ->
            appendLine("Device state")
            lines.forEach { appendLine("  $it") }
            appendLine()
        }
        appendLine("Health")
        health(context, state).forEach { appendLine("  ${if (it.ok) "OK  " else "FAIL"} ${it.label}${if (it.detail.isNotEmpty() && !it.ok) " (${it.detail})" else ""}") }
        appendLine("  Clock Tower chip: ${if (ClockTowerTracking.enabled(context)) "on" else "off"}, alert: ${if (ClockTowerTracking.alertEnabled(context)) "on" else "off"}")
        appendLine()
        appendLine("Widgets")
        val count = runCatching { WidgetUpdater.widgetIds(context).size + RoadWidgetUpdater.ids(context).size + com.snkb.chieftimer.widget.RoadmapWidgetUpdater.ids(context).size }.getOrDefault(-1)
        appendLine("  placed: $count")
        runCatching { widgetEnvReport(context) }.getOrNull()?.forEach { appendLine("  $it") }
        runCatching { widgetSizeReport(context, state) }.getOrNull()?.lines()?.filter { it.isNotBlank() }?.forEach { appendLine("  $it") }
        runCatching {
            val fmt = java.text.SimpleDateFormat("dd.MM.yyyy, HH:mm:ss", java.util.Locale.getDefault())
            WidgetUpdater.widgetIds(context).forEach { id ->
                val drawn = com.snkb.chieftimer.widget.WidgetRenderer.lastDrawn[id]?.let { fmt.format(java.util.Date(it)) } ?: "not since the app started"
                val path = com.snkb.chieftimer.widget.WidgetRenderer.listPaths[id] ?: "unknown"
                appendLine("  Widget #$id: last drawn $drawn · $path")
            }
        }
        appendLine()
        runCatching {
            // Game version and safe clipboard metadata (length and first char only, never contents).
            val game = try {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo("com.supercell.clashofclans", 0).versionName
            } catch (_: Throwable) { null }
            val userId = android.os.Process.myUid() / 100000
            val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                .primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
            appendLine("Clash of Clans")
            appendLine("  Game: ${game?.let { "installed ($it)" } ?: "not visible to this app"}; this app runs as user $userId" + if (userId != 0) " (not the main user)" else "")
            appendLine("  Clipboard now: " + when {
                clip == null -> "empty or not readable from here"
                else -> "${clip.length} characters, " + if (clip.trimStart().startsWith("{")) "starts like a village export" else "does not start like a village export"
            })
            appendLine()
        }
        runCatching { Notifier.report(context) }.getOrNull()?.let { lines ->
            appendLine("Notifications")
            lines.forEach { appendLine("  $it") }
            appendLine()
        }
        appendLine("Village")
        val e = state.export
        if (e == null) appendLine("  none saved") else {
            appendLine("  Town Hall: ${e.townHallLevel ?: "?"}, jobs: ${e.jobs.size}, copied: ${formatTimestamp(e.timestamp)}")
            val boosts = listOfNotNull(
                e.builderBoostRemaining?.let { "builder potion ${it}s" },
                e.labBoostRemaining?.let { "research potion ${it}s" },
                e.petBoostRemaining?.let { "pet potion ${it}s" },
                e.builderBiteRemaining?.let { "builder bite ${it}s" },
                e.studySoupRemaining?.let { "study soup ${it}s" },
                e.clockTowerLevel?.let { "clock tower L$it" },
                e.clockTowerBoostRemaining?.let { "clock tower boost ${it}s" },
                e.clockTowerCooldownRemaining?.let { "clock tower cooldown ${it}s" },
            )
            appendLine("  Detected: ${if (boosts.isEmpty()) "no boosts" else boosts.joinToString(", ")}")
        }
        appendLine()
        appendLine("Row icons (name -> data ids, level -> file)")
        val icons = WidgetIcons.get(context)
        (model.builderRows + model.labRows + listOf(model.petRow) + model.bbRows + listOfNotNull(model.starLabRow)).forEach { r ->
            val decoded = runCatching { r.iconIds.firstNotNullOfOrNull { icons.bitmapForLevel(it, r.iconLevel, 48) } != null }.getOrDefault(false)
            appendLine("  ${r.name}: ${r.iconIds} L${r.iconLevel ?: "-"} -> ${icons.fileFor(r.iconIds, r.iconLevel) ?: "none"}, drawn: ${if (decoded) "yes" else "NO"}")
        }
        appendLine()
        appendLine("Widget text")
        val pName = model.playerName.takeIf { it.isNotBlank() }
        val pTag = e?.tag ?: model.accountTag.takeIf { it.isNotBlank() }
        val previewLines = widgetPreview(model).lines()
        val sanitizedPreview = previewLines.mapIndexed { idx, line ->
            if (idx == 0 && line.endsWith("   [Sync]") && line != "Chief Timer   [Sync]") {
                "Chief Timer   [Sync]"
            } else {
                redactPersonalData(line, playerName = pName, playerTag = pTag)
            }
        }
        sanitizedPreview.forEach { appendLine("  $it") }
        appendLine()
        appendLine("Recent activity (newest first)")
        if (log.entries.isEmpty()) appendLine("  none")
        log.entries.take(LOG_LINES).forEach {
            appendLine("  ${redactPersonalData(it.line(), playerName = pName, playerTag = pTag)}")
        }
        appendLine()
        appendLine("Last crash")
        val crash = CrashReporter.lastReport(context)
        if (crash == null) appendLine("  none saved")
        else crash.lines().take(CRASH_LINES).forEach {
            appendLine("  ${redactPersonalData(it, playerName = pName, playerTag = pTag)}")
        }
    }
}
