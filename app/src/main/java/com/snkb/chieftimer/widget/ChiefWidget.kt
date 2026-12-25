package com.snkb.chieftimer.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.snkb.chieftimer.core.AccountSettings
import com.snkb.chieftimer.core.AppSettings
import com.snkb.chieftimer.core.Finish
import com.snkb.chieftimer.core.FinishNotices
import com.snkb.chieftimer.core.RowKind
import com.snkb.chieftimer.core.WidgetActions
import com.snkb.chieftimer.core.WidgetModelBuilder
import com.snkb.chieftimer.core.WidgetRow
import com.snkb.chieftimer.core.WidgetSchedule
import com.snkb.chieftimer.data.Names
import com.snkb.chieftimer.data.StateRepository
import com.snkb.chieftimer.data.Times
import com.snkb.chieftimer.data.WidgetTexts
import com.snkb.chieftimer.notify.LiveCountdownService
import com.snkb.chieftimer.notify.Notifier
import com.snkb.chieftimer.R
import com.snkb.chieftimer.sync.GoldPassStore
import com.snkb.chieftimer.sync.LiveUpdateAlert
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The home-screen widget, drawn with plain RemoteViews (not Glance) so it can use the Lilita One
 * font, Chronometer countdowns, progress bars and the design's drawables.
 * The class name is unchanged from the Glance version so a placed widget keeps working.
 *
 * Also the app's single broadcast entry point: widget button taps (step 5), the redraw and
 * finish alarms, and boot / app update / clock change, which all end in [WidgetUpdater.updateAll].
 */
class ChiefWidgetReceiver : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        WidgetReceiverDispatch.refresh(this, context, "widget")

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        WidgetReceiverDispatch.refresh(this, context, "widget")

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        WidgetReceiverDispatch.runAsync(this) {
            val repo = StateRepository(context.applicationContext)
            for (id in appWidgetIds) {
                repo.removeWidgetAccount(id)
                WidgetStack.forget(context.applicationContext, id)
                WidgetGlass.forget(context.applicationContext, id)
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, ACTION_QUICKBOOT,
            -> WidgetReceiverDispatch.refresh(this, context, "system")
            else -> super.onReceive(context, intent)
        }
    }

    override fun onDisabled(context: Context) = WidgetAlarm.cancelRedraw(context)

    companion object {
        const val ACTION_TICK = "com.snkb.chieftimer.WIDGET_TICK"
        const val ACTION_FINISH = "com.snkb.chieftimer.JOB_FINISH"
        const val ACTION_TAP = "com.snkb.chieftimer.WIDGET_TAP"
        const val ACTION_DISMISS_LIVE = "com.snkb.chieftimer.DISMISS_LIVE"
        const val ACTION_SWITCH_ACCOUNT = "com.snkb.chieftimer.SWITCH_ACCOUNT"
        const val ACTION_SWITCH_ROAD_ACCOUNT = "com.snkb.chieftimer.SWITCH_ROAD_ACCOUNT"
        const val ACTION_SWITCH_ROADMAP_ACCOUNT = "com.snkb.chieftimer.SWITCH_ROADMAP_ACCOUNT"
        const val EXTRA_ACCOUNT_TAG = "accountTag"
        const val EXTRA_JOB_KEY = "jobKey"
        const val EXTRA_FINISH_AT = "finishAt"
        const val EXTRA_WIDGET_ID = AppWidgetManager.EXTRA_APPWIDGET_ID
        /** Some ROMs send this instead of BOOT_COMPLETED after a fast reboot. */
        const val ACTION_QUICKBOOT = "android.intent.action.QUICKBOOT_POWERON"
    }
}

/**
 * Unexported receiver dedicated to internal widget taps, scheduled alarms, and Live Update dismissal
 * so external apps cannot forge internal state mutations via the exported AppWidgetProvider.
 */
class WidgetInternalReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ChiefWidgetReceiver.ACTION_TICK -> WidgetReceiverDispatch.refresh(this, context, "widget")
            ChiefWidgetReceiver.ACTION_FINISH -> WidgetReceiverDispatch.refresh(this, context, "alarm")
            WinterVillageWorker.ACTION_WINTER_END -> {
                WidgetReceiverDispatch.runAsync(this) {
                    runCatching { com.snkb.chieftimer.sync.SyncRunner.refreshWidgets(context.applicationContext, "winter") }
                    runCatching { RoadWidgetUpdater.updateAll(context.applicationContext, force = true) }
                    runCatching { RoadmapWidgetUpdater.updateAll(context.applicationContext, force = true) }
                    runCatching { NextFreeWidgetUpdater.updateAll(context.applicationContext, force = true) }
                    runCatching { NextStackUpdater.updateAll(context.applicationContext, force = true) }
                    runCatching { WarWidgetUpdater.updateAll(context.applicationContext, force = true) }
                    runCatching { RankedWidgetUpdater.updateAll(context.applicationContext, force = true) }
                }
            }
            ChiefWidgetReceiver.ACTION_TAP -> {
                val action = intent.data?.pathSegments?.getOrNull(0)
                if (action == com.snkb.chieftimer.core.WidgetActions.OPEN) {
                    val tag = intent.data?.getQueryParameter("account")
                    runCatching { context.startActivity(WidgetRenderer.openAppActivityIntent(context, tag)) }
                } else {
                    WidgetReceiverDispatch.tap(this, context, intent)
                }
            }
            ChiefWidgetReceiver.ACTION_SWITCH_ACCOUNT -> WidgetReceiverDispatch.switchAccount(this, context, intent)
            ChiefWidgetReceiver.ACTION_SWITCH_ROAD_ACCOUNT -> WidgetReceiverDispatch.switchRoadAccount(this, context, intent)
            ChiefWidgetReceiver.ACTION_SWITCH_ROADMAP_ACCOUNT -> WidgetReceiverDispatch.switchRoadmapAccount(this, context, intent)
            WarWidgetReceiver.ACTION_SWITCH_WAR_ACCOUNT -> WidgetReceiverDispatch.switchWarAccount(this, context, intent)
            RankedWidgetReceiver.ACTION_SWITCH_RANKED_ACCOUNT -> WidgetReceiverDispatch.switchRankedAccount(this, context, intent)
            com.snkb.chieftimer.online.OnlineRefresher.ACTION_ONLINE_REFRESH -> {
                WidgetReceiverDispatch.runAsync(this) {
                    withTimeoutOrNull(8_000L) {
                        runCatching { com.snkb.chieftimer.online.OnlineRefresher.run(context.applicationContext, "widget") }
                    }
                }
            }
            com.snkb.chieftimer.online.OnlineRefresher.ACTION_WAR_REMINDER -> {
                WidgetReceiverDispatch.runAsync(this) {
                    withTimeoutOrNull(8_000L) {
                        runCatching { com.snkb.chieftimer.online.OnlineRefresher.checkWarReminders(context.applicationContext) }
                    }
                }
            }
            ChiefWidgetReceiver.ACTION_DISMISS_LIVE -> {
                val tag = intent.getStringExtra(ChiefWidgetReceiver.EXTRA_ACCOUNT_TAG)
                val key = intent.getStringExtra(ChiefWidgetReceiver.EXTRA_JOB_KEY)
                val fin = intent.getLongExtra(ChiefWidgetReceiver.EXTRA_FINISH_AT, 0L)
                if (!tag.isNullOrBlank() && !key.isNullOrBlank() && fin > 0L) {
                    LiveUpdateAlert.dismissJob(context, tag, key, fin)
                    LiveCountdownService.onJobDismissed(context)
                }
                WidgetReceiverDispatch.refresh(this, context, "dismiss_live")
            }
        }
    }
}

internal object WidgetReceiverDispatch {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun refresh(receiver: BroadcastReceiver, context: Context, source: String) =
        runAsync(receiver) { WidgetUpdater.updateAll(context, source) }

    /** A widget button: `chieftimer://tap/<action>/<arg>?account=<tag>`. Saved, logged, then redrawn at once. */
    fun tap(receiver: BroadcastReceiver, context: Context, intent: Intent) {
        val segments = intent.data?.pathSegments.orEmpty()
        val action = segments.getOrNull(0) ?: return
        val arg = segments.getOrNull(1) ?: return
        val accountTag = intent.data?.getQueryParameter("account")
        runAsync(receiver) {
            val app = context.applicationContext
            val repo = StateRepository(app)
            try {
                val accounts = repo.accounts.first()
                val selected = repo.selectedAccountTag.first()
                val tag = accountTag ?: selected ?: accounts.firstOrNull()?.tag ?: return@runAsync
                val settings = repo.getAccountSettings(tag)
                val now = System.currentTimeMillis() / 1000
                repo.updateAccountState(tag) { before ->
                    WidgetActions.apply(before, action, arg, now, settings.boosts)
                }
                repo.log("tap", null, "Tap on $tag: $action/$arg")
            } catch (t: Throwable) {
                repo.log("tap", false, "Tap failed: ${t.javaClass.simpleName}: ${t.message}")
            }
            WidgetUpdater.updateAll(app, "tap")
        }
    }

    /** Cycles one placed widget to the next synced account and redraws it immediately. */
    fun switchAccount(receiver: BroadcastReceiver, context: Context, intent: Intent) {
        val widgetId = intent.getIntExtra(ChiefWidgetReceiver.EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        runAsync(receiver) {
            val app = context.applicationContext
            val repo = StateRepository(app)
            val nextTag = repo.cycleWidgetAccount(widgetId)
            if (nextTag != null) {
                repo.log("widget", null, "Widget #$widgetId switched to $nextTag")
                WidgetUpdater.updateAll(app, "switch")
            }
        }
    }

    /** Cycles one placed Road to max widget to the next synced account and redraws it immediately. */
    fun switchRoadAccount(receiver: BroadcastReceiver, context: Context, intent: Intent) {
        val widgetId = intent.getIntExtra(ChiefWidgetReceiver.EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        runAsync(receiver) {
            val app = context.applicationContext
            val repo = StateRepository(app)
            val nextTag = repo.cycleWidgetAccount(widgetId)
            if (nextTag != null) {
                repo.log("road_widget", null, "Road widget #$widgetId switched to $nextTag")
                RoadWidgetUpdater.updateAll(app, force = true)
            }
        }
    }

    /** Cycles one placed Roadmap widget to the next synced account and redraws it immediately. */
    fun switchRoadmapAccount(receiver: BroadcastReceiver, context: Context, intent: Intent) {
        val widgetId = intent.getIntExtra(ChiefWidgetReceiver.EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        runAsync(receiver) {
            val app = context.applicationContext
            val repo = StateRepository(app)
            val nextTag = repo.cycleWidgetAccount(widgetId)
            if (nextTag != null) {
                repo.log("roadmap_widget", null, "Roadmap widget #$widgetId switched to $nextTag")
                RoadmapWidgetUpdater.updateAll(app, force = true)
            }
        }
    }

    fun switchWarAccount(receiver: BroadcastReceiver, context: Context, intent: Intent) {
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        runAsync(receiver) {
            val app = context.applicationContext
            val repo = StateRepository(app)
            val nextTag = repo.cycleWidgetAccount(widgetId)
            if (nextTag != null) {
                repo.log("war_widget", null, "War widget #$widgetId switched to $nextTag")
                WarWidgetUpdater.updateAll(app, force = true)
            }
        }
    }

    fun switchRankedAccount(receiver: BroadcastReceiver, context: Context, intent: Intent) {
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        runAsync(receiver) {
            val app = context.applicationContext
            val repo = StateRepository(app)
            val nextTag = repo.cycleWidgetAccount(widgetId)
            if (nextTag != null) {
                repo.log("ranked_widget", null, "Ranked widget #$widgetId switched to $nextTag")
                RankedWidgetUpdater.updateAll(app, force = true)
            }
        }
    }

    fun runAsync(receiver: BroadcastReceiver, block: suspend () -> Unit) {
        val pending = receiver.goAsync()
        scope.launch {
            try {
                block()
            } finally {
                pending.finish()
            }
        }
    }
}

object WidgetUpdater {

    /** The model one placed widget shows right now (also used by the scrolling list's service), or null with no data. */
    suspend fun modelFor(context: Context, id: Int): Pair<com.snkb.chieftimer.core.WidgetModel, Boolean> {
        val app = context.applicationContext
        val repo = StateRepository(app)
        val accounts = repo.accounts.first()
        val tag = repo.getWidgetAccount(id) ?: repo.selectedAccountTag.first() ?: accounts.firstOrNull()?.tag
        val state = if (tag != null) repo.getAccountState(tag) else repo.currentState()
        val acctSettings = if (tag != null) repo.getAccountSettings(tag) else AccountSettings()
        val global = repo.currentSettings()
        val settings = AppSettings(
            totalBuildersOverride = acctSettings.totalBuildersOverride,
            boosts = acctSettings.boosts,
            notificationsEnabled = global.notificationsEnabled,
            liveCountdown = global.liveCountdown,
            playerName = acctSettings.playerName,
            widgetTimeFormat = global.widgetTimeFormat,
            townHallTheme = acctSettings.townHallTheme,
        )
        val model = WidgetModelBuilder.build(
            state, settings, Names.get(app), Times.get(app), System.currentTimeMillis() / 1000, tag ?: "",
            repo.getWidgetTheme(id), WidgetTexts.get(app), GoldPassStore.reduction(app, tag),
        )
        return model to settings.liveCountdown
    }

    fun widgetIds(context: Context): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, ChiefWidgetReceiver::class.java))

    private val updateMutex = Mutex()
    @Volatile private var dirtyPending = false

    /**
     * Everything that follows a change or an alarm: posts "… free" notifications for jobs that just
     * finished across all accounts, re-renders every placed widget with its account's state, and schedules alarms.
     */
    suspend fun updateAll(context: Context, source: String): Int = withContext(Dispatchers.Default) {
        if (!updateMutex.tryLock()) {
            dirtyPending = true
            return@withContext 0
        }
        var total = 0
        try {
            do {
                dirtyPending = false
                total = runUpdatePass(context, source)
            } while (dirtyPending)
        } finally {
            updateMutex.unlock()
        }
        total
    }

    private suspend fun runUpdatePass(context: Context, source: String): Int {
        val app = context.applicationContext
        val repo = StateRepository(app)
        return try {
            val names = Names.get(app)
            val widgetText = WidgetTexts.get(app)
            val noticeText = WidgetTexts.noticeText(app)
            val nowMs = System.currentTimeMillis()
            val now = nowMs / 1000

            val accounts = repo.accounts.first()
            val selectedTag = repo.selectedAccountTag.first()
            val globalSettings = repo.currentSettings()

            val allFinishTimes = mutableListOf<Long>()
            val dueLiveItems = mutableListOf<Notifier.LiveCountdownItem>()
            val ctAlert = com.snkb.chieftimer.sync.ClockTowerTracking.alertEnabled(app)
            val idleAfter = com.snkb.chieftimer.sync.IdleAlert.afterSec(app)
            val bedtimeAlert = com.snkb.chieftimer.sync.SleepStore.alertEnabled(app)
            val sleepWindow = if (bedtimeAlert) com.snkb.chieftimer.sync.SleepStore.get(app) else null
            val zone = java.time.ZoneId.systemDefault()
            val liveLeadSec = if (globalSettings.notificationsEnabled) LiveUpdateAlert.leadSec(app) else null
            val lctx = com.snkb.chieftimer.locale.LanguageManager.wrap(app)
            val timesData = Times.get(app)

            val accountCache = HashMap<String, Pair<com.snkb.chieftimer.core.AppState, AccountSettings>>(accounts.size)
            val builtModels = HashMap<Pair<String, String>, com.snkb.chieftimer.core.WidgetModel>()

            for (acct in accounts) {
                var state = repo.getAccountState(acct.tag)
                val acctSettings = repo.getAccountSettings(acct.tag)
                accountCache[acct.tag] = state to acctSettings
                val settings = AppSettings(
                    totalBuildersOverride = acctSettings.totalBuildersOverride,
                    boosts = acctSettings.boosts,
                    notificationsEnabled = globalSettings.notificationsEnabled,
                    liveCountdown = globalSettings.liveCountdown,
                    playerName = acctSettings.playerName,
                    widgetTimeFormat = globalSettings.widgetTimeFormat,
                    townHallTheme = acctSettings.townHallTheme,
                )
                try {
                    val helperAlert = Notifier.helperAlerts(app)
                    val r = FinishNotices.check(
                        state, settings, names, now, ctAlert, idleAfter, noticeText,
                        homeAlerts = Notifier.homeAlerts(app), builderBaseAlerts = Notifier.builderBaseAlerts(app),
                        helperAlerts = helperAlert,
                    )
                    val fresh = r.notices.filter { it.jobKey !in state.notified }.toMutableList()
                    if (sleepWindow != null) {
                        val btNotice = FinishNotices.checkBedtimeReminder(state, settings, now, sleepWindow, zone, noticeText)
                        val sleepAt = sleepWindow.nextSleepStart(now, zone)
                        if (btNotice != null && !com.snkb.chieftimer.sync.SleepStore.wasNotifiedForSleep(app, acct.tag, sleepAt)) {
                            com.snkb.chieftimer.sync.SleepStore.markNotifiedForSleep(app, acct.tag, sleepAt)
                            fresh += btNotice
                        }
                    }
                    if (r.notified != state.notified) {
                        repo.updateAccountState(acct.tag) { st ->
                            st.copy(notified = r.notified)
                        }
                        state = state.copy(notified = r.notified)
                        accountCache[acct.tag] = state to acctSettings
                    }
                    if (fresh.isNotEmpty()) {
                        val acctMuted = com.snkb.chieftimer.notify.AccountMute.isMuted(app, acct.tag)
                        if (globalSettings.notificationsEnabled && !acctMuted) {
                            val jobArt = state.export?.jobs?.associate { job ->
                                job.key to (listOf(job.dataId) to job.targetLevel)
                            }.orEmpty()
                            val posted = Notifier.post(
                                app,
                                fresh,
                                acct.displayName,
                                acct.tag,
                                accounts.size > 1,
                                labLevel = state.export?.labLevel,
                                petHouseLevel = state.export?.ownedLevels?.get(1000068)?.maxOrNull(),
                                jobArt = jobArt,
                            )
                            repo.log(source, null, if (posted) "Notified (${acct.tag}): " + fresh.joinToString("; ") { it.title }
                                else "Not notified (notifications are blocked for the app): " + fresh.joinToString("; ") { it.title })
                        } else {
                            repo.log(source, null, "Finished (${acct.tag}, notifications off): " + fresh.joinToString("; ") { it.title })
                        }
                    }
                } catch (t: Throwable) {
                    repo.log(source, false, "Notification failed (${acct.tag}): ${t.javaClass.simpleName}: ${t.message}")
                }

                FinishNotices.alarmAt(state, settings, now, ctAlert, idleAfter, Notifier.helperAlerts(app))?.let { allFinishTimes.add(it) }
                if (sleepWindow != null) {
                    FinishNotices.nextBedtimeCheckAt(now, sleepWindow, zone)?.let { allFinishTimes.add(it) }
                }

                if (liveLeadSec != null && state.export != null && !com.snkb.chieftimer.notify.AccountMute.isMuted(app, acct.tag)) {
                    val gp = GoldPassStore.reduction(app, acct.tag)
                    val acctModel = builtModels.getOrPut(acct.tag to globalSettings.effectiveWidgetTheme) {
                        WidgetModelBuilder.build(
                            state, settings, names, timesData, now, acct.tag,
                            globalSettings.effectiveWidgetTheme, widgetText, gp,
                        )
                    }
                    fun collectLive(rows: List<WidgetRow>, catLabel: String, accentColor: Int) {
                        for (row in rows) {
                            val fin = row.finishAt ?: continue
                            if (row.kind != RowKind.RUNNING) continue
                            val jobKey = row.jobKey ?: row.label
                            val left = fin - now
                            if (left > Finish.GRACE_SEC && left <= liveLeadSec) {
                                if (!LiveUpdateAlert.isDismissed(app, acct.tag, jobKey, fin)) {
                                    dueLiveItems += Notifier.LiveCountdownItem(
                                        accountTag = acct.tag,
                                        accountName = acct.displayName,
                                        jobKey = jobKey,
                                        shortName = row.name,
                                        label = row.label,
                                        categoryTitle = catLabel,
                                        finishAt = fin,
                                        capturedLeftSec = left,
                                        progress = row.progress,
                                        iconIds = row.iconIds,
                                        iconLevel = row.iconLevel,
                                        accentColor = accentColor,
                                    )
                                }
                            } else if (fin - liveLeadSec > now) {
                                // Wake up right when this upgrade enters the Live Notification countdown window
                                allFinishTimes.add(fin - liveLeadSec)
                            }
                        }
                    }
                    val buildersCat = "${lctx.getString(R.string.filter_builders)} (${acctModel.buildersBusy}/${acctModel.buildersTotal})"
                    collectLive(acctModel.builderRows, buildersCat, Notifier.LIVE_PILL_ORANGE)
                    collectLive(acctModel.labRows, lctx.getString(R.string.filter_lab), Notifier.LIVE_PILL_ORANGE)
                    collectLive(listOf(acctModel.petRow), lctx.getString(R.string.filter_pets), Notifier.LIVE_PILL_ORANGE)
                    collectLive(acctModel.bbRows + listOfNotNull(acctModel.starLabRow), lctx.getString(R.string.filter_bb), Notifier.LIVE_PILL_ORANGE)
                }
            }

            runCatching { Notifier.syncLiveUpdates(app, dueLiveItems.sortedBy { it.finishAt }, accounts.size > 1) }

            WidgetAlarm.scheduleFinish(app, allFinishTimes.minOrNull()?.times(1000))

            // The Road to max widget only changes with the data, so it is redrawn here and needs no alarm.
            val forceRoad = source in setOf("config", "theme", "language", "app", "settings", "icons")
            runCatching { WidgetPreviews.update(app, globalSettings.effectiveWidgetTheme, force = forceRoad) }
            val roadCount = RoadWidgetUpdater.updateAll(app, force = forceRoad)
            val roadmapCount = runCatching { RoadmapWidgetUpdater.updateAll(app, force = forceRoad) }.getOrDefault(0)
            val overviewCount = runCatching { OverviewWidgetUpdater.updateAll(app) }.getOrDefault(0)
            val nextFreeCount = runCatching { NextFreeWidgetUpdater.updateAll(app, force = forceRoad) }.getOrDefault(0)
            val nextStackCount = runCatching { NextStackUpdater.updateAll(app, force = forceRoad) }.getOrDefault(0)

            val manager = AppWidgetManager.getInstance(app)
            val ids = widgetIds(app)
            val nextUpdates = mutableListOf<Long>()
            NextFreeWidgetUpdater.pendingEdge?.let { nextUpdates.add(it) }
            NextStackUpdater.pendingEdge?.let { nextUpdates.add(it) }
            if (ids.isEmpty()) {
                if (nextUpdates.isNotEmpty()) {
                    WidgetAlarm.scheduleRedraw(app, nextUpdates.minOrNull(), wakeup = false)
                } else {
                    WidgetAlarm.cancelRedraw(app)
                }
                return roadCount + roadmapCount + overviewCount + nextFreeCount + nextStackCount
            }

            val renderer = WidgetRenderer(app)
            val fallbackTag = selectedTag ?: accounts.firstOrNull()?.tag

            for (id in ids) {
                val tag = repo.getWidgetAccount(id) ?: fallbackTag
                val (state, acctSettings) = if (tag != null) {
                    accountCache[tag] ?: (repo.getAccountState(tag) to repo.getAccountSettings(tag)).also {
                        accountCache[tag] = it
                    }
                } else {
                    repo.currentState() to AccountSettings()
                }
                val settings = AppSettings(
                    totalBuildersOverride = acctSettings.totalBuildersOverride,
                    boosts = acctSettings.boosts,
                    notificationsEnabled = globalSettings.notificationsEnabled,
                    liveCountdown = globalSettings.liveCountdown,
                    playerName = acctSettings.playerName,
                    widgetTimeFormat = globalSettings.widgetTimeFormat,
                    townHallTheme = acctSettings.townHallTheme,
                )

                val theme = repo.getWidgetTheme(id)
                val model = builtModels.getOrPut((tag ?: "") to theme) {
                    WidgetModelBuilder.build(state, settings, names, timesData, now, tag ?: "", theme, widgetText, GoldPassStore.reduction(app, tag))
                }
                val style = repo.getWidgetStyle(id)
                val multi = accounts.size > 1 && WidgetStack.enabled(app, id)
                try {
                    manager.updateAppWidget(id, renderer.render(model, settings.liveCountdown, manager.getAppWidgetOptions(id), style, id, multi))
                } catch (e: RuntimeException) {
                    // Rows embedded in the widget (Android 17) were too big to send: use the list service instead.
                    if (!renderer.embedItems) throw e
                    renderer.embedItems = false
                    repo.log(source, false, "Embedded widget rows failed (${e.javaClass.simpleName}); using the list service")
                    manager.updateAppWidget(id, renderer.render(model, settings.liveCountdown, manager.getAppWidgetOptions(id), style, id, multi))
                }
                WidgetRenderer.lastDrawn[id] = System.currentTimeMillis()
                if (Build.VERSION.SDK_INT < 36 || !renderer.embedItems) {
                    manager.notifyAppWidgetViewDataChanged(id, com.snkb.chieftimer.R.id.list)
                }

                WidgetSchedule.nextUpdateMs(model, nowMs, settings.liveCountdown)?.let { nextUpdates.add(it) }
            }
            val anyStaticOnly = ids.isNotEmpty() && !globalSettings.liveCountdown
            WidgetAlarm.scheduleRedraw(app, nextUpdates.minOrNull(), wakeup = !anyStaticOnly)
            ids.size + roadCount + roadmapCount + overviewCount + nextFreeCount
        } catch (t: Throwable) {
            repo.log(source, false, "Widget refresh failed: ${t.javaClass.simpleName}: ${t.message}")
            -1
        }
    }
}

object WidgetAlarm {
    private const val SLACK_MS = 250L
    private const val MIN_DELAY_MS = 1_000L

    private fun intent(context: Context, action: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        context, code,
        Intent(context, WidgetInternalReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
    }

    fun scheduleRedraw(context: Context, atMs: Long?, wakeup: Boolean = true) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = intent(context, ChiefWidgetReceiver.ACTION_TICK, 1)
        if (atMs == null) return am.cancel(pi)
        val at = maxOf(atMs + SLACK_MS, System.currentTimeMillis() + MIN_DELAY_MS)
        val alarmType = if (wakeup) AlarmManager.RTC_WAKEUP else AlarmManager.RTC
        try {
            if (wakeup) {
                if (canScheduleExact(context)) am.setExactAndAllowWhileIdle(alarmType, at, pi)
                else am.setAndAllowWhileIdle(alarmType, at, pi)
            } else {
                am.setAndAllowWhileIdle(alarmType, at, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(alarmType, at, pi)
        }
    }

    fun scheduleFinish(context: Context, atMs: Long?) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = intent(context, ChiefWidgetReceiver.ACTION_FINISH, 2)
        if (atMs == null) return am.cancel(pi)
        val at = maxOf(atMs + SLACK_MS, System.currentTimeMillis() + MIN_DELAY_MS)
        try {
            if (canScheduleExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun cancelRedraw(context: Context) = scheduleRedraw(context, null)
}
