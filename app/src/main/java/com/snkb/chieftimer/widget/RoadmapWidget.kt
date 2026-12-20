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
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.snkb.chieftimer.core.AccountMeta
import com.snkb.chieftimer.core.AppSettings
import com.snkb.chieftimer.core.GameEvents
import com.snkb.chieftimer.core.GoldPassReduction
import com.snkb.chieftimer.core.RoadmapPlanner
import com.snkb.chieftimer.core.RoadmapReason
import com.snkb.chieftimer.core.RoadmapStyle
import com.snkb.chieftimer.core.TimerEngine
import com.snkb.chieftimer.core.TownHallThemes
import com.snkb.chieftimer.core.VillageRoadmap
import com.snkb.chieftimer.data.MaxDataStore
import com.snkb.chieftimer.data.Names
import com.snkb.chieftimer.data.RoadmapPrefs
import com.snkb.chieftimer.data.StateRepository
import com.snkb.chieftimer.data.UpgradeQueueStore
import com.snkb.chieftimer.locale.LanguageManager
import com.snkb.chieftimer.sync.GoldPassStore
import com.snkb.chieftimer.ui.Clash3DButton
import com.snkb.chieftimer.ui.ClashButtonStyle
import com.snkb.chieftimer.ui.ClashOutlinedText
import com.snkb.chieftimer.ui.TavernStoneCard
import com.snkb.chieftimer.ui.TavernWoodBanner
import com.snkb.chieftimer.ui.ThemeSelectorGrid
import com.snkb.chieftimer.ui.theme.ChiefTimerTheme
import com.snkb.chieftimer.ui.theme.TavernGold
import com.snkb.chieftimer.update.ClashKingDatesStore
import com.snkb.chieftimer.update.EventsStore
import java.util.Locale
import java.util.Objects
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Scrollable Home-Screen Roadmap widget styled in Taverna Clash / Taverna Escura / Material You / Pitch Dark.
 * Displays the active playstyle, builder queue next-upgrade sequence, Lab recommendation, and Apprentice tip.
 */
class RoadmapWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = refresh(context)

    private fun refresh(context: Context) {
        val pending = goAsync()
        scope.launch {
            try {
                RoadmapWidgetUpdater.updateAll(context, force = true)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}

internal sealed interface RoadmapListItem {
    data class Section(
        val title: String,
        val subtitle: String,
    ) : RoadmapListItem

    data class Upgrade(
        val slotLabel: String,
        val dataId: Int,
        val level: Int,
        val name: String,
        val levelText: String,
        val subtitle: String,
        val subtitleColor: Int?,
        val costText: String,
        val costColor: Int,
        val tagText: String,
        val tagColor: Int,
        val highlightFree: Boolean,
    ) : RoadmapListItem
}

class RoadmapListService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        Factory(
            applicationContext,
            intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID),
            preset = null,
        )

    internal class Preset(val rows: List<RoadmapListItem>, val theme: String)

    internal class Factory(
        private val context: Context,
        private val widgetId: Int,
        private val preset: Preset? = null,
    ) : RemoteViewsFactory {
        private var rows: List<RoadmapListItem> = emptyList()
        private var theme: String = "clash"
        private lateinit var renderer: WidgetRenderer
        private lateinit var icons: WidgetIcons

        override fun onCreate() {
            renderer = WidgetRenderer(context)
            icons = WidgetIcons.get(context)
        }

        override fun onDataSetChanged() {
            if (preset != null) {
                rows = preset.rows
                theme = preset.theme
                return
            }
            val data = runCatching { runBlocking { RoadmapWidgetUpdater.buildForWidget(context, widgetId) } }.getOrNull()
            if (data == null) {
                rows = emptyList()
                return
            }
            theme = data.theme
            rows = data.rows
        }

        override fun onDestroy() {
            rows = emptyList()
        }

        override fun getCount(): Int = rows.size

        override fun getViewAt(position: Int): RemoteViews {
            val item = rows.getOrNull(position) ?: return RemoteViews(context.packageName, R.layout.widget_roadmap_row)
            val t = renderer.palette(theme)
            return when (item) {
                is RoadmapListItem.Section -> RemoteViews(context.packageName, R.layout.widget_roadmap_section).apply {
                    setTextViewText(R.id.rm_sec_title, item.title)
                    setTextColor(R.id.rm_sec_title, t.gold)
                    WidgetTextImage.apply(
                        context,
                        this,
                        R.id.rm_sec_title,
                        R.id.rm_sec_title_img,
                        listOf(WidgetTextImage.Part(item.title, 11.5f, t.gold)),
                        maxWidthDp = 180f,
                        heightDp = 15f,
                    )
                    setTextViewText(R.id.rm_sec_sub, item.subtitle)
                    setTextColor(R.id.rm_sec_sub, t.sub)
                }

                is RoadmapListItem.Upgrade -> {
                    val density = context.resources.displayMetrics.density
                    val iconPx = (36 * density * 1.5f).toInt().coerceIn(48, 96)
                    val bmp = icons.bitmapForLevel(item.dataId, item.level, iconPx)
                    RemoteViews(context.packageName, R.layout.widget_roadmap_row).apply {
                        setInt(R.id.rm_row_root, "setBackgroundResource", if (item.highlightFree) t.rowDone else t.rowSlot)
                        setInt(R.id.rm_icon_slot, "setBackgroundResource", t.iconSlot)
                        setInt(R.id.rm_tag, "setBackgroundResource", t.pillOff)
                        if (bmp != null) {
                            setImageViewBitmap(R.id.rm_icon, bmp)
                            setViewVisibility(R.id.rm_icon, View.VISIBLE)
                        } else {
                            setViewVisibility(R.id.rm_icon, View.INVISIBLE)
                        }
                        setTextViewText(R.id.rm_slot, item.slotLabel)
                        setTextColor(R.id.rm_slot, t.gold)
                        setTextViewText(R.id.rm_title, item.name)
                        setTextColor(R.id.rm_title, t.text)
                        WidgetTextImage.apply(context, this, R.id.rm_title, R.id.rm_title_img, listOf(WidgetTextImage.Part(item.name, 13f, t.text)), maxWidthDp = 175f, heightDp = 17f)
                        setTextViewText(R.id.rm_level, item.levelText)
                        setTextColor(R.id.rm_level, t.gold)
                        setTextViewText(R.id.rm_sub, item.subtitle)
                        setTextColor(R.id.rm_sub, item.subtitleColor ?: t.sub)
                        setTextViewText(R.id.rm_cost, item.costText)
                        setTextColor(R.id.rm_cost, item.costColor)
                        setTextViewText(R.id.rm_tag, item.tagText)
                        setTextColor(R.id.rm_tag, item.tagColor)
                        setOnClickFillInIntent(R.id.rm_row_root, Intent())
                    }
                }
            }
        }

        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount(): Int = 2
        override fun getItemId(position: Int): Long = position.toLong()
        override fun hasStableIds(): Boolean = false
    }
}

object RoadmapWidgetUpdater {
    private val lastDrawn = ConcurrentHashMap<Int, Int>()

    internal data class WidgetData(
        val roadmap: VillageRoadmap?,
        val rows: List<RoadmapListItem>,
        val theme: String,
        val name: String?,
        val tag: String?,
        val townHallTheme: String?,
        val multipleAccounts: Boolean,
    )

    fun ids(context: Context): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, RoadmapWidgetReceiver::class.java))

    internal suspend fun buildForWidget(context: Context, appWidgetId: Int): WidgetData {
        val app = context.applicationContext
        val repo = StateRepository(app)
        val accounts = repo.accounts.first()
        val fallback = repo.selectedAccountTag.first() ?: accounts.firstOrNull()?.tag
        val tag = repo.getWidgetAccount(appWidgetId) ?: fallback
        val name = accounts.firstOrNull { it.tag == tag }?.displayName
        val state = tag?.let { repo.getAccountState(it) }
        val export = state?.export
        val acctSettings = tag?.let { repo.getAccountSettings(it) }
        val townHallTheme = TownHallThemes.resolve(
            export?.townHallLevel,
            export?.buildingVariants.orEmpty(),
            acctSettings?.townHallTheme,
        )
        val builders = if (tag == null) 1 else
            AppSettings(totalBuildersOverride = acctSettings?.totalBuildersOverride).totalBuilders(export)
        val now = System.currentTimeMillis() / 1000L
        val gp = if (tag != null) GoldPassStore.reduction(app, tag) else GoldPassReduction.NONE
        val selectedStyle = if (tag != null) RoadmapPrefs.style(app, tag) else null
        val heroOverride = if (tag != null) RoadmapPrefs.heroBuilders(app, tag) else null
        val pinned = if (tag != null) UpgradeQueueStore.list(app, tag).map { it.id to it.targetLevel } else emptyList()
        val cwl = GameEvents.upcoming(now, EventsStore.config, ClashKingDatesStore.dates)
            .firstOrNull { it.id == GameEvents.CWL_WARS }

        val roadmap = if (export != null && state != null) {
            RoadmapPlanner.compute(
                export = export,
                data = MaxDataStore.get(app),
                names = Names.get(app),
                engine = TimerEngine(),
                state = state,
                totalBuilders = builders,
                now = now,
                goldPass = gp,
                selectedStyle = selectedStyle,
                heroBuildersOverride = heroOverride,
                pinnedIds = pinned,
                cwlEvent = cwl,
            )
        } else null

        val theme = repo.getWidgetTheme(appWidgetId)
        val rows = if (roadmap != null) buildRows(app, roadmap) else emptyList()
        return WidgetData(
            roadmap = roadmap,
            rows = rows,
            theme = theme,
            name = name,
            tag = tag,
            townHallTheme = townHallTheme,
            multipleAccounts = accounts.size > 1,
        )
    }

    private fun buildRows(context: Context, roadmap: VillageRoadmap): List<RoadmapListItem> {
        val ctx = LanguageManager.wrap(context)
        val dayUnit = ctx.getString(R.string.time_day_short)
        val out = mutableListOf<RoadmapListItem>()
        val builderItems = roadmap.lanes.mapNotNull { lane ->
            val next = lane.immediateNext ?: return@mapNotNull null
            val dur = formatCompactDuration(next.seconds, dayUnit)
            val (costText, costColor) = formatCostAndColor(ctx, next.cost, next.resource)
            val (tagRes, tagColor) = reasonStyle(next.reason)
            val isFree = lane.current == null
            val subtitle = if (isFree) {
                "${ctx.getString(R.string.roadmap_free_now)} · $dur"
            } else {
                val prefix = if (lane.current.hasApprentice) "⚡ " else ""
                val freeIn = ctx.getString(
                    R.string.roadmap_widget_free_in,
                    formatCompactDuration(lane.current.remainingSec, dayUnit),
                )
                "$prefix$freeIn · $dur"
            }
            RoadmapListItem.Upgrade(
                slotLabel = "#${lane.slotNumber}",
                dataId = next.dataId,
                level = next.toLevel,
                name = next.name,
                levelText = "${next.fromLevel}→${next.toLevel}",
                subtitle = subtitle,
                subtitleColor = if (isFree) 0xFF8CFF61.toInt() else null,
                costText = costText,
                costColor = costColor,
                tagText = ctx.getString(tagRes),
                tagColor = tagColor,
                highlightFree = isFree,
            )
        }
        if (builderItems.isNotEmpty()) {
            out += RoadmapListItem.Section(
                title = ctx.getString(R.string.roadmap_widget_sec_builders),
                subtitle = ctx.getString(R.string.roadmap_builders_chip, roadmap.busyBuilders, roadmap.totalBuilders),
            )
            out += builderItems
        }

        val labPicks = roadmap.lab.nextResearch.take(3)
        if (labPicks.isNotEmpty()) {
            val labStatus = if (roadmap.lab.activeJobName != null && roadmap.lab.activeRemainingSec != null) {
                "${roadmap.lab.activeJobName} (${formatCompactDuration(roadmap.lab.activeRemainingSec, dayUnit)})"
            } else {
                ctx.getString(R.string.roadmap_free_now)
            }
            out += RoadmapListItem.Section(
                title = ctx.getString(R.string.roadmap_widget_sec_lab),
                subtitle = labStatus,
            )
            labPicks.forEachIndexed { idx, pick ->
                val dur = formatCompactDuration(pick.seconds, dayUnit)
                val (costText, costColor) = formatCostAndColor(ctx, pick.cost, pick.resource)
                val (tagRes, tagColor) = reasonStyle(pick.reason)
                out += RoadmapListItem.Upgrade(
                    slotLabel = "${idx + 1}º",
                    dataId = pick.dataId,
                    level = pick.toLevel,
                    name = pick.name,
                    levelText = "${pick.fromLevel}→${pick.toLevel}",
                    subtitle = dur,
                    subtitleColor = null,
                    costText = costText,
                    costColor = costColor,
                    tagText = ctx.getString(tagRes),
                    tagColor = tagColor,
                    highlightFree = roadmap.lab.activeJobName == null && idx == 0,
                )
            }
        }
        return out
    }

    private fun reasonStyle(reason: RoadmapReason): Pair<Int, Int> = when (reason) {
        RoadmapReason.PINNED -> R.string.roadmap_reason_pinned to 0xFFFFD863.toInt()
        RoadmapReason.HERO_SLOT -> R.string.roadmap_reason_hero to 0xFFFFB74D.toInt()
        RoadmapReason.NEW_OR_LOW -> R.string.roadmap_reason_new_low to 0xFF4FC3F7.toInt()
        RoadmapReason.OFFENSE_CORE -> R.string.roadmap_reason_offense to 0xFF9DF28F.toInt()
        RoadmapReason.HEAVY_DEFENSE -> R.string.roadmap_reason_heavy to 0xFFEF9A9A.toInt()
        RoadmapReason.GUARDIAN -> R.string.roadmap_reason_guardian to 0xFFCE93D8.toInt()
        RoadmapReason.CATCH_UP_GAP -> R.string.roadmap_reason_catch_up to 0xFF81D4FA.toInt()
        RoadmapReason.STORAGE_FARM -> R.string.roadmap_reason_storage to 0xFFFFE082.toInt()
        RoadmapReason.BALANCED_STEP -> R.string.roadmap_reason_balanced to 0xFFE6D8C3.toInt()
    }

    private fun formatCompactDuration(seconds: Long, dayUnit: String): String {
        val s = seconds.coerceAtLeast(0L)
        if (s < 60L) return "<1m"
        val days = s / 86_400L
        val hours = (s % 86_400L) / 3_600L
        val mins = (s % 3_600L) / 60L
        return when {
            days > 0 && hours > 0 -> "$days$dayUnit ${hours}h"
            days > 0 -> "$days$dayUnit"
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h"
            else -> "${mins}m"
        }
    }

    private fun formatCostAndColor(ctx: Context, cost: Long, resource: Int): Pair<String, Int> {
        val num = when {
            cost >= 1_000_000L -> String.format(Locale.US, "%.1fM", cost / 1_000_000.0)
            cost >= 1_000L -> "${cost / 1_000L}K"
            else -> cost.toString()
        }
        val (unit, color) = when (resource) {
            0 -> ctx.getString(R.string.resource_gold) to 0xFFFFD863.toInt()
            1 -> ctx.getString(R.string.resource_elixir) to 0xFFFF9BF5.toInt()
            2 -> ctx.getString(R.string.roadmap_widget_res_dark) to 0xFFC89BFF.toInt()
            3 -> "${ctx.getString(R.string.resource_gold)}/${ctx.getString(R.string.resource_elixir)}" to 0xFFFFE082.toInt()
            else -> "" to 0xFFFFD863.toInt()
        }
        val text = if (unit.isEmpty()) num else "$num $unit"
        return text to color
    }

    suspend fun updateAll(context: Context, force: Boolean = false): Int {
        val app = context.applicationContext
        val ids = ids(app)
        if (ids.isEmpty()) return 0
        val manager = AppWidgetManager.getInstance(app)
        val renderer = WidgetRenderer(app)
        for (id in ids) {
            val data = buildForWidget(app, id)
            val pal = renderer.palette(data.theme)
            val font = com.snkb.chieftimer.ui.theme.AppFontStore.get(app)
            val widgetFont = com.snkb.chieftimer.ui.theme.AppFontStore.widgetUsesAppFont(app)
            val winter = WinterVillageGate.active(app)
            val signature = Objects.hash(
                data.roadmap?.townHall,
                data.roadmap?.style,
                data.roadmap?.heroBuilders,
                data.rows,
                data.theme,
                pal.gold,
                pal.sub,
                data.tag,
                data.name,
                data.townHallTheme,
                data.multipleAccounts,
                font,
                widgetFont,
                winter,
                Locale.getDefault(),
            )
            if (!force && lastDrawn[id] == signature) continue
            val rv = render(app, renderer, data, id, embedItems = true)
            try {
                manager.updateAppWidget(id, rv)
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    manager.notifyAppWidgetViewDataChanged(id, R.id.list)
                }
                lastDrawn[id] = signature
            } catch (_: RuntimeException) {
                runCatching {
                    manager.updateAppWidget(id, render(app, renderer, data, id, embedItems = false))
                    manager.notifyAppWidgetViewDataChanged(id, R.id.list)
                    lastDrawn[id] = signature
                }
            }
        }
        return ids.size
    }

    private fun render(
        context: Context,
        renderer: WidgetRenderer,
        data: WidgetData,
        appWidgetId: Int,
        embedItems: Boolean = true,
    ): RemoteViews {
        val ctx = LanguageManager.wrap(context)
        val t = renderer.palette(data.theme)
        val icons = WidgetIcons.get(context)
        val density = context.resources.displayMetrics.density
        val iconPx = (24 * density * 2).toInt()
        val rv = RemoteViews(context.packageName, R.layout.widget_roadmap)
        WidgetGlass.panel(context, rv, appWidgetId, t.panel)
        rv.setInt(R.id.header, "setBackgroundResource", t.headerBg)
        rv.setTextColor(R.id.who, t.text)
        rv.setTextColor(R.id.empty, t.text)
        rv.setTextColor(R.id.roadmap_style_pill, t.gold)
        rv.setTextColor(R.id.roadmap_footer, t.gold)

        val roadmap = data.roadmap
        val thBmp = roadmap?.let { icons.townHall(it.townHall, iconPx, data.townHallTheme) ?: icons.bitmapForLevel(1000001, it.townHall, iconPx) }
        if (thBmp != null) {
            rv.setImageViewBitmap(R.id.who_th_icon, thBmp)
            rv.setViewVisibility(R.id.who_th_icon, View.VISIBLE)
        } else {
            rv.setViewVisibility(R.id.who_th_icon, View.GONE)
        }

        val openRoadmap = openRoadmapIntent(context, data.tag, appWidgetId)
        rv.setOnClickPendingIntent(R.id.panel, openRoadmap)

        if (roadmap == null || data.rows.isEmpty()) {
            val emptyHead = listOfNotNull(data.name, ctx.getString(R.string.roadmap_widget_name)).joinToString(" · ")
            rv.setTextViewText(R.id.who, emptyHead)
            WidgetTextImage.apply(context, rv, R.id.who, R.id.who_img, listOf(WidgetTextImage.Part(emptyHead, 15.5f, t.text)), maxWidthDp = 200f, heightDp = 21f)
            rv.setViewVisibility(R.id.roadmap_style_pill, View.GONE)
            rv.setViewVisibility(R.id.list, View.GONE)
            rv.setViewVisibility(R.id.roadmap_footer_divider, View.GONE)
            rv.setViewVisibility(R.id.roadmap_footer, View.GONE)
            rv.setViewVisibility(R.id.empty, View.VISIBLE)
            rv.setTextViewText(
                R.id.empty,
                if (roadmap == null) ctx.getString(R.string.roadmap_widget_empty)
                else ctx.getString(R.string.roadmap_all_maxed),
            )
            return rv
        }

        rv.setViewVisibility(R.id.empty, View.GONE)
        rv.setViewVisibility(R.id.list, View.VISIBLE)
        val thPrefix = ctx.getString(R.string.widget_th_tag, roadmap.townHall)
        val titleSb = SpannableStringBuilder(data.name ?: "Chief")
        val thStart = titleSb.length
        titleSb.append(" · ").append(thPrefix)
        titleSb.setSpan(ForegroundColorSpan(t.gold), thStart, titleSb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (data.multipleAccounts) titleSb.append(" ⇄")
        rv.setTextViewText(R.id.who, titleSb)
        val titleParts = buildList {
            add(WidgetTextImage.Part(data.name ?: "Chief", 15.5f, t.text))
            add(WidgetTextImage.Part(" · $thPrefix", 12.5f, t.gold))
            if (data.multipleAccounts) add(WidgetTextImage.Part(" ⇄", 12.5f, t.sub))
        }
        WidgetTextImage.apply(context, rv, R.id.who, R.id.who_img, titleParts, maxWidthDp = 180f, heightDp = 21f)

        val styleName = ctx.getString(
            when (roadmap.style) {
                RoadmapStyle.CATCH_UP -> R.string.roadmap_style_catch_up
                RoadmapStyle.OFFENSE_WAR -> R.string.roadmap_style_offense_war
                RoadmapStyle.BALANCED -> R.string.roadmap_style_balanced
                RoadmapStyle.HEAVY_DEFENSE -> R.string.roadmap_style_heavy_defense
            },
        )
        rv.setInt(R.id.roadmap_style_pill, "setBackgroundResource", t.pillOff)
        val stylePillRes = if (roadmap.heroBuilders == 1) R.string.roadmap_widget_style_pill_one else R.string.roadmap_widget_style_pill
        rv.setTextViewText(R.id.roadmap_style_pill, ctx.getString(stylePillRes, styleName, roadmap.heroBuilders))
        rv.setViewVisibility(R.id.roadmap_style_pill, View.VISIBLE)

        val dayUnit = ctx.getString(R.string.time_day_short)
        val migration = roadmap.lanes.firstNotNullOfOrNull { it.apprenticeNextTarget }
        if (migration != null) {
            rv.setTextViewText(R.id.roadmap_footer, ctx.getString(R.string.roadmap_apprentice_move, migration))
            rv.setTextColor(R.id.roadmap_footer, t.gold)
            rv.setViewVisibility(R.id.roadmap_footer_divider, View.VISIBLE)
            rv.setViewVisibility(R.id.roadmap_footer, View.VISIBLE)
        } else if (roadmap.firstFreeSec != null && roadmap.lastFreeSec != null) {
            rv.setTextViewText(
                R.id.roadmap_footer,
                ctx.getString(
                    R.string.roadmap_widget_footer_cycle,
                    formatCompactDuration(roadmap.firstFreeSec, dayUnit),
                    formatCompactDuration(roadmap.lastFreeSec, dayUnit),
                ),
            )
            rv.setTextColor(R.id.roadmap_footer, t.sub)
            rv.setViewVisibility(R.id.roadmap_footer_divider, View.VISIBLE)
            rv.setViewVisibility(R.id.roadmap_footer, View.VISIBLE)
        } else {
            rv.setViewVisibility(R.id.roadmap_footer_divider, View.GONE)
            rv.setViewVisibility(R.id.roadmap_footer, View.GONE)
        }

        if (data.multipleAccounts && appWidgetId > 0) {
            val sw = Intent(context, WidgetInternalReceiver::class.java)
                .setAction(ChiefWidgetReceiver.ACTION_SWITCH_ROADMAP_ACCOUNT)
                .putExtra(ChiefWidgetReceiver.EXTRA_WIDGET_ID, appWidgetId)
                .setData(Uri.parse("chieftimer://roadmap/switch/$appWidgetId"))
            val swPi = PendingIntent.getBroadcast(context, appWidgetId + 80_000, sw, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            rv.setOnClickPendingIntent(R.id.who, swPi)
            rv.setOnClickPendingIntent(R.id.who_img, swPi)
        }

        attachList(context, rv, appWidgetId, data.rows, data.theme, openRoadmap, embedItems)
        return rv
    }

    private fun attachList(
        context: Context,
        rv: RemoteViews,
        appWidgetId: Int,
        rows: List<RoadmapListItem>,
        theme: String,
        openTemplate: PendingIntent,
        embedItems: Boolean = true,
    ) {
        if (embedItems && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val items = runCatching {
                val factory = RoadmapListService.Factory(context, appWidgetId, RoadmapListService.Preset(rows, theme))
                factory.onCreate()
                factory.onDataSetChanged()
                val builder = RemoteViews.RemoteCollectionItems.Builder().setViewTypeCount(2).setHasStableIds(false)
                for (i in 0 until factory.getCount()) builder.addItem(i.toLong(), factory.getViewAt(i))
                builder.build()
            }.getOrNull()
            if (items != null) {
                rv.setRemoteAdapter(R.id.list, items)
                rv.setPendingIntentTemplate(R.id.list, openTemplate)
                return
            }
        }
        val adapter = Intent(context, RoadmapListService::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        adapter.data = Uri.parse(adapter.toUri(Intent.URI_INTENT_SCHEME))
        rv.setRemoteAdapter(R.id.list, adapter)
        rv.setPendingIntentTemplate(R.id.list, openTemplate)
    }

    private fun openRoadmapIntent(context: Context, tag: String?, appWidgetId: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (tag != null) putExtra(MainActivity.EXTRA_SELECT_TAG, tag)
            putExtra(MainActivity.EXTRA_OPEN_PAGE, MainActivity.PAGE_ROADMAP)
            data = Uri.parse("chieftimer://roadmap/open/${tag ?: "default"}/$appWidgetId")
        }
        return PendingIntent.getActivity(
            context,
            appWidgetId + 90_000,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

class RoadmapWidgetConfigActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appWidgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        setResult(RESULT_CANCELED)
        val repo = StateRepository(this)
        lifecycleScope.launch {
            val accounts = repo.accounts.first()
            val initialTag = repo.getWidgetAccount(appWidgetId) ?: repo.selectedAccountTag.first() ?: accounts.firstOrNull()?.tag
            val initialTheme = repo.getWidgetTheme(appWidgetId)
            val appTheme = repo.settings.first().effectiveAppTheme
            setContent {
                ChiefTimerTheme(themeKey = appTheme) {
                    var selectedTag by remember { mutableStateOf(initialTag) }
                    var selectedTheme by remember { mutableStateOf(initialTheme) }
                    val context = LocalContext.current
                    val density = LocalDensity.current

                    Column(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .systemBarsPadding()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        TavernWoodBanner {
                            ClashOutlinedText(
                                text = stringResource(R.string.roadmap_widget_name),
                                fontSize = 20.sp,
                                color = Color.White,
                                strokeWidth = 5.5f,
                            )
                        }

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            if (accounts.isNotEmpty()) {
                                items(accounts) { acct: AccountMeta ->
                                    val isSel = acct.tag == selectedTag
                                    val thBmp = remember(acct.townHall, acct.townHallTheme) {
                                        val px = maxOf(with(density) { 52.dp.roundToPx() }, 160)
                                        WidgetIcons.get(context).townHall(acct.townHall, px, acct.townHallTheme)?.asImageBitmap()
                                    }
                                    TavernStoneCard(
                                        highlighted = isSel,
                                        modifier = Modifier.clickable { selectedTag = acct.tag },
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            if (thBmp != null) {
                                                Image(
                                                    bitmap = thBmp,
                                                    contentDescription = null,
                                                    filterQuality = FilterQuality.High,
                                                    modifier = Modifier.size(44.dp),
                                                )
                                            }
                                            Column {
                                                ClashOutlinedText(
                                                    text = acct.displayName + (acct.townHall?.let { " · ${stringResource(R.string.widget_th_tag, it)}" } ?: ""),
                                                    fontSize = 16.5.sp,
                                                    color = if (isSel) TavernGold else Color.White,
                                                    strokeWidth = 4.5f,
                                                )
                                                Text(acct.tag, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            } else {
                                item {
                                    TavernStoneCard {
                                        Text(stringResource(R.string.roadmap_widget_empty), color = Color.White)
                                    }
                                }
                            }

                            item {
                                TavernStoneCard {
                                    ClashOutlinedText(
                                        text = stringResource(R.string.widget_theme),
                                        fontSize = 16.5.sp,
                                        color = TavernGold,
                                        strokeWidth = 4.5f,
                                    )
                                    ThemeSelectorGrid(
                                        selectedTheme = selectedTheme,
                                        onSelect = { key ->
                                            if (com.snkb.chieftimer.core.WinterVillage.isWinter(key)) {
                                                WinterVillageGate.rememberPrevious(context, appWidgetId, selectedTheme)
                                            }
                                            selectedTheme = key
                                        },
                                        includeWinter = WinterVillageGate.active(context),
                                        includeFrost = true,
                                    )
                                    GlassSetup(appWidgetId, selectedTheme)
                                }
                            }
                        }

                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Clash3DButton(
                                onClick = { finish() },
                                style = ClashButtonStyle.STONE,
                                modifier = Modifier.weight(1f),
                            ) {
                                ClashOutlinedText(stringResource(R.string.action_cancel), fontSize = 14.sp)
                            }
                            Clash3DButton(
                                onClick = {
                                    lifecycleScope.launch {
                                        selectedTag?.let { repo.setWidgetAccount(appWidgetId, it) }
                                        repo.setWidgetTheme(appWidgetId, selectedTheme)
                                        RoadmapWidgetUpdater.updateAll(this@RoadmapWidgetConfigActivity, force = true)
                                        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
                                        finish()
                                    }
                                },
                                style = ClashButtonStyle.GREEN,
                                modifier = Modifier.weight(1f),
                            ) {
                                ClashOutlinedText(stringResource(R.string.action_save), fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
