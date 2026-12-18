package com.snkb.chieftimer.online

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.snkb.chieftimer.data.StateRepository
import com.snkb.chieftimer.notify.Notifier
import com.snkb.chieftimer.widget.WidgetAlarm
import com.snkb.chieftimer.widget.WidgetInternalReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Optional periodic & on-demand refresh for War, CWL, and Ranked data via [CocClient].
 * When no API key is saved, nothing is scheduled and zero network calls are ever made.
 */
object OnlineRefresher {
    private const val JOB_ID = 4203
    private const val WAR_ALARM_CODE = 4202
    const val ACTION_WAR_REMINDER = "com.snkb.chieftimer.ACTION_WAR_REMINDER"
    const val ACTION_ONLINE_REFRESH = "com.snkb.chieftimer.ACTION_ONLINE_REFRESH"

    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val steps: List<OnlineSync.OnlineStep> = listOf(RankedStep, WarStep, ClanStep)

    fun schedule(context: Context, minutes: Int) {
        val app = context.applicationContext
        val js = app.getSystemService(JobScheduler::class.java) ?: return
        val intervalMs = minutes.coerceAtLeast(15) * 60_000L
        if (js.getPendingJob(JOB_ID)?.intervalMillis == intervalMs) return
        val info = JobInfo.Builder(JOB_ID, ComponentName(app, OnlineRefreshJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(intervalMs)
            .setPersisted(true)
            .build()
        js.schedule(info)
    }

    suspend fun applyKeyState(context: Context) = withContext(Dispatchers.Default) {
        val app = context.applicationContext
        if (OnlinePrefsStore.hasApiKey(app)) {
            val mins = runCatching { StateRepository(app).currentSettings().onlineRefreshMinutes }.getOrDefault(30)
            schedule(app, mins)
        } else {
            runCatching { app.getSystemService(JobScheduler::class.java)?.cancel(JOB_ID) }
            scheduleWarReminder(app, null)
        }
    }

    fun refreshNow(context: Context, reason: String) {
        val app = context.applicationContext
        if (!OnlinePrefsStore.hasApiKey(app)) return
        scope.launch { runCatching { run(app, reason) } }
    }

    suspend fun refreshIfStale(context: Context, reason: String) = withContext(Dispatchers.Default) {
        val app = context.applicationContext
        if (!OnlinePrefsStore.hasApiKey(app)) return@withContext
        val now = System.currentTimeMillis() / 1000
        val online = OnlinePrefsStore.load(app)
        val tags = StateRepository(app).accounts.first().map { it.tag }
        if (tags.any { online.of(it).isStale(now) }) {
            run(app, reason)
        }
    }

    suspend fun run(context: Context, reason: String): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            val app = context.applicationContext
            if (!OnlinePrefsStore.hasApiKey(app)) return@withLock true
        val repo = StateRepository(app)
        val accounts = repo.accounts.first()
        if (accounts.isEmpty()) return@withLock true
        val client = CocClient(key = { OnlinePrefsStore.apiKey(app) })
        var ok = true
        val lines = mutableListOf<String>()
        for (acct in accounts) {
            val tag = acct.tag
            val now = System.currentTimeMillis() / 1000
            val prev = OnlinePrefsStore.load(app).of(tag)
            val r = OnlineSync.refresh(client, tag, prev, now, steps)
            OnlinePrefsStore.update(app) { store ->
                val latest = store.of(tag)
                val notified = (latest.warNotified + r.cache.warNotified).distinct().takeLast(20)
                store.copy(byTag = store.byTag + (tag to r.cache.copy(warNotified = notified)))
            }
            if (r.error != null) ok = false
            lines += "$tag: " + (r.error?.short ?: "ok") +
                r.notes.joinToString(", ", " (", ")").takeIf { r.notes.isNotEmpty() }.orEmpty()
            runCatching {
                RankedView.build("", r.cache, true, now).stats?.let {
                    TierIcons.ensure(app, it.tierId, it.tierIconUrl)
                }
            }
        }
        checkWarReminders(app, allowRefresh = false)
        repo.log("online", ok, "Online refresh ($reason): " + lines.joinToString("; "))
        refreshOnlineWidgets(app)
        ok
    }
    }

    suspend fun checkWarReminders(app: Context, allowRefresh: Boolean = true) {
        if (!OnlinePrefsStore.hasApiKey(app) || !OnlinePrefsStore.warReminderEnabled(app)) {
            scheduleWarReminder(app, null)
            return
        }
        val repo = StateRepository(app)
        val accounts = repo.accounts.first()
        val names = accounts
            .filterNot { com.snkb.chieftimer.notify.AccountMute.isMuted(app, it.tag) }
            .associate { it.tag to it.displayName }
        val now = System.currentTimeMillis() / 1000
        val store = OnlinePrefsStore.load(app)
        val res = WarNotices.check(store, names, now)
        if (res.notices.isNotEmpty()) {
            OnlinePrefsStore.update(app) { res.store }
            val global = repo.currentSettings()
            if (global.notificationsEnabled) {
                Notifier.post(app, res.notices, null, null, accounts.size > 1)
            }
        } else if (res.refresh && allowRefresh) {
            run(app, "war_reminder")
            return
        }
        scheduleWarReminder(app, WarNotices.alarmAt(OnlinePrefsStore.load(app), names.keys, now))
    }

    fun scheduleWarReminder(context: Context, atSec: Long?) {
        val ctx = context.applicationContext
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            ctx,
            WAR_ALARM_CODE,
            Intent(ctx, WidgetInternalReceiver::class.java).setAction(ACTION_WAR_REMINDER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (atSec == null) {
            am.cancel(pi)
            return
        }
        val atMs = atSec * 1000L
        try {
            if (WidgetAlarm.canScheduleExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
        }
    }

    suspend fun refreshOnlineWidgets(app: Context) {
        runCatching { com.snkb.chieftimer.widget.WarWidgetUpdater.updateAll(app, force = true) }
        runCatching { com.snkb.chieftimer.widget.RankedWidgetUpdater.updateAll(app, force = true) }
    }
}

class OnlineRefreshJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        running?.cancel()
        running = scope.launch {
            try {
                OnlineRefresher.run(applicationContext, "periodic")
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
