@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.snkb.chieftimer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.snkb.chieftimer.MainActivity
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.AccountSettings
import com.snkb.chieftimer.core.AppSettings
import com.snkb.chieftimer.core.Countdown
import com.snkb.chieftimer.core.RowKind
import com.snkb.chieftimer.core.WidgetModel
import com.snkb.chieftimer.core.WidgetModelBuilder
import com.snkb.chieftimer.core.WinterVillage
import com.snkb.chieftimer.data.Names
import com.snkb.chieftimer.data.StateRepository
import com.snkb.chieftimer.data.Times
import com.snkb.chieftimer.data.WidgetTexts
import com.snkb.chieftimer.locale.LanguageManager
import com.snkb.chieftimer.sync.GoldPassStore
import com.snkb.chieftimer.ui.Clash3DButton
import com.snkb.chieftimer.ui.ClashButtonStyle
import com.snkb.chieftimer.ui.ClashOutlinedText
import com.snkb.chieftimer.ui.TavernStoneCard
import com.snkb.chieftimer.ui.TavernWoodBanner
import com.snkb.chieftimer.ui.ThemeSelectorGrid
import com.snkb.chieftimer.ui.rememberStoneBrush
import com.snkb.chieftimer.ui.theme.AppFontStore
import com.snkb.chieftimer.ui.theme.ChiefThemeMode
import com.snkb.chieftimer.ui.theme.ChiefTimerTheme
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGold
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Mini 1×1 / 2×1 widget showing the single soonest-finishing upgrade across builders, lab, and pets. */
class NextFreeWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) =
        refresh(context)

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) =
        refresh(context)

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val repo = StateRepository(context.applicationContext)
        WidgetReceiverDispatch.runAsync(this) {
            runCatching {
                appWidgetIds.forEach {
                    repo.removeWidgetAccount(it)
                    NextWidgetSources.clear(context.applicationContext, it)
                }
            }
        }
    }

    private fun refresh(context: Context) {
        WidgetReceiverDispatch.runAsync(this) {
            NextFreeWidgetUpdater.updateAll(context.applicationContext, force = true)
        }
    }
}

/** Categories a Next Free widget can watch: builders, Lab, Pets, and Builder Base. */
object NextWidgetSources {
    val KEYS = listOf("builders", "lab", "pets", "bb")
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("next_widget", Context.MODE_PRIVATE)
    fun get(c: Context, id: Int): Set<String> =
        prefs(c).getStringSet("sources_$id", null)?.filter { it in KEYS }?.toSet()?.takeIf { it.isNotEmpty() } ?: KEYS.toSet()
    fun set(c: Context, id: Int, sources: Set<String>) {
        val clean = sources.filter { it in KEYS }.toSet()
        prefs(c).edit().putStringSet("sources_$id", clean.ifEmpty { KEYS.toSet() }).apply()
    }
    fun getAll(c: Context, id: Int): Boolean = prefs(c).getBoolean("all_$id", false)
    fun setAll(c: Context, id: Int, all: Boolean) {
        prefs(c).edit().putBoolean("all_$id", all).apply()
    }
    fun clear(c: Context, id: Int) {
        prefs(c).edit().remove("sources_$id").remove("all_$id").apply()
    }
}

object NextFreeWidgetUpdater {
    fun ids(context: Context): IntArray = AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context, NextFreeWidgetReceiver::class.java))

    internal fun nextRow(
        model: WidgetModel,
        sources: Set<String> = NextWidgetSources.KEYS.toSet(),
    ): com.snkb.chieftimer.core.WidgetRow? {
        val activeSources = sources.ifEmpty { NextWidgetSources.KEYS.toSet() }
        return buildList {
            if ("builders" in activeSources) addAll(model.builderRows)
            if ("lab" in activeSources) addAll(model.labRows)
            if ("pets" in activeSources) add(model.petRow)
            if ("bb" in activeSources) {
                addAll(model.bbRows)
                model.starLabRow?.let { add(it) }
            }
        }.filter { it.kind == RowKind.RUNNING && it.finishAt != null }
            .minByOrNull { it.remaining }
    }

    @Volatile var pendingEdge: Long? = null
        private set

    private fun noteEdge(row: com.snkb.chieftimer.core.WidgetRow?, live: Boolean) {
        if (live || row?.finishAt == null) return
        val edge = com.snkb.chieftimer.core.WidgetSchedule.staticTextEdge(row.finishAt!!, System.currentTimeMillis() / 1000)?.times(1000) ?: return
        pendingEdge = pendingEdge?.let { minOf(it, edge) } ?: edge
    }

    suspend fun updateAll(context: Context, force: Boolean = false): Int {
        val app = context.applicationContext
        val widgetIds = ids(app)
        pendingEdge = null
        if (widgetIds.isEmpty()) return 0
        val manager = AppWidgetManager.getInstance(app)
        val repo = StateRepository(app)
        val renderer = WidgetRenderer(app)
        val accounts = repo.accounts.first()
        val global = repo.currentSettings()
        val names = Names.get(app)
        val times = Times.get(app)
        val texts = WidgetTexts.get(app)
        val now = System.currentTimeMillis() / 1000

        for (id in widgetIds) {
            runCatching {
                val multi = multiRows(app, id, renderer)
                if (multi != null) {
                    manager.updateAppWidget(id, multiShell(app, id, multi))
                    if (Build.VERSION.SDK_INT < 36) {
                        manager.notifyAppWidgetViewDataChanged(id, R.id.nf_list)
                    }
                    continue
                }
                val tag = repo.getWidgetAccount(id) ?: repo.selectedAccountTag.first() ?: accounts.firstOrNull()?.tag
                val state = if (tag != null) repo.getAccountState(tag) else repo.currentState()
                val acct = if (tag != null) repo.getAccountSettings(tag) else AccountSettings()
                val theme = repo.getWidgetTheme(id)
                val settings = AppSettings(
                    totalBuildersOverride = acct.totalBuildersOverride,
                    boosts = acct.boosts,
                    notificationsEnabled = global.notificationsEnabled,
                    liveCountdown = global.liveCountdown,
                    playerName = acct.playerName,
                    widgetTimeFormat = global.widgetTimeFormat,
                    townHallTheme = acct.townHallTheme,
                )
                val model = WidgetModelBuilder.build(
                    state, settings, names, times, now, tag ?: "",
                    theme, texts, GoldPassStore.reduction(app, tag),
                )
                val widthDp = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 70)
                val sources = NextWidgetSources.get(app, id)
                manager.updateAppWidget(id, render(app, renderer, model, global.liveCountdown, theme, widthDp >= 110, sources, id))
            }
        }
        return widgetIds.size
    }

    internal class MultiData(val theme: String, val rows: List<RemoteViews>)

    internal suspend fun multiRows(
        app: Context,
        id: Int,
        renderer: WidgetRenderer = WidgetRenderer(app),
    ): MultiData? {
        if (!NextWidgetSources.getAll(app, id)) return null
        val repo = StateRepository(app)
        val accounts = repo.accounts.first()
        if (accounts.size < 2) return null
        val global = repo.currentSettings()
        val names = Names.get(app)
        val times = Times.get(app)
        val texts = WidgetTexts.get(app)
        val theme = repo.getWidgetTheme(id)
        val sources = NextWidgetSources.get(app, id)
        val now = System.currentTimeMillis() / 1000L
        val opts = AppWidgetManager.getInstance(app).getAppWidgetOptions(id)
        val heightDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        val widthDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val showEnds = widthDp >= 260
        val rowDp = if (heightDp > 0) ((heightDp - 14f) / accounts.size).coerceIn(38f, 64f) else 44f

        val rows = accounts.map { acctMeta ->
            val state = repo.getAccountState(acctMeta.tag)
            val acct = repo.getAccountSettings(acctMeta.tag)
            val settings = AppSettings(
                totalBuildersOverride = acct.totalBuildersOverride,
                boosts = acct.boosts,
                notificationsEnabled = global.notificationsEnabled,
                liveCountdown = global.liveCountdown,
                playerName = acct.playerName,
                widgetTimeFormat = global.widgetTimeFormat,
                townHallTheme = acct.townHallTheme,
            )
            val model = WidgetModelBuilder.build(
                state, settings, names, times, now, acctMeta.tag,
                theme, texts, GoldPassStore.reduction(app, acctMeta.tag),
            )
            val row = nextRow(model, sources)
            noteEdge(row, global.liveCountdown)
            multiRow(app, renderer.palette(theme), acctMeta.displayName, model, row, global.liveCountdown, rowDp, showEnds)
        }
        return MultiData(theme, rows)
    }

    private fun multiShell(context: Context, id: Int, multi: MultiData): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_next_free_multi)
        val t = WidgetRenderer(context).palette(multi.theme)
        WidgetGlass.panel(context, rv, id, t.panel, panelId = R.id.nf_panel)
        val baseIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE
        val templatePi = PendingIntent.getActivity(context, id + 41_000, baseIntent, piFlags)
        rv.setPendingIntentTemplate(R.id.nf_list, templatePi)
        rv.setOnClickPendingIntent(
            R.id.nf_panel,
            PendingIntent.getActivity(
                context,
                id + 40_000,
                baseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        if (Build.VERSION.SDK_INT >= 36) {
            val items = RemoteViews.RemoteCollectionItems.Builder().setViewTypeCount(2).setHasStableIds(false)
            multi.rows.forEachIndexed { i, row -> items.addItem(i.toLong(), row) }
            rv.setRemoteAdapter(R.id.nf_list, items.build())
        } else {
            val adapter = Intent(context, NextFreeListService::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            adapter.data = Uri.parse(adapter.toUri(Intent.URI_INTENT_SCHEME))
            rv.setRemoteAdapter(R.id.nf_list, adapter)
        }
        return rv
    }

    private fun multiRow(
        context: Context,
        t: WidgetRenderer.Palette,
        accountName: String,
        model: WidgetModel,
        next: com.snkb.chieftimer.core.WidgetRow?,
        live: Boolean,
        rowDp: Float,
        showEnds: Boolean = false,
    ): RemoteViews {
        val ctx = LanguageManager.wrap(context)
        val r = RemoteViews(context.packageName, R.layout.widget_next_free_multi_row)
        r.setInt(R.id.nf_row, "setBackgroundResource", t.rowSlot)
        r.setInt(R.id.nf_icon_slot, "setBackgroundResource", t.iconSlot)
        if (Build.VERSION.SDK_INT >= 31) {
            r.setViewLayoutHeight(R.id.nf_row, rowDp, TypedValue.COMPLEX_UNIT_DIP)
        }
        r.setOnClickFillInIntent(R.id.nf_row, Intent().putExtra(MainActivity.EXTRA_SELECT_TAG, model.accountTag))

        val icons = WidgetIcons.get(context)
        val density = context.resources.displayMetrics.density
        val iconPx = (32 * density * 1.5f).toInt().coerceAtLeast(48)
        val fillId = when {
            t.isGlass -> if (WidgetRenderer(context).isNight()) R.id.nf_fill_glass_dark else R.id.nf_fill_glass_light
            t.isMaterial -> R.id.nf_fill_mat
            else -> R.id.nf_fill_tavern
        }
        intArrayOf(R.id.nf_fill_tavern, R.id.nf_fill_mat, R.id.nf_fill_glass_dark, R.id.nf_fill_glass_light).forEach {
            r.setViewVisibility(it, if (it == fillId) View.VISIBLE else View.GONE)
        }

        if (!model.hasData || next == null) {
            r.setImageViewResource(R.id.nf_icon, R.mipmap.ic_launcher_round)
            r.setProgressBar(fillId, 1000, 0, false)
            r.setTextViewText(R.id.nf_title, accountName)
            r.setTextColor(R.id.nf_title, t.text)
            WidgetTextImage.apply(
                context, r, R.id.nf_title, R.id.nf_title_img,
                listOf(WidgetTextImage.Part(accountName, 11.5f, t.text)),
                maxWidthDp = 220f, heightDp = 14f,
            )
            r.setViewVisibility(R.id.nf_chrono, View.GONE)
            r.setViewVisibility(R.id.nf_text, View.VISIBLE)
            val statusTxt = if (!model.hasData) ctx.getString(R.string.widget_sync) else ctx.getString(R.string.next_free_idle)
            r.setTextViewText(R.id.nf_text, statusTxt)
            r.setTextColor(R.id.nf_text, t.idle)
            WidgetTextImage.apply(
                context, r, R.id.nf_text, R.id.nf_text_img,
                listOf(WidgetTextImage.Part(statusTxt, 11.5f, t.idle)),
                maxWidthDp = 120f, heightDp = 14f, shadow = false,
            )
            r.setTextViewText(R.id.nf_at, "")
            r.setViewVisibility(R.id.nf_at_img, View.GONE)
            return r
        }

        val bmp = next.iconIds.firstNotNullOfOrNull { icons.bitmapForLevel(it, next.iconLevel, iconPx) }
        if (bmp != null) r.setImageViewBitmap(R.id.nf_icon, bmp)
        else r.setImageViewResource(R.id.nf_icon, R.mipmap.ic_launcher_round)
        r.setProgressBar(fillId, 1000, (next.progress * 1000f).toInt().coerceIn(0, 1000), false)

        val title = "$accountName · ${next.name}"
        r.setTextViewText(R.id.nf_title, title)
        r.setTextColor(R.id.nf_title, t.text)
        WidgetTextImage.apply(
            context, r, R.id.nf_title, R.id.nf_title_img,
            listOf(WidgetTextImage.Part(title, 11.5f, t.text)),
            maxWidthDp = 220f, heightDp = 14f,
        )

        val nowMs = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()
        val locale = ctx.resources.configuration.locales[0] ?: Locale.getDefault()
        val finishLbl = next.finishAt?.let { Countdown.finishLabel(it, nowMs / 1000L, locale = locale) }
        val segment = if (live && next.kind == RowKind.RUNNING && model.widgetTimeFormat != "finish") {
            next.finishAt?.let { Countdown.segment(it, nowMs, model.text.day) }
        } else null

        r.setTextColor(R.id.nf_chrono, t.gold)
        r.setTextColor(R.id.nf_text, t.gold)
        r.setTextColor(R.id.nf_at, t.sub)
        when {
            model.widgetTimeFormat == "finish" && finishLbl != null -> {
                r.setViewVisibility(R.id.nf_chrono, View.GONE)
                r.setViewVisibility(R.id.nf_text, View.VISIBLE)
                r.setTextViewText(R.id.nf_text, finishLbl)
                WidgetTextImage.apply(
                    context, r, R.id.nf_text, R.id.nf_text_img,
                    listOf(WidgetTextImage.Part(finishLbl, 11.5f, t.gold)),
                    maxWidthDp = 120f, heightDp = 14f, shadow = false,
                )
                r.setTextViewText(R.id.nf_at, "")
                r.setViewVisibility(R.id.nf_at_img, View.GONE)
            }
            segment != null -> {
                r.setChronometer(R.id.nf_chrono, elapsed + segment.chronometerMs, segment.format, true)
                r.setChronometerCountDown(R.id.nf_chrono, true)
                r.setViewVisibility(R.id.nf_chrono, View.VISIBLE)
                r.setViewVisibility(R.id.nf_text, View.GONE)
                r.setViewVisibility(R.id.nf_text_img, View.GONE)
                val atTxt = if (showEnds) finishLbl.orEmpty() else ""
                r.setTextViewText(R.id.nf_at, atTxt)
                if (atTxt.isNotEmpty()) {
                    WidgetTextImage.apply(
                        context, r, R.id.nf_at, R.id.nf_at_img,
                        listOf(WidgetTextImage.Part(atTxt, 10f, t.sub)),
                        maxWidthDp = 110f, heightDp = 13f, shadow = false,
                    )
                } else {
                    r.setViewVisibility(R.id.nf_at_img, View.GONE)
                }
            }
            else -> {
                r.setViewVisibility(R.id.nf_chrono, View.GONE)
                r.setViewVisibility(R.id.nf_text, View.VISIBLE)
                r.setTextViewText(R.id.nf_text, next.staticStatus)
                WidgetTextImage.apply(
                    context, r, R.id.nf_text, R.id.nf_text_img,
                    listOf(WidgetTextImage.Part(next.staticStatus, 11.5f, t.gold)),
                    maxWidthDp = 110f, heightDp = 14f, shadow = false,
                )
                val atTxt = if (showEnds) finishLbl.orEmpty() else ""
                r.setTextViewText(R.id.nf_at, atTxt)
                if (atTxt.isNotEmpty()) {
                    WidgetTextImage.apply(
                        context, r, R.id.nf_at, R.id.nf_at_img,
                        listOf(WidgetTextImage.Part(atTxt, 10f, t.sub)),
                        maxWidthDp = 110f, heightDp = 13f, shadow = false,
                    )
                } else {
                    r.setViewVisibility(R.id.nf_at_img, View.GONE)
                }
            }
        }
        return r
    }

    private fun render(
        context: Context,
        renderer: WidgetRenderer,
        model: WidgetModel,
        live: Boolean,
        theme: String,
        wide: Boolean,
        sources: Set<String>,
        appWidgetId: Int,
    ): RemoteViews {
        val ctx = LanguageManager.wrap(context)
        val t = renderer.palette(theme)
        val icons = WidgetIcons.get(context)
        val density = context.resources.displayMetrics.density
        val iconPx = (32 * density * 1.5f).toInt().coerceAtLeast(48)
        val rv = RemoteViews(context.packageName, R.layout.widget_next_free)
        WidgetGlass.panel(context, rv, appWidgetId, t.panel, panelId = R.id.nf_panel)
        rv.setInt(R.id.nf_icon_slot, "setBackgroundResource", t.iconSlot)

        val pi = PendingIntent.getActivity(
            context,
            appWidgetId + 40_000,
            Intent(context, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_SELECT_TAG, model.accountTag)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        rv.setOnClickPendingIntent(R.id.nf_panel, pi)

        val next = nextRow(model, sources)
        noteEdge(next, live)
        if (!model.hasData || next == null) {
            rv.setImageViewResource(R.id.nf_icon, R.mipmap.ic_launcher_round)
            rv.setViewVisibility(R.id.nf_name, View.GONE)
            rv.setViewVisibility(R.id.nf_name_img, View.GONE)
            rv.setViewVisibility(R.id.nf_chrono, View.GONE)
            rv.setViewVisibility(R.id.nf_text, View.VISIBLE)
            val txt = if (!model.hasData) ctx.getString(R.string.widget_sync) else ctx.getString(R.string.next_free_idle)
            rv.setTextViewText(R.id.nf_text, txt)
            rv.setTextColor(R.id.nf_text, t.gold)
            WidgetTextImage.apply(
                context, rv, R.id.nf_text, R.id.nf_text_img,
                listOf(WidgetTextImage.Part(txt, 11.5f, t.gold)),
                maxWidthDp = 120f, heightDp = 15f, shadow = false,
            )
            return rv
        }

        val bmp = next.iconIds.firstNotNullOfOrNull { icons.bitmapForLevel(it, next.iconLevel, iconPx) }
        if (bmp != null) rv.setImageViewBitmap(R.id.nf_icon, bmp)
        else rv.setImageViewResource(R.id.nf_icon, R.mipmap.ic_launcher_round)

        if (wide) {
            rv.setTextViewText(R.id.nf_name, next.name)
            rv.setTextColor(R.id.nf_name, t.text)
            WidgetTextImage.apply(
                context,
                rv,
                R.id.nf_name,
                R.id.nf_name_img,
                listOf(WidgetTextImage.Part(next.name, 11f, t.text)),
                maxWidthDp = 120f,
                heightDp = 14f,
            )
        } else {
            rv.setViewVisibility(R.id.nf_name, View.GONE)
            rv.setViewVisibility(R.id.nf_name_img, View.GONE)
        }

        val nowMs = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()
        val locale = ctx.resources.configuration.locales[0] ?: Locale.getDefault()
        val finishLbl = next.finishAt?.let { Countdown.finishLabel(it, nowMs / 1000L, locale = locale) }
        val segment = if (live && next.kind == RowKind.RUNNING && model.widgetTimeFormat != "finish") {
            next.finishAt?.let { Countdown.segment(it, nowMs, model.text.day) }
        } else null

        rv.setTextColor(R.id.nf_chrono, t.gold)
        rv.setTextColor(R.id.nf_text, t.gold)
        when {
            model.widgetTimeFormat == "finish" && finishLbl != null -> {
                rv.setViewVisibility(R.id.nf_chrono, View.GONE)
                rv.setViewVisibility(R.id.nf_text, View.VISIBLE)
                rv.setTextViewText(R.id.nf_text, finishLbl)
                WidgetTextImage.apply(
                    context, rv, R.id.nf_text, R.id.nf_text_img,
                    listOf(WidgetTextImage.Part(finishLbl, 11.5f, t.gold)),
                    maxWidthDp = 120f, heightDp = 15f, shadow = false,
                )
            }
            segment != null -> {
                val fmt = if (model.widgetTimeFormat == "both" && finishLbl != null) "${segment.format} · $finishLbl" else segment.format
                rv.setChronometer(R.id.nf_chrono, elapsed + segment.chronometerMs, fmt, true)
                rv.setChronometerCountDown(R.id.nf_chrono, true)
                rv.setViewVisibility(R.id.nf_chrono, View.VISIBLE)
                rv.setViewVisibility(R.id.nf_text, View.GONE)
                rv.setViewVisibility(R.id.nf_text_img, View.GONE)
            }
            else -> {
                val txt = if (model.widgetTimeFormat == "both" && finishLbl != null) "${next.staticStatus} · $finishLbl" else next.staticStatus
                rv.setViewVisibility(R.id.nf_chrono, View.GONE)
                rv.setViewVisibility(R.id.nf_text, View.VISIBLE)
                rv.setTextViewText(R.id.nf_text, txt)
                WidgetTextImage.apply(
                    context, rv, R.id.nf_text, R.id.nf_text_img,
                    listOf(WidgetTextImage.Part(txt, 11.5f, t.gold)),
                    maxWidthDp = 120f, heightDp = 15f, shadow = false,
                )
            }
        }
        return rv
    }
}

class NextFreeWidgetConfigActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrap(newBase))
    }

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        setResult(RESULT_CANCELED)
        setContent {
            var previewTheme by rememberSaveable { mutableStateOf(ChiefThemeMode.CLASH.key) }
            ChiefTimerTheme(themeKey = previewTheme) {
                val pal = LocalChiefPalette.current
                val bgBrush = if (!pal.useTextures) {
                    Brush.verticalGradient(listOf(pal.screenBgTop, pal.screenBgMid, pal.screenBgBot))
                } else {
                    rememberStoneBrush()
                }
                Box(Modifier.fillMaxSize().background(bgBrush)) {
                    NextFreeConfigScreen(
                        appWidgetId = appWidgetId,
                        onThemePreviewChange = { previewTheme = it },
                        onSave = { tag, theme, sources, allAccounts ->
                            val repo = StateRepository(this@NextFreeWidgetConfigActivity)
                            lifecycleScope.launch {
                                if (tag != null) repo.setWidgetAccount(appWidgetId, tag)
                                repo.setWidgetTheme(appWidgetId, theme)
                                NextWidgetSources.set(this@NextFreeWidgetConfigActivity, appWidgetId, sources)
                                NextWidgetSources.setAll(this@NextFreeWidgetConfigActivity, appWidgetId, allAccounts)
                                NextFreeWidgetUpdater.updateAll(this@NextFreeWidgetConfigActivity, force = true)
                                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
                                finish()
                            }
                        },
                        onCancel = { finish() },
                    )
                }
            }
        }
    }
}

@Composable
private fun NextFreeConfigScreen(
    appWidgetId: Int,
    onThemePreviewChange: (String) -> Unit,
    onSave: (String?, String, Set<String>, Boolean) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val repo = remember { StateRepository(context.applicationContext) }
    val accounts by repo.accounts.collectAsState(initial = emptyList())
    var selectedTag by rememberSaveable { mutableStateOf<String?>(null) }
    var allAccounts by rememberSaveable { mutableStateOf(false) }
    var selectedTheme by rememberSaveable { mutableStateOf(ChiefThemeMode.CLASH.key) }
    var selectedSources by rememberSaveable { mutableStateOf(NextWidgetSources.KEYS.toSet()) }
    val density = LocalDensity.current

    LaunchedEffect(appWidgetId) {
        selectedTag = repo.getWidgetAccount(appWidgetId) ?: repo.selectedAccountTag.first()
        allAccounts = NextWidgetSources.getAll(context, appWidgetId)
        selectedTheme = repo.getWidgetTheme(appWidgetId)
        selectedSources = NextWidgetSources.get(context, appWidgetId)
    }
    LaunchedEffect(selectedTheme) { onThemePreviewChange(selectedTheme) }

    Column(
        modifier = Modifier.fillMaxSize().systemBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TavernWoodBanner(modifier = Modifier.fillMaxWidth()) {
            ClashOutlinedText(
                text = stringResource(R.string.next_free_widget_name),
                fontSize = 16.sp,
                color = TavernGold,
            )
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            if (accounts.size > 1) {
                item {
                    TavernStoneCard(
                        highlighted = allAccounts,
                        modifier = Modifier.clickable { allAccounts = true },
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            ClashOutlinedText(
                                text = stringResource(R.string.next_free_all_accounts),
                                fontSize = 16.sp,
                                color = if (allAccounts) TavernGold else Color.White,
                                strokeWidth = 4.5f,
                            )
                            Text(
                                text = stringResource(R.string.next_free_all_accounts_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            items(accounts) { acct ->
                val isSel = !allAccounts && acct.tag == selectedTag
                val thBmp = remember(acct.townHall, acct.townHallTheme) {
                    val px = maxOf(with(density) { 48.dp.roundToPx() }, 140)
                    val ic = WidgetIcons.get(context)
                    acct.townHall?.let { ic.townHall(it, px, acct.townHallTheme) ?: ic.bitmapForLevel(1000001, it, px) }?.asImageBitmap()
                }
                TavernStoneCard(
                    highlighted = isSel,
                    modifier = Modifier.clickable {
                        allAccounts = false
                        selectedTag = acct.tag
                    },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (thBmp != null) Image(thBmp, contentDescription = null, filterQuality = FilterQuality.High, modifier = Modifier.size(40.dp))
                        Column {
                            ClashOutlinedText(
                                text = acct.displayName + (acct.townHall?.let { " · CV$it" } ?: ""),
                                fontSize = 16.sp,
                                color = if (isSel) TavernGold else Color.White,
                                strokeWidth = 4.5f,
                            )
                            Text(acct.tag, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item {
                TavernStoneCard {
                    ClashOutlinedText(text = stringResource(R.string.next_free_sources_title), fontSize = 16.sp, color = TavernGold, strokeWidth = 4.5f)
                    val options = listOf(
                        "builders" to R.string.filter_builders,
                        "lab" to R.string.filter_lab,
                        "pets" to R.string.filter_pets,
                        "bb" to R.string.filter_bb,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        options.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { (key, labelRes) ->
                                    val on = key in selectedSources
                                    Clash3DButton(
                                        onClick = {
                                            val next = if (on) selectedSources - key else selectedSources + key
                                            if (next.isNotEmpty()) selectedSources = next
                                        },
                                        style = if (on) ClashButtonStyle.GOLD else ClashButtonStyle.STONE,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        ClashOutlinedText(stringResource(labelRes), fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                TavernStoneCard {
                    ClashOutlinedText(text = stringResource(R.string.widget_theme), fontSize = 16.sp, color = TavernGold, strokeWidth = 4.5f)
                    ThemeSelectorGrid(
                        selectedTheme = selectedTheme,
                        onSelect = { key ->
                            if (WinterVillage.isWinter(key)) WinterVillageGate.rememberPrevious(context, appWidgetId, selectedTheme)
                            selectedTheme = key
                        },
                        includeWinter = WinterVillageGate.active(context),
                        includeFrost = true,
                    )
                    GlassSetup(appWidgetId, selectedTheme)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Clash3DButton(onClick = onCancel, style = ClashButtonStyle.STONE, modifier = Modifier.weight(1f)) {
                ClashOutlinedText(stringResource(R.string.action_cancel), fontSize = 14.sp)
            }
            Clash3DButton(onClick = { onSave(selectedTag, selectedTheme, selectedSources, allAccounts && accounts.size > 1) }, style = ClashButtonStyle.GREEN, modifier = Modifier.weight(1f)) {
                ClashOutlinedText(stringResource(R.string.action_save), fontSize = 14.sp)
            }
        }
    }
}

/** Feeds the scrolling list of a Multi Next Free widget on Android versions that cannot send embedded collection items. */
class NextFreeListService : android.widget.RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        Factory(applicationContext, intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID))

    private class Factory(private val context: Context, private val id: Int) : RemoteViewsFactory {
        private var rows: List<RemoteViews> = emptyList()
        override fun onCreate() {}
        override fun onDataSetChanged() {
            rows = runCatching { kotlinx.coroutines.runBlocking { NextFreeWidgetUpdater.multiRows(context, id)?.rows } }.getOrNull().orEmpty()
        }
        override fun onDestroy() { rows = emptyList() }
        override fun getCount() = rows.size
        override fun getViewAt(position: Int): RemoteViews = rows[position]
        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 2
        override fun getItemId(position: Int) = position.toLong()
        override fun hasStableIds() = false
    }
}
