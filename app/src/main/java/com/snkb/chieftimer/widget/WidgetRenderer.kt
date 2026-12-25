package com.snkb.chieftimer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import java.util.Locale
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.LruCache
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.annotation.IdRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.res.ResourcesCompat
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.BoostPill
import com.snkb.chieftimer.core.Countdown
import com.snkb.chieftimer.core.Finish
import com.snkb.chieftimer.core.FooterTone
import com.snkb.chieftimer.core.GameIds
import com.snkb.chieftimer.core.RowButton
import com.snkb.chieftimer.core.RowKind
import com.snkb.chieftimer.core.WidgetActions
import com.snkb.chieftimer.core.WidgetModel
import com.snkb.chieftimer.core.WidgetRow
import com.snkb.chieftimer.locale.LanguageManager
import com.snkb.chieftimer.sync.ClockTowerTracking
import com.snkb.chieftimer.sync.SyncActivity
import kotlin.math.roundToInt

/** Maps a [WidgetModel] onto Taverna Clash widget layouts (`widget_root_scroll.xml`, `widget_row.xml`, `widget_tile.xml`). */
class WidgetRenderer(private val context: Context) {

    private val pkg = context.packageName
    private val icons = WidgetIcons.get(context)
    private val density = context.resources.displayMetrics.density
    private val lctx get() = LanguageManager.wrap(context)
    private val lilitaTypeface: Typeface by lazy {
        runCatching { ResourcesCompat.getFont(context, R.font.lilita_one) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    }

    data class Palette(
        @param:DrawableRes val panel: Int,
        @param:DrawableRes val headerBg: Int,
        @param:DrawableRes val rowSlot: Int,
        @param:DrawableRes val rowDone: Int,
        @param:DrawableRes val pillOn: Int,
        @param:DrawableRes val pillOff: Int,
        @param:DrawableRes val iconSlot: Int,
        @param:DrawableRes val syncButton: Int,
        @param:DrawableRes val plusButton: Int,
        @param:DrawableRes val helperButton: Int,
        val text: Int,
        val sub: Int,
        val gold: Int,
        val goblin: Int,
        val idle: Int,
        val error: Int,
        val syncText: Int,
        val fillId: Int = R.id.row_fill,
        val isMaterial: Boolean = false,
        val isGlass: Boolean = false,
        val pillTextOn: Int = 0xFF2B1703.toInt(),
        val ringRim: Int = 0xFF4D4339.toInt(),
        val ringBg: Int = 0xFF191512.toInt(),
        val ringPrimaryTop: Int = 0xFF74F043.toInt(),
        val ringPrimaryBot: Int = 0xFF259918.toInt(),
        val ringSecondaryTop: Int = 0xFFFA78FF.toInt(),
        val ringSecondaryBot: Int = 0xFF8E1DC4.toInt(),
        val ringTertiaryTop: Int = 0xFFFFE47A.toInt(),
        val ringTertiaryBot: Int = 0xFFC98314.toInt(),
    )

    private val ROW_FILLS = intArrayOf(
        R.id.row_fill,
        R.id.row_fill_clash,
        R.id.row_fill_dark,
        R.id.row_fill_mat_1,
        R.id.row_fill_mat_2,
        R.id.row_fill_mat_3,
        R.id.row_fill_glass_dark,
        R.id.row_fill_glass_light,
    )

    internal fun isNight(): Boolean =
        (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    private fun showFillForTone(v: RemoteViews, tone: Int, t: Palette): Int {
        val targetId = when {
            t.isGlass -> if (isNight()) R.id.row_fill_glass_dark else R.id.row_fill_glass_light
            t.isMaterial -> when (tone) {
                TONE_ELIXIR -> R.id.row_fill_mat_2
                TONE_GOLD -> R.id.row_fill_mat_3
                else -> R.id.row_fill_mat_1
            }
            else -> when (tone) {
                TONE_ELIXIR -> R.id.row_fill_clash // mapped to @drawable/row_fill_tavern_elixir
                TONE_GOLD -> R.id.row_fill_dark    // mapped to @drawable/row_fill_tavern_gold
                else -> R.id.row_fill              // mapped to @drawable/row_fill_tavern_green
            }
        }
        ROW_FILLS.forEach { v.setViewVisibility(it, if (it == targetId) View.VISIBLE else View.GONE) }
        return targetId
    }

    /** Taverna Clash, Taverna Escura, Material You (3D Dynamic), or Material AMOLED (#000000 3D Dynamic). */
    internal fun palette(theme: String): Palette {
        if (com.snkb.chieftimer.core.WinterVillage.isWinter(theme)) {
            if (!WinterVillageGate.active(context)) {
                return palette(WinterVillageGate.previous(context, 0))
            }
            return Palette(
                panel = R.drawable.widget_panel_xmas,
                headerBg = R.drawable.widget_header_xmas,
                rowSlot = R.drawable.row_slot_xmas,
                rowDone = R.drawable.row_done_xmas,
                pillOn = R.drawable.pill_on_xmas,
                pillOff = R.drawable.pill_off_xmas,
                iconSlot = R.drawable.icon_slot_xmas,
                syncButton = R.drawable.btn_sync_xmas,
                plusButton = R.drawable.btn_plus_xmas,
                helperButton = R.drawable.btn_helper_xmas,
                text = 0xFFF4FAFF.toInt(),
                sub = 0xFFCBE6FA.toInt(),
                gold = 0xFFFFE082.toInt(),
                goblin = 0xFF80ED99.toInt(),
                idle = 0xFFF4FAFF.toInt(),
                error = 0xFFFF8A80.toInt(),
                syncText = 0xFFFFFFFF.toInt(),
                isMaterial = false,
                pillTextOn = 0xFF102235.toInt(),
                ringRim = 0x80BAE6FD.toInt(),
                ringBg = 0x99102235.toInt(),
                ringPrimaryTop = 0xFF74F043.toInt(),
                ringPrimaryBot = 0xFF259918.toInt(),
                ringSecondaryTop = 0xFFFA78FF.toInt(),
                ringSecondaryBot = 0xFF8E1DC4.toInt(),
                ringTertiaryTop = 0xFFFFE47A.toInt(),
                ringTertiaryBot = 0xFFC98314.toInt(),
            )
        }
        if (WidgetGlass.isFrost(theme)) {
            return Palette(
                panel = R.drawable.widget_panel_frost,
                headerBg = R.drawable.widget_header_glass,
                rowSlot = R.drawable.row_slot_frost,
                rowDone = R.drawable.row_done_frost,
                pillOn = R.drawable.pill_on_frost,
                pillOff = R.drawable.pill_off_frost,
                iconSlot = R.drawable.icon_slot_frost,
                syncButton = R.drawable.btn_sync_frost,
                plusButton = R.drawable.btn_plus_frost,
                helperButton = R.drawable.btn_helper_frost,
                text = context.getColor(R.color.g_text),
                sub = context.getColor(R.color.g_sub),
                gold = context.getColor(R.color.g_gold),
                goblin = context.getColor(R.color.g_goblin),
                idle = context.getColor(R.color.g_idle),
                error = context.getColor(R.color.g_error),
                syncText = context.getColor(R.color.g_sync_text),
                isMaterial = false,
                isGlass = true,
                pillTextOn = context.getColor(R.color.g_sync_text),
                ringRim = context.getColor(R.color.f_slot_edge),
                ringBg = context.getColor(R.color.f_icon_slot),
            )
        }
        if (WidgetGlass.isLiquid(theme)) {
            return Palette(
                panel = R.drawable.widget_panel_liquid,
                headerBg = R.drawable.widget_header_glass,
                rowSlot = R.drawable.row_slot_liquid,
                rowDone = R.drawable.row_done_liquid,
                pillOn = R.drawable.pill_on_liquid,
                pillOff = R.drawable.pill_off_liquid,
                iconSlot = R.drawable.icon_slot_liquid,
                syncButton = R.drawable.btn_sync_liquid,
                plusButton = R.drawable.btn_plus_liquid,
                helperButton = R.drawable.btn_helper_liquid,
                text = context.getColor(R.color.g_text),
                sub = context.getColor(R.color.g_sub),
                gold = context.getColor(R.color.g_gold),
                goblin = context.getColor(R.color.g_goblin),
                idle = context.getColor(R.color.g_idle),
                error = context.getColor(R.color.g_error),
                syncText = context.getColor(R.color.g_sync_text),
                isMaterial = false,
                isGlass = true,
                pillTextOn = context.getColor(R.color.g_sync_text),
                ringRim = context.getColor(R.color.l_slot_edge),
                ringBg = context.getColor(R.color.f_icon_slot),
            )
        }
        if (theme == "material_you" || theme == "black") {
            val isAmoled = theme == "black"
            val api31 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            val accentGold = if (api31) context.getColor(android.R.color.system_accent1_200)
            else if (isAmoled) 0xFFD2ADFF.toInt() else 0xFFA8D8FF.toInt()
            val accentGoblin = if (api31) context.getColor(android.R.color.system_accent2_100)
            else 0xFF9AF0E4.toInt()
            val accentSub = if (api31) context.getColor(android.R.color.system_neutral1_200)
            else 0xFFD6DFEE.toInt()
            val accentIdle = if (api31) context.getColor(android.R.color.system_accent3_200)
            else 0xFFC7BFFF.toInt()
            val pillTextOn = if (api31) context.getColor(android.R.color.system_accent1_900)
            else 0xFF0A1D36.toInt()
            val ringRim = if (isAmoled) {
                0xFF282E3B.toInt()
            } else if (api31) {
                context.getColor(android.R.color.system_neutral2_600)
            } else {
                0xFF3E5278.toInt()
            }
            val ringBg = if (isAmoled) 0xFF020305.toInt() else 0xFF0E1420.toInt()
            val pTop = if (api31) context.getColor(android.R.color.system_accent1_200) else 0xFF85C8FF.toInt()
            val pBot = if (api31) context.getColor(android.R.color.system_accent1_500) else 0xFF1F7ED9.toInt()
            val sTop = if (api31) context.getColor(android.R.color.system_accent3_200) else 0xFFC2B8FF.toInt()
            val sBot = if (api31) context.getColor(android.R.color.system_accent3_500) else 0xFF6B54E0.toInt()
            val tTop = if (api31) context.getColor(android.R.color.system_accent2_200) else 0xFF92E3D8.toInt()
            val tBot = if (api31) context.getColor(android.R.color.system_accent2_500) else 0xFF238F82.toInt()
            return Palette(
                panel = if (isAmoled) R.drawable.widget_panel_material_amoled else R.drawable.widget_panel_material_you,
                headerBg = if (isAmoled) R.drawable.widget_header_material_amoled else R.drawable.widget_header_material_you,
                rowSlot = if (isAmoled) R.drawable.row_slot_material_amoled else R.drawable.row_slot_material_you,
                rowDone = if (isAmoled) R.drawable.row_done_material_amoled else R.drawable.row_done_material_you,
                pillOn = R.drawable.pill_on_material_you,
                pillOff = if (isAmoled) R.drawable.pill_off_material_amoled else R.drawable.pill_off_material_you,
                iconSlot = if (isAmoled) R.drawable.icon_slot_material_amoled else R.drawable.icon_slot_material_you,
                syncButton = R.drawable.btn_sync_material_you,
                plusButton = R.drawable.btn_plus_material_you,
                helperButton = R.drawable.btn_helper_material_you,
                text = 0xFFFFFFFF.toInt(),
                sub = accentSub,
                gold = accentGold,
                goblin = accentGoblin,
                idle = accentIdle,
                error = 0xFFFF7A7A.toInt(),
                syncText = 0xFFFFFFFF.toInt(),
                isMaterial = true,
                pillTextOn = pillTextOn,
                ringRim = ringRim,
                ringBg = ringBg,
                ringPrimaryTop = pTop,
                ringPrimaryBot = pBot,
                ringSecondaryTop = sTop,
                ringSecondaryBot = sBot,
                ringTertiaryTop = tTop,
                ringTertiaryBot = tBot,
            )
        }
        val isDark = theme == "dark"
        return Palette(
            panel = if (isDark) R.drawable.widget_panel_tavern_dark_9p else R.drawable.widget_panel_tavern_9p,
            headerBg = if (isDark) R.drawable.widget_header_tavern_dark else R.drawable.widget_header_tavern,
            rowSlot = if (isDark) R.drawable.row_slot_tavern_dark else R.drawable.row_slot_tavern,
            rowDone = if (isDark) R.drawable.row_done_tavern_dark else R.drawable.row_done_tavern,
            pillOn = R.drawable.pill_on_tavern,
            pillOff = if (isDark) R.drawable.pill_off_tavern_dark else R.drawable.pill_off_tavern,
            iconSlot = R.drawable.icon_slot_tavern,
            syncButton = R.drawable.btn_sync_tavern,
            plusButton = R.drawable.btn_plus_tavern,
            helperButton = R.drawable.btn_helper_tavern,
            text = 0xFFFFFFFF.toInt(),
            sub = if (isDark) 0xFFCFD6E4.toInt() else 0xFFE6D8C3.toInt(),
            gold = 0xFFFFD863.toInt(),
            goblin = 0xFF72EE42.toInt(),
            idle = 0xFFFFB85C.toInt(),
            error = 0xFFFF7A7A.toInt(),
            syncText = 0xFFFFFFFF.toInt(),
        )
    }

    var embedItems: Boolean = true
    private var itemStyle: String? = null

    private fun attachList(rv: RemoteViews, appWidgetId: Int, small: Boolean, cols: Int, model: WidgetModel, live: Boolean) {
        if (embedItems && Build.VERSION.SDK_INT >= 36) {
            val items = runCatching {
                val factory = WidgetListService.Factory(context, appWidgetId, small, cols, WidgetListService.Preset(model, live, itemStyle))
                factory.onCreate()
                factory.onDataSetChanged()
                val b = RemoteViews.RemoteCollectionItems.Builder().setViewTypeCount(8).setHasStableIds(false)
                for (i in 0 until factory.getCount()) b.addItem(i.toLong(), factory.getViewAt(i))
                b.build()
            }.getOrNull()
            if (items != null) {
                rv.setRemoteAdapter(R.id.list, items)
                rv.setPendingIntentTemplate(R.id.list, tapTemplate())
                listPaths[appWidgetId] = "rows sent with the widget (${items.itemCount})"
                return
            }
        }
        listPaths[appWidgetId] = "rows from the list service"
        val adapter = Intent(context, WidgetListService::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            .putExtra(WidgetListService.EXTRA_COLS, cols)
        if (small) adapter.putExtra(WidgetListService.EXTRA_SMALL, true)
        adapter.data = Uri.parse(adapter.toUri(Intent.URI_INTENT_SCHEME))
        rv.setRemoteAdapter(R.id.list, adapter)
        rv.setPendingIntentTemplate(R.id.list, tapTemplate())
    }

    fun render(
        model: WidgetModel,
        liveCountdown: Boolean,
        options: Bundle?,
        style: String = "list",
        appWidgetId: Int = 0,
        multipleAccounts: Boolean = false,
    ): RemoteViews {
        val resolvedStyle = if (style == com.snkb.chieftimer.data.StateRepository.WIDGET_STYLE_TILES) {
            com.snkb.chieftimer.data.StateRepository.WIDGET_STYLE_TILES
        } else {
            com.snkb.chieftimer.data.StateRepository.WIDGET_STYLE_LIST
        }
        itemStyle = resolvedStyle
        val heightDp = reportedHeightDp(options) ?: 320
        val isSmall = heightDp < 185
        if (resolvedStyle == com.snkb.chieftimer.data.StateRepository.WIDGET_STYLE_TILES) {
            return renderLarge(model, liveCountdown, options, appWidgetId, multipleAccounts)
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (isSmall) renderSmall(model, liveCountdown, options, appWidgetId, multipleAccounts)
            else renderLarge(model, liveCountdown, options, appWidgetId, multipleAccounts)
        } else {
            if (isSmall) renderSmall(model, liveCountdown, options, appWidgetId, multipleAccounts)
            else renderLarge(model, liveCountdown, options, appWidgetId, multipleAccounts)
        }
    }

    private fun bindHeaderTownHall(rv: RemoteViews, townHall: Int?, townHallTheme: String?, sizeDp: Int) {
        val px = (sizeDp * density).roundToInt()
        val thBmp = townHall?.let { icons.townHall(it, px, townHallTheme) ?: icons.bitmapForLevel(1000001, it, px) }
        if (thBmp != null) {
            rv.setImageViewBitmap(R.id.who_th_icon, thBmp)
            rv.setViewVisibility(R.id.who_th_icon, View.VISIBLE)
        } else {
            rv.setViewVisibility(R.id.who_th_icon, View.GONE)
        }
    }

    private fun bindHeaderChrome(
        rv: RemoteViews,
        model: WidgetModel,
        t: Palette,
        thSizeDp: Int,
        appWidgetId: Int,
        multipleAccounts: Boolean,
    ) {
        val openApp = openAppPendingIntent(context, appWidgetId.coerceAtLeast(1), model.accountTag)
        WidgetGlass.panel(context, rv, appWidgetId, t.panel)
        rv.setInt(R.id.header, "setBackgroundResource", t.headerBg)
        rv.setOnClickPendingIntent(R.id.panel, openApp)
        rv.setOnClickPendingIntent(R.id.header, openApp)
        rv.setInt(R.id.sync_button, "setBackgroundResource", t.syncButton)
        rv.setInt(R.id.sync_icon, "setColorFilter", t.syncText)
        rv.setOnClickPendingIntent(R.id.sync_button, syncIntent())
        bindHeaderTownHall(rv, model.townHall, model.townHallTheme, thSizeDp)
        val isSmall = thSizeDp <= 24
        val headerParts = buildList {
            add(WidgetTextImage.Part(model.playerName, if (isSmall) 14f else 16.5f, t.text))
            model.townHall?.let { th ->
                val prefix = if (lctx.resources.configuration.locales[0]?.language == "pt") " · CV$th" else " · TH$th"
                add(WidgetTextImage.Part(prefix, if (isSmall) 11.5f else 13.5f, t.gold))
            }
            if (multipleAccounts) add(WidgetTextImage.Part(" ⇄", if (isSmall) 11.5f else 13.5f, t.sub))
        }
        rv.setTextViewText(R.id.who, title(model, t, multipleAccounts))
        rv.setTextColor(R.id.who, t.text)
        WidgetTextImage.apply(
            context,
            rv,
            R.id.who,
            R.id.who_img,
            headerParts,
            maxWidthDp = 210f,
            heightDp = if (isSmall) 19f else 22f,
        )
        if (multipleAccounts && appWidgetId > 0) {
            val sw = switchAccountIntent(appWidgetId)
            rv.setOnClickPendingIntent(R.id.who, sw)
            rv.setOnClickPendingIntent(R.id.who_img, sw)
            rv.setOnClickPendingIntent(R.id.who_th_icon, sw)
        } else {
            rv.setOnClickPendingIntent(R.id.who, openApp)
            rv.setOnClickPendingIntent(R.id.who_img, openApp)
            rv.setOnClickPendingIntent(R.id.who_th_icon, openApp)
        }
    }

    private fun renderLarge(
        model: WidgetModel,
        liveCountdown: Boolean,
        options: Bundle?,
        appWidgetId: Int,
        multipleAccounts: Boolean = false,
    ): RemoteViews {
        val rv = RemoteViews(pkg, R.layout.widget_root_scroll)
        val t = palette(model.widgetTheme)
        bindHeaderChrome(rv, model, t, 30, appWidgetId, multipleAccounts)
        val syncLabel = lctx.getString(R.string.widget_sync)
        rv.setTextViewText(R.id.lbl_sync, syncLabel)
        rv.setTextColor(R.id.lbl_sync, t.syncText)
        WidgetTextImage.apply(
            context, rv, R.id.lbl_sync, R.id.lbl_sync_img,
            listOf(WidgetTextImage.Part(syncLabel, 12.5f, t.syncText)),
            maxWidthDp = 90f, heightDp = 15f, shadow = false,
        )

        if (!model.hasData) {
            rv.setViewVisibility(R.id.content, View.GONE)
            rv.setViewVisibility(R.id.empty, View.VISIBLE)
            rv.setOnClickPendingIntent(R.id.empty, syncIntent())
            rv.setTextViewText(R.id.empty_text, if (model.syncFailed) model.text.syncFailed else model.text.noData)
            rv.setTextColor(R.id.empty_text, t.text)
            val hint = lctx.getString(R.string.widget_no_data_hint)
            rv.setTextViewText(R.id.lbl_no_data_hint, hint)
            rv.setTextColor(R.id.lbl_no_data_hint, t.sub)
            WidgetTextImage.apply(
                context, rv, R.id.lbl_no_data_hint, R.id.lbl_no_data_hint_img,
                listOf(WidgetTextImage.Part(hint, 12f, t.sub)),
                maxWidthDp = 230f, heightDp = 15f, shadow = false,
            )
            return rv
        }
        rv.setViewVisibility(R.id.empty, View.GONE)
        rv.setViewVisibility(R.id.content, View.VISIBLE)

        attachList(rv, appWidgetId, small = false, cols = tileColumns(options), model = model, live = liveCountdown)

        val openApp = openAppPendingIntent(context, appWidgetId.coerceAtLeast(1), model.accountTag)
        rv.setTextViewText(R.id.foot_left, footer(model, t))
        rv.setTextColor(R.id.foot_left, t.sub)
        rv.setTextViewText(R.id.foot_right, model.footerRight)
        rv.setTextColor(R.id.foot_right, t.sub)
        val widthDp = (options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0).let { if (it > 0) it.toFloat() else 300f }
        WidgetTextImage.applyLines(
            context, rv, R.id.foot_left, R.id.foot_left_img,
            footerLines(model, t), maxWidthDp = (widthDp - 125f).coerceAtLeast(120f), shadow = false,
        )
        WidgetTextImage.apply(
            context, rv, R.id.foot_right, R.id.foot_right_img,
            listOf(WidgetTextImage.Part(model.footerRight, 11f, t.sub)),
            maxWidthDp = 110f, heightDp = 14f, shadow = false,
        )
        rv.setOnClickPendingIntent(R.id.foot_left, openApp)
        rv.setOnClickPendingIntent(R.id.foot_left_img, openApp)
        rv.setOnClickPendingIntent(R.id.foot_right, openApp)
        rv.setOnClickPendingIntent(R.id.foot_right_img, openApp)
        return rv
    }

    private fun footerLines(model: WidgetModel, t: Palette): List<List<WidgetTextImage.Part>> {
        val lines = ArrayList<MutableList<WidgetTextImage.Part>>().apply { add(ArrayList()) }
        for (part in model.footerLeft) {
            val color = when (part.tone) {
                FooterTone.NORMAL -> t.sub
                FooterTone.IDLE -> t.idle
                FooterTone.ERROR -> t.error
            }
            part.text.split('\n').forEachIndexed { i, piece ->
                if (i > 0) lines.add(ArrayList())
                if (piece.isNotEmpty()) lines.last().add(WidgetTextImage.Part(piece, 11f, color))
            }
        }
        return lines
    }

    fun minHeaderView(h: ListItem.Header, model: WidgetModel): RemoteViews = headerView(h, model, palette(model.widgetTheme))

    fun minRowView(source: WidgetRow, model: WidgetModel, live: Boolean): RemoteViews =
        timerView(source, model, live, palette(model.widgetTheme), compact = false, tone = TONE_GREEN)

    private fun renderSmall(
        model: WidgetModel,
        liveCountdown: Boolean,
        options: Bundle?,
        appWidgetId: Int,
        multipleAccounts: Boolean = false,
    ): RemoteViews {
        val rv = RemoteViews(pkg, R.layout.widget_root_small)
        val sync = syncIntent()
        val t = palette(model.widgetTheme)
        bindHeaderChrome(rv, model, t, 22, appWidgetId, multipleAccounts)

        if (!model.hasData) {
            rv.setViewVisibility(R.id.content, View.GONE)
            rv.setViewVisibility(R.id.empty, View.VISIBLE)
            rv.setOnClickPendingIntent(R.id.empty, syncIntent())
            rv.setTextViewText(R.id.empty_text, if (model.syncFailed) model.text.syncFailed else model.text.noData)
            rv.setTextColor(R.id.empty_text, t.text)
            return rv
        }
        rv.setViewVisibility(R.id.empty, View.GONE)
        rv.setViewVisibility(R.id.content, View.VISIBLE)

        attachList(rv, appWidgetId, small = true, cols = TILES_PER_ROW, model = model, live = liveCountdown)
        return rv
    }

    /**
     * Renders the 3D Glowing Circular Progress Ring + Official Building/Troop/Pet Icon + Stroked % Label
     * onto a sharp anti-aliased Bitmap for Modo Grid (`widget_tile.xml`).
     */
    private fun drawTavernTileRingBitmap(row: WidgetRow, tone: Int, t: Palette): Bitmap {
        val sz = (48 * density).roundToInt().coerceAtLeast(64)
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val stroke = sz * 0.105f
        val pad = stroke * 0.72f
        val arcRect = RectF(pad, pad, sz - pad, sz - pad)

        // 1. Dark recessed circular channel + subtle beveled rim
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke + 2f * density
            color = t.ringRim
            strokeCap = Paint.Cap.ROUND
        }
        c.drawArc(arcRect, 125f, 290f, false, rimPaint)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            color = t.ringBg
            strokeCap = Paint.Cap.ROUND
        }
        c.drawArc(arcRect, 125f, 290f, false, trackPaint)

        // 2. 3D Glowing Colored Progress Arc
        val frac = if (row.kind == RowKind.COMPLETED) 1f else row.progress.coerceIn(0f, 1f)
        val sweep = 290f * maxOf(0.04f, frac)
        val (topCol, botCol) = when (tone) {
            TONE_ELIXIR -> t.ringSecondaryTop to t.ringSecondaryBot
            TONE_GOLD -> t.ringTertiaryTop to t.ringTertiaryBot
            else -> t.ringPrimaryTop to t.ringPrimaryBot
        }
        val progPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            shader = LinearGradient(0f, 0f, 0f, sz.toFloat(), topCol, botCol, Shader.TileMode.CLAMP)
        }
        c.drawArc(arcRect, 125f, sweep, false, progPaint)

        // Specular highlight along progress arc
        val hiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (stroke * 0.28f).coerceAtLeast(1.5f)
            strokeCap = Paint.Cap.ROUND
            color = 0x55FFFFFF
        }
        c.drawArc(arcRect, 125f, sweep, false, hiPaint)

        // 3. Official 3D Game Icon centered inside the ring
        val iconSz = (sz * 0.58f).roundToInt().coerceAtLeast(24)
        val iconBmp = row.iconIds.firstNotNullOfOrNull { icons.bitmapForLevel(it, row.iconLevel, iconSz) }
        if (iconBmp != null) {
            val ix = (sz - iconBmp.width) / 2f
            val iy = (sz - iconBmp.height) / 2f - sz * 0.03f
            c.drawBitmap(iconBmp, ix, iy, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        } else {
            val initPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = lilitaTypeface
                textSize = sz * 0.24f
                textAlign = Paint.Align.CENTER
                color = t.gold
            }
            c.drawText(row.initials, sz / 2f, sz * 0.54f, initPaint)
        }

        // 4. High-Contrast Pill Badge + Outlined Percentage Label at bottom of ring (e.g. "90%")
        val pctText = "${(frac * 100).roundToInt()}%"
        val textSz = sz * 0.22f
        val fillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = lilitaTypeface
            textSize = textSz
            textAlign = Paint.Align.CENTER
            style = Paint.Style.FILL
            color = if (t.isMaterial) t.gold else 0xFFFFEA9F.toInt()
        }
        val tw = fillTextPaint.measureText(pctText)
        val pillH = textSz * 1.24f
        val pillW = (tw + sz * 0.18f).coerceAtLeast(sz * 0.44f)
        val pillTop = sz - pillH - 1f * density
        val pillRect = RectF((sz - pillW) / 2f, pillTop, (sz + pillW) / 2f, sz - 1f * density)
        val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = 0xEB0C0E12.toInt()
        }
        val pillRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.1f * density
            color = (t.gold and 0x00FFFFFF) or 0xB3000000.toInt()
        }
        c.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillBgPaint)
        c.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillRimPaint)

        val py = pillRect.centerY() - (fillTextPaint.descent() + fillTextPaint.ascent()) / 2f
        val strokeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = lilitaTypeface
            textSize = textSz
            textAlign = Paint.Align.CENTER
            style = Paint.Style.STROKE
            strokeWidth = 2.6f * density
            strokeJoin = Paint.Join.ROUND
            color = 0xFF0A0602.toInt()
        }
        c.drawText(pctText, sz / 2f, py, strokeTextPaint)
        c.drawText(pctText, sz / 2f, py, fillTextPaint)

        return bmp
    }

    private fun tile(model: WidgetRow, live: Boolean, nowMs: Long, elapsed: Long, accountTag: String, t: Palette, tone: Int): RemoteViews {
        val row = if (model.kind == RowKind.RUNNING && model.finishAt != null && Finish.isDone(model.finishAt, nowMs / 1000)) {
            model.copy(kind = RowKind.COMPLETED, button = RowButton.NONE, remaining = 0, progress = 1f)
        } else {
            model
        }
        val v = RemoteViews(pkg, R.layout.widget_tile)
        v.setInt(R.id.tile, "setBackgroundResource", if (row.kind == RowKind.COMPLETED) t.rowDone else t.rowSlot)
        tap(v, R.id.tile, WidgetActions.OPEN, "app", accountTag, true)
        v.setViewVisibility(R.id.tile_ring, View.GONE)
        v.setViewVisibility(R.id.tile_initials, View.GONE)
        v.setViewVisibility(R.id.tile_goblin, View.GONE)
        v.setViewVisibility(R.id.tile_btn, View.GONE)
        v.setViewVisibility(R.id.tile_btn_icon, View.GONE)
        v.setViewVisibility(R.id.tile_btn_text, View.VISIBLE)
        v.setTextViewText(R.id.tile_btn_text, "+")
        v.setTextColor(R.id.tile_btn_text, 0xFFFFFFFF.toInt())

        val ringBmp = drawTavernTileRingBitmap(row, tone, t)
        v.setImageViewBitmap(R.id.tile_icon, ringBmp)
        v.setViewVisibility(R.id.tile_icon, View.VISIBLE)

        if (row.goblin) {
            v.setImageViewResource(R.id.tile_goblin, R.drawable.goblin_builder)
            v.setViewVisibility(R.id.tile_goblin, View.VISIBLE)
        }
        if (row.button != RowButton.NONE && row.jobKey != null) {
            v.setViewVisibility(R.id.tile_btn, View.VISIBLE)
            tap(v, R.id.tile_btn, WidgetActions.HELPER, row.jobKey, accountTag, true)
            when (row.button) {
                RowButton.LINK -> v.setInt(R.id.tile_btn, "setBackgroundResource", t.plusButton)
                else -> {
                    v.setInt(R.id.tile_btn, "setBackgroundResource", t.helperButton)
                    val name = if (row.button == RowButton.APPRENTICE) "apprentice" else "lab_assistant"
                    val badge = icons.bitmap(name, (15 * density).roundToInt())
                    if (badge != null) {
                        v.setImageViewBitmap(R.id.tile_btn_icon, badge)
                        v.setViewVisibility(R.id.tile_btn_icon, View.VISIBLE)
                        v.setViewVisibility(R.id.tile_btn_text, View.GONE)
                    } else {
                        v.setTextViewText(R.id.tile_btn_text, "H")
                        v.setTextColor(R.id.tile_btn_text, t.gold)
                        v.setTextViewTextSize(R.id.tile_btn_text, android.util.TypedValue.COMPLEX_UNIT_DIP, 9.5f)
                    }
                }
            }
        }
        v.setTextViewText(R.id.tile_name, row.name)
        v.setTextColor(R.id.tile_name, t.text)
        WidgetTextImage.apply(
            context, v, R.id.tile_name, R.id.tile_name_img,
            listOf(WidgetTextImage.Part(row.name, 10.5f, t.text)),
            maxWidthDp = 96f, heightDp = 13f, shadow = true,
        )
        val level = row.levelText?.takeIf { row.kind == RowKind.RUNNING }
        if (level != null) {
            val lvlStr = (if (row.showArrow) "\u2192 " else "") + level
            v.setViewVisibility(R.id.tile_level, View.VISIBLE)
            v.setTextViewText(R.id.tile_level, lvlStr)
            v.setTextColor(R.id.tile_level, t.gold)
            WidgetTextImage.apply(
                context, v, R.id.tile_level, R.id.tile_level_img,
                listOf(WidgetTextImage.Part(lvlStr, 9.5f, t.gold)),
                maxWidthDp = 80f, heightDp = 12f, shadow = false,
            )
        } else {
            v.setViewVisibility(R.id.tile_level, View.GONE)
            v.setViewVisibility(R.id.tile_level_img, View.GONE)
        }
        v.setTextColor(R.id.tile_chrono, t.gold)
        v.setTextColor(R.id.tile_text, t.gold)

        val segment = if (row.kind == RowKind.RUNNING && live) row.finishAt?.let { Countdown.segment(it, nowMs, row.text.day) } else null
        if (segment != null) {
            v.setViewVisibility(R.id.tile_chrono, View.VISIBLE)
            v.setViewVisibility(R.id.tile_text, View.GONE)
            v.setViewVisibility(R.id.tile_text_img, View.GONE)
            v.setChronometer(R.id.tile_chrono, elapsed + segment.chronometerMs, segment.format, true)
            v.setChronometerCountDown(R.id.tile_chrono, true)
        } else {
            v.setViewVisibility(R.id.tile_chrono, View.GONE)
            v.setViewVisibility(R.id.tile_text, View.VISIBLE)
            v.setTextViewText(R.id.tile_text, row.staticStatus)
            WidgetTextImage.apply(
                context, v, R.id.tile_text, R.id.tile_text_img,
                listOf(WidgetTextImage.Part(row.staticStatus, 10.5f, t.gold)),
                maxWidthDp = 80f, heightDp = 13f, shadow = false,
            )
        }
        return v
    }

    private fun staticTime(v: RemoteViews, text: CharSequence, color: Int, compact: Boolean) {
        v.setViewVisibility(R.id.row_text, View.VISIBLE)
        v.setTextViewText(R.id.row_text, text)
        v.setTextColor(R.id.row_text, color)
        WidgetTextImage.apply(
            context, v, R.id.row_text, R.id.row_text_img,
            listOf(WidgetTextImage.Part(text.toString(), if (compact) 11f else 12f, color)),
            maxWidthDp = 110f, heightDp = if (compact) 14f else 15f, shadow = false,
        )
    }

    private fun row(
        model: WidgetRow,
        compact: Boolean,
        live: Boolean,
        nowMs: Long,
        elapsed: Long,
        accountTag: String,
        t: Palette,
        inList: Boolean = false,
        tone: Int = TONE_GREEN,
        timeFormat: String = "countdown",
    ): RemoteViews {
        val row = if (model.kind == RowKind.RUNNING && model.finishAt != null && Finish.isDone(model.finishAt, nowMs / 1000)) {
            model.copy(kind = RowKind.COMPLETED, button = RowButton.NONE, remaining = 0, progress = 1f)
        } else {
            model
        }
        val v = RemoteViews(pkg, if (compact) R.layout.widget_row_compact else R.layout.widget_row)
        val fillId = showFillForTone(v, tone, t)
        val iconPx = ((if (compact) 23 else 27) * density).roundToInt()
        if (inList) {
            v.setViewVisibility(R.id.row_icon, View.GONE)
            v.setViewVisibility(R.id.row_initials, View.VISIBLE)
            v.setViewVisibility(R.id.row_goblin, View.GONE)
            v.setViewVisibility(R.id.row_goblin_icon, View.GONE)
            v.setViewVisibility(R.id.row_level, View.VISIBLE)
            v.setViewVisibility(R.id.row_bar_wrap, View.VISIBLE)
            v.setViewVisibility(R.id.row_pct, View.VISIBLE)
            v.setViewVisibility(R.id.row_clock, View.GONE)
            v.setViewVisibility(R.id.row_chrono, View.VISIBLE)
            v.setViewVisibility(R.id.row_text, View.GONE)
            v.setViewVisibility(R.id.row_text_img, View.GONE)
            v.setViewVisibility(R.id.row_check, View.GONE)
            v.setViewVisibility(R.id.row_btn, View.VISIBLE)
            v.setViewVisibility(R.id.row_btn_icon, View.GONE)
            v.setViewVisibility(R.id.row_btn_text, View.VISIBLE)
            v.setTextViewText(R.id.row_btn_text, "+")
            v.setTextColor(R.id.row_btn_text, 0xFFFFFFFF.toInt())
            v.setTextViewTextSize(R.id.row_btn_text, android.util.TypedValue.COMPLEX_UNIT_DIP, if (compact) 13f else 15f)
            v.setInt(R.id.row_btn, "setBackgroundResource", t.plusButton)
        }
        v.setInt(R.id.row, "setBackgroundResource", if (row.kind == RowKind.RUNNING) t.rowSlot else t.rowDone)
        v.setInt(R.id.row_icon_slot, "setBackgroundResource", t.iconSlot)
        tap(v, R.id.row, WidgetActions.OPEN, "app", accountTag, inList)

        val icon = row.iconIds.firstNotNullOfOrNull { icons.bitmapForLevel(it, row.iconLevel, iconPx) }
        if (icon != null) {
            v.setImageViewBitmap(R.id.row_icon, icon)
            v.setViewVisibility(R.id.row_icon, View.VISIBLE)
            v.setViewVisibility(R.id.row_initials, View.GONE)
        } else {
            v.setTextViewText(R.id.row_initials, row.initials)
            v.setTextColor(R.id.row_initials, t.gold)
        }

        // Goblin Builder is shown via his portrait in the round slot at the end of the row (below).
        v.setViewVisibility(R.id.row_arrow, View.GONE)
        v.setViewVisibility(R.id.row_level, View.GONE)
        val fullTitle: CharSequence = if (row.levelText != null) {
            SpannableStringBuilder(row.name).apply {
                val start = length
                append(if (row.showArrow) "  \u2192 ${row.levelText}" else " ${row.levelText}")
                setSpan(ForegroundColorSpan(t.gold), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(RelativeSizeSpan(0.90f), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        } else {
            row.name
        }
        v.setTextViewText(R.id.row_name, fullTitle)
        v.setTextColor(R.id.row_name, t.text)
        val rowParts = buildList {
            add(WidgetTextImage.Part(row.name, if (compact) 11.5f else 12.5f, t.text))
            if (row.levelText != null) {
                val lvlStr = if (row.showArrow) "  \u2192 ${row.levelText}" else " ${row.levelText}"
                add(WidgetTextImage.Part(lvlStr, if (compact) 10f else 11f, t.gold))
            }
        }
        WidgetTextImage.apply(
            context,
            v,
            R.id.row_name,
            R.id.row_name_img,
            rowParts,
            maxWidthDp = 200f,
            heightDp = if (compact) 15f else 16f,
        )
        v.setTextColor(R.id.row_pct, if (t.isMaterial) t.gold else 0xFFFFE89E.toInt())
        v.setTextColor(R.id.row_chrono, t.text)
        v.setTextColor(R.id.row_text, t.gold)

        when (row.kind) {
            RowKind.RUNNING -> {
                val pctInt = (row.progress.coerceIn(0f, 1f) * 100).roundToInt()
                val barProg = (row.progress.coerceIn(0.04f, 1f) * 1000).roundToInt()
                v.setViewVisibility(R.id.row_bar_wrap, View.VISIBLE)
                v.setProgressBar(fillId, 1000, barProg, false)
                v.setTextViewText(R.id.row_pct, "$pctInt%")
                val clockPx = (12 * density).roundToInt()
                val clockBmp = icons.bitmap(com.snkb.chieftimer.core.ClockSteps.assetName(row.progress), clockPx)
                    ?: icons.bitmap("clock", clockPx)
                if (clockBmp != null) {
                    v.setImageViewBitmap(R.id.row_clock, clockBmp)
                    v.setViewVisibility(R.id.row_clock, View.VISIBLE)
                } else {
                    v.setViewVisibility(R.id.row_clock, View.GONE)
                }
                val locale = lctx.resources.configuration.locales[0] ?: Locale.getDefault()
                val finishLbl = row.finishAt?.let { Countdown.finishLabel(it, nowMs / 1000L, locale = locale) }
                val segment = if (live && timeFormat != "finish") row.finishAt?.let { Countdown.segment(it, nowMs, row.text.day) } else null
                when {
                    timeFormat == "finish" && finishLbl != null -> {
                        v.setViewVisibility(R.id.row_chrono, View.GONE)
                        staticTime(v, finishLbl, t.gold, compact)
                    }
                    segment != null -> {
                        val fmt = if (timeFormat == "both" && finishLbl != null) "${segment.format} · $finishLbl" else segment.format
                        v.setChronometer(R.id.row_chrono, elapsed + segment.chronometerMs, fmt, true)
                        v.setChronometerCountDown(R.id.row_chrono, true)
                        v.setViewVisibility(R.id.row_chrono, View.VISIBLE)
                        v.setViewVisibility(R.id.row_text, View.GONE)
                        v.setViewVisibility(R.id.row_text_img, View.GONE)
                    }
                    else -> {
                        val txt = if (timeFormat == "both" && finishLbl != null) "${row.staticStatus} · $finishLbl" else row.staticStatus
                        v.setViewVisibility(R.id.row_chrono, View.GONE)
                        if (live) {
                            v.setViewVisibility(R.id.row_text, View.VISIBLE)
                            v.setViewVisibility(R.id.row_text_img, View.GONE)
                            v.setTextViewText(R.id.row_text, txt)
                        } else {
                            staticTime(v, txt, t.gold, compact)
                        }
                    }
                }
            }
            RowKind.COMPLETED, RowKind.IDLE -> {
                ROW_FILLS.forEach { v.setViewVisibility(it, View.GONE) }
                v.setViewVisibility(R.id.row_bar_wrap, View.GONE)
                v.setViewVisibility(R.id.row_pct, View.GONE)
                v.setViewVisibility(R.id.row_clock, View.GONE)
                v.setViewVisibility(R.id.row_chrono, View.GONE)
                staticTime(v, row.staticStatus, t.gold, compact)
                if (row.kind == RowKind.COMPLETED) v.setViewVisibility(R.id.row_check, View.VISIBLE)
            }
        }

        if (row.button != RowButton.NONE && row.jobKey != null && !row.goblin) {
            tap(v, R.id.row_btn, WidgetActions.HELPER, row.jobKey, accountTag, inList)
        }
        if (row.goblin) {
            v.setViewVisibility(R.id.row_btn, View.VISIBLE)
            v.setInt(R.id.row_btn, "setBackgroundResource", t.helperButton)
            v.setImageViewResource(R.id.row_btn_icon, R.drawable.goblin_builder)
            v.setViewVisibility(R.id.row_btn_icon, View.VISIBLE)
            v.setViewVisibility(R.id.row_btn_text, View.GONE)
            return v
        }
        when (row.button) {
            RowButton.NONE -> v.setViewVisibility(R.id.row_btn, View.INVISIBLE)
            RowButton.LINK -> v.setInt(R.id.row_btn, "setBackgroundResource", t.plusButton)
            RowButton.APPRENTICE, RowButton.LAB_ASSISTANT -> {
                v.setInt(R.id.row_btn, "setBackgroundResource", t.helperButton)
                val name = if (row.button == RowButton.APPRENTICE) "apprentice" else "lab_assistant"
                val badge = icons.bitmap(name, ((if (compact) 18 else 21) * density).roundToInt())
                if (badge != null) {
                    v.setImageViewBitmap(R.id.row_btn_icon, badge)
                    v.setViewVisibility(R.id.row_btn_icon, View.VISIBLE)
                    v.setViewVisibility(R.id.row_btn_text, View.GONE)
                } else {
                    v.setTextViewText(R.id.row_btn_text, "H")
                    v.setTextColor(R.id.row_btn_text, t.gold)
                    v.setTextViewTextSize(R.id.row_btn_text, android.util.TypedValue.COMPLEX_UNIT_DIP, 10f)
                }
            }
        }
        return v
    }

    private class PillIds(
        @param:IdRes val box: Int,
        @param:IdRes val add: Int,
        @param:IdRes val undo: Int,
        @param:IdRes val icon: Int,
        @param:IdRes val text: Int,
    )

    private fun pillImg(textId: Int): Int = when (textId) {
        R.id.pill_bite_text -> R.id.pill_bite_text_img
        R.id.pill_soup_text -> R.id.pill_soup_text_img
        R.id.pill_bpot_text -> R.id.pill_bpot_text_img
        R.id.pill_rpot_text -> R.id.pill_rpot_text_img
        R.id.pill_ppot_text -> R.id.pill_ppot_text_img
        R.id.pill_ctpot_text -> R.id.pill_ctpot_text_img
        else -> R.id.pill_ct_text_img
    }

    private fun pill(rv: RemoteViews, ids: PillIds, pill: BoostPill, asset: String, @DrawableRes fallback: Int, accountTag: String, t: Palette, inList: Boolean = false) {
        val bmp = icons.bitmap(asset, (14 * density).roundToInt())
        if (bmp != null) rv.setImageViewBitmap(ids.icon, bmp) else rv.setImageViewResource(ids.icon, fallback)
        val txtColor = if (pill.active) t.pillTextOn else t.text
        rv.setTextViewText(ids.text, pill.text)
        rv.setTextColor(ids.text, txtColor)
        WidgetTextImage.apply(
            context, rv, ids.text, pillImg(ids.text),
            listOf(WidgetTextImage.Part(pill.text, 11f, txtColor)),
            maxWidthDp = 70f, heightDp = 14f, shadow = false,
        )
        rv.setInt(ids.box, "setBackgroundResource", if (pill.active || pill.canUndo) t.pillOn else t.pillOff)
        tap(rv, ids.add, WidgetActions.ADD_BOOST, pill.type.name, accountTag, inList)
        rv.setViewVisibility(ids.undo, if (pill.canUndo) View.VISIBLE else View.GONE)
        if (pill.canUndo) tap(rv, ids.undo, WidgetActions.UNDO_BOOST, pill.type.name, accountTag, inList)
    }

    private fun tapUri(action: String, arg: String, accountTag: String): Uri =
        Uri.Builder().scheme("chieftimer").authority("tap").appendPath(action).appendPath(arg)
            .appendQueryParameter("account", accountTag).build()

    private fun tapIntent(action: String, arg: String, accountTag: String): PendingIntent {
        val intent = Intent(context, WidgetInternalReceiver::class.java)
            .setAction(ChiefWidgetReceiver.ACTION_TAP)
            .setData(tapUri(action, arg, accountTag))
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun tapTemplate(): PendingIntent {
        val intent = Intent(context, WidgetInternalReceiver::class.java).setAction(ChiefWidgetReceiver.ACTION_TAP)
        return PendingIntent.getBroadcast(context, 7, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
    }

    private fun tap(v: RemoteViews, @IdRes id: Int, action: String, arg: String, accountTag: String, inList: Boolean) {
        if (inList) v.setOnClickFillInIntent(id, Intent().setData(tapUri(action, arg, accountTag)))
        else v.setOnClickPendingIntent(id, tapIntent(action, arg, accountTag))
    }

    sealed class ListItem {
        class Header(val title: CharSequence, val pills: List<Int>) : ListItem()
        class Timer(val row: WidgetRow, val tone: Int = TONE_GREEN) : ListItem()
        class Tiles(val rows: List<WidgetRow>, val tone: Int = TONE_GREEN) : ListItem()
    }

    fun listItems(
        model: WidgetModel,
        t: Palette,
        style: String = com.snkb.chieftimer.data.StateRepository.WIDGET_STYLE_LIST,
    ): List<ListItem> {
        val items = mutableListOf<ListItem>()
        fun section(title: CharSequence, pills: List<Int>, rows: List<WidgetRow>, tone: Int) {
            items += ListItem.Header(title, pills)
            rows.take(MAX_BUILDER_ROWS).forEach { items += ListItem.Timer(it, tone) }
        }
        val buildersOnly = style == com.snkb.chieftimer.data.StateRepository.WIDGET_STYLE_BUILDERS
        val labPetsOnly = style == com.snkb.chieftimer.data.StateRepository.WIDGET_STYLE_LAB_PETS
        if (!labPetsOnly) {
            section(buildersLabel(model, t), listOf(PILL_BITE, PILL_BUILDER), model.builderRows, TONE_GREEN)
        }
        if (!buildersOnly) {
            section(lctx.getString(R.string.widget_lab), listOf(PILL_SOUP, PILL_RESEARCH), model.labRows, TONE_ELIXIR)
            section(lctx.getString(R.string.widget_pets), listOf(PILL_PET), listOf(model.petRow), TONE_GOLD)
        }
        if (!buildersOnly && !labPetsOnly) {
            val ctTracked = model.clockTower != null && ClockTowerTracking.enabled(context)
            val bbPills = buildList {
                if (ctTracked) add(PILL_CLOCKTOWER)
                if (ctTracked || model.showBuilderBase || model.clockTowerPotion.active) add(PILL_CTPOT)
            }
            if (model.showBuilderBase || bbPills.isNotEmpty()) {
                section(lctx.getString(R.string.widget_bb), bbPills, model.bbRows + listOfNotNull(model.starLabRow), TONE_GREEN)
            }
        }
        return items
    }

    fun tileItems(model: WidgetModel, t: Palette, cols: Int = TILES_PER_ROW): List<ListItem> {
        val items = mutableListOf<ListItem>()
        fun section(title: CharSequence, pills: List<Int>, rows: List<WidgetRow>, tone: Int) {
            items += ListItem.Header(title, pills)
            rows.take(MAX_TILES).chunked(cols).forEach { items += ListItem.Tiles(it, tone) }
        }
        section(buildersLabel(model, t), listOf(PILL_BITE, PILL_BUILDER), model.builderRows, TONE_GREEN)
        section(lctx.getString(R.string.widget_lab), listOf(PILL_SOUP, PILL_RESEARCH), model.labRows, TONE_ELIXIR)
        section(lctx.getString(R.string.widget_pets), listOf(PILL_PET), listOf(model.petRow), TONE_GOLD)
        val ctTracked = model.clockTower != null && ClockTowerTracking.enabled(context)
        val bbPills = buildList {
            if (ctTracked) add(PILL_CLOCKTOWER)
            if (ctTracked || model.showBuilderBase || model.clockTowerPotion.active) add(PILL_CTPOT)
        }
        if (model.showBuilderBase || bbPills.isNotEmpty()) {
            section(lctx.getString(R.string.widget_bb), bbPills, model.bbRows + listOfNotNull(model.starLabRow), TONE_GOLD)
        }
        return items
    }

    fun tilesView(rows: List<WidgetRow>, model: WidgetModel, live: Boolean, t: Palette, cols: Int = TILES_PER_ROW, tone: Int = TONE_GREEN): RemoteViews {
        val line = RemoteViews(pkg, R.layout.widget_tile_row)
        line.removeAllViews(R.id.tile_row)
        val nowMs = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()
        rows.forEach { line.addView(R.id.tile_row, tile(it, live, nowMs, elapsed, model.accountTag, t, tone)) }
        repeat((cols - rows.size).coerceAtLeast(0)) {
            line.addView(R.id.tile_row, RemoteViews(pkg, R.layout.widget_tile).also { f -> f.setViewVisibility(R.id.tile, View.INVISIBLE) })
        }
        return line
    }

    fun headerView(h: ListItem.Header, model: WidgetModel, t: Palette): RemoteViews {
        val v = RemoteViews(pkg, R.layout.widget_list_header)
        v.setTextViewText(R.id.hdr_label, h.title)
        v.setTextColor(R.id.hdr_label, t.gold)
        WidgetTextImage.apply(
            context,
            v,
            R.id.hdr_label,
            R.id.hdr_label_img,
            listOf(WidgetTextImage.Part(h.title.toString(), 11.5f, t.gold)),
            maxWidthDp = 170f,
            heightDp = 15f,
        )
        tap(v, R.id.hdr_label, WidgetActions.OPEN, "app", model.accountTag, true)
        tap(v, R.id.hdr_label_img, WidgetActions.OPEN, "app", model.accountTag, true)
        for (slot in h.pills) when (slot) {
            PILL_CLOCKTOWER -> model.clockTower?.let { ct ->
                val bmp = icons.bitmapForLevel(GameIds.CLOCK_TOWER, ct.level, (14 * density).roundToInt())
                if (bmp != null) v.setImageViewBitmap(R.id.pill_ct_icon, bmp) else v.setImageViewResource(R.id.pill_ct_icon, R.drawable.ic_clock_tower)
                val txtColor = if (ct.highlighted) t.pillTextOn else t.text
                v.setTextViewText(R.id.pill_ct_text, ct.text)
                v.setTextColor(R.id.pill_ct_text, txtColor)
                WidgetTextImage.apply(
                    context, v, R.id.pill_ct_text, R.id.pill_ct_text_img,
                    listOf(WidgetTextImage.Part(ct.text, 11f, txtColor)),
                    maxWidthDp = 70f, heightDp = 14f, shadow = false,
                )
                v.setInt(R.id.pill_ct, "setBackgroundResource", if (ct.highlighted) t.pillOn else t.pillOff)
            }
            PILL_BITE -> pill(v, PillIds(R.id.pill_bite, R.id.pill_bite_add, R.id.pill_bite_undo, R.id.pill_bite_icon, R.id.pill_bite_text),
                model.bite, "builder_bite", R.drawable.ic_builder_bite, model.accountTag, t, true)
            PILL_BUILDER -> pill(v, PillIds(R.id.pill_bpot, R.id.pill_bpot_add, R.id.pill_bpot_undo, R.id.pill_bpot_icon, R.id.pill_bpot_text),
                model.builderPotion, "builder_potion", R.drawable.ic_builder_potion, model.accountTag, t, true)
            PILL_RESEARCH -> pill(v, PillIds(R.id.pill_rpot, R.id.pill_rpot_add, R.id.pill_rpot_undo, R.id.pill_rpot_icon, R.id.pill_rpot_text),
                model.researchPotion, "research_potion", R.drawable.ic_research_potion, model.accountTag, t, true)
            PILL_CTPOT -> pill(v, PillIds(R.id.pill_ctpot, R.id.pill_ctpot_add, R.id.pill_ctpot_undo, R.id.pill_ctpot_icon, R.id.pill_ctpot_text),
                model.clockTowerPotion, "clock_tower_potion", R.drawable.ic_clock_tower, model.accountTag, t, true)
            PILL_SOUP -> pill(v, PillIds(R.id.pill_soup, R.id.pill_soup_add, R.id.pill_soup_undo, R.id.pill_soup_icon, R.id.pill_soup_text),
                model.soup, "study_soup", R.drawable.ic_study_soup, model.accountTag, t, true)
            PILL_PET -> pill(v, PillIds(R.id.pill_ppot, R.id.pill_ppot_add, R.id.pill_ppot_undo, R.id.pill_ppot_icon, R.id.pill_ppot_text),
                model.petPotion, "pet_potion", R.drawable.ic_pet_potion, model.accountTag, t, true)
        }
        for (box in listOf(R.id.pill_bite, R.id.pill_soup, R.id.pill_bpot, R.id.pill_rpot, R.id.pill_ppot, R.id.pill_ct, R.id.pill_ctpot)) v.setViewVisibility(box, View.GONE)
        for (slot in h.pills) {
            val box = when (slot) {
                PILL_BITE -> R.id.pill_bite
                PILL_SOUP -> R.id.pill_soup
                PILL_BUILDER -> R.id.pill_bpot
                PILL_RESEARCH -> R.id.pill_rpot
                PILL_CLOCKTOWER -> R.id.pill_ct
                PILL_CTPOT -> R.id.pill_ctpot
                else -> R.id.pill_ppot
            }
            v.setViewVisibility(box, View.VISIBLE)
        }
        return v
    }

    fun smallItems(model: WidgetModel): List<ListItem> =
        model.topTimers(Int.MAX_VALUE).first.map { ListItem.Timer(it, TONE_GREEN) }

    fun timerView(r: WidgetRow, model: WidgetModel, live: Boolean, t: Palette, compact: Boolean = false, tone: Int = TONE_GREEN): RemoteViews =
        row(r, compact, live, System.currentTimeMillis(), SystemClock.elapsedRealtime(), model.accountTag, t, inList = true, tone = tone, timeFormat = model.widgetTimeFormat)

    fun themePalette(theme: String): Palette = palette(theme)

    /** Player name + `· CV19` / `· TH19` in warm gold, plus switch glyph when >1 account exists. */
    private fun title(model: WidgetModel, t: Palette, multipleAccounts: Boolean = false): CharSequence {
        val sb = SpannableStringBuilder(model.playerName)
        model.townHall?.let { th ->
            val start = sb.length
            val prefix = if (lctx.resources.configuration.locales[0]?.language == "pt") " · CV$th" else " · TH$th"
            sb.append(prefix)
            sb.setSpan(ForegroundColorSpan(t.gold), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (multipleAccounts) {
            val start = sb.length
            sb.append(" ⇄")
            sb.setSpan(ForegroundColorSpan(t.sub), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return sb
    }

    private fun buildersLabel(model: WidgetModel, t: Palette): CharSequence {
        val sb = SpannableStringBuilder(model.buildersLabel)
        if (model.goblinWorking) {
            val start = sb.length
            sb.append(" ${model.text.goblinSuffix}")
            sb.setSpan(ForegroundColorSpan(t.goblin), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return sb
    }

    private fun footer(model: WidgetModel, t: Palette): CharSequence {
        val sb = SpannableStringBuilder()
        for (part in model.footerLeft) {
            val start = sb.length
            sb.append(part.text)
            val color = when (part.tone) {
                FooterTone.NORMAL -> null
                FooterTone.IDLE -> t.idle
                FooterTone.ERROR -> t.error
            }
            color?.let { sb.setSpan(ForegroundColorSpan(it), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        }
        return sb
    }

    /** The Sync button starts the invisible Sync screen, which reads the copied village data without opening the app. */
    private fun syncIntent(): PendingIntent {
        val intent = Intent(context, SyncActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .putExtra(SyncActivity.EXTRA_WIDGET_TAP, true)
        val options = android.app.ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle()
        return PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE, options,
        )
    }

    private fun switchAccountIntent(appWidgetId: Int): PendingIntent {
        val intent = Intent(context, WidgetInternalReceiver::class.java)
            .setAction(ChiefWidgetReceiver.ACTION_SWITCH_ACCOUNT)
            .putExtra(ChiefWidgetReceiver.EXTRA_WIDGET_ID, appWidgetId)
        return PendingIntent.getBroadcast(
            context,
            ("switch_acct:$appWidgetId").hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val MAX_BUILDER_ROWS = 8
        const val PILL_BITE = 0
        const val PILL_BUILDER = 1

        fun openAppActivityIntent(context: Context, accountTag: String? = null): Intent {
            val intent = Intent(context, com.snkb.chieftimer.MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (!accountTag.isNullOrBlank()) {
                intent.putExtra(com.snkb.chieftimer.MainActivity.EXTRA_SELECT_TAG, accountTag)
            }
            return intent
        }

        fun openAppPendingIntent(context: Context, requestCode: Int, accountTag: String? = null): PendingIntent =
            PendingIntent.getActivity(
                context,
                requestCode,
                openAppActivityIntent(context, accountTag),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        const val PILL_RESEARCH = 2
        const val PILL_PET = 3
        const val PILL_SOUP = 4
        const val PILL_CLOCKTOWER = 5
        const val PILL_CTPOT = 6
        const val MAX_TILES = 18
        const val TILES_PER_ROW = 4

        /** Per widget id: how its rows were last attached, for the diagnostic report. */
        val listPaths = java.util.concurrent.ConcurrentHashMap<Int, String>()

        /** Per widget id: when it was last handed to the launcher (epoch ms), for the diagnostic report. */
        val lastDrawn = java.util.concurrent.ConcurrentHashMap<Int, Long>()

        const val TONE_GREEN = 0
        const val TONE_ELIXIR = 1
        const val TONE_GOLD = 2

        fun normalHeightDp(rows: Int): Int = 165 + 42 * rows

        fun reportedHeightDp(options: Bundle?): Int? =
            options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)?.takeIf { it > 0 }

        fun reportedWidthDp(options: Bundle?): Int? =
            options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)?.takeIf { it > 0 }

        /** Tiles per row: up to 4 spacious cards per row on phones (2..4 depending on widget width) so rings, badges and timers never overlap card borders. */
        fun tileColumns(options: Bundle?): Int =
            (((reportedWidthDp(options) ?: 310) - 20) / 76).coerceIn(2, 4)

        fun useCompactRows(options: Bundle?, rows: Int): Boolean =
            reportedHeightDp(options)?.let { it < normalHeightDp(rows) } ?: false
    }
}

class WidgetIcons private constructor(private val context: Context) {

    @Volatile private var bundledCache: Set<String>? = null
    private fun bundledNames(): Set<String> = bundledCache ?: synchronized(this) {
        bundledCache ?: (runCatching { context.assets.list("icons")?.toSet() }.getOrNull() ?: emptySet()).also { bundledCache = it }
    }

    /** Icons downloaded from ClashKing, stored internally and prioritized over bundled placeholders. */
    private val remoteDir = java.io.File(context.filesDir, "remote_icons")
    @Volatile private var remote: Set<String>? = null
    private fun remoteNames(): Set<String> = remote ?: synchronized(this) {
        remote ?: (remoteDir.list()?.toSet() ?: emptySet()).also { remote = it }
    }

    @Volatile private var townHallFiles: Set<String>? = null
    private fun townHallNames(): Set<String> = townHallFiles ?: synchronized(this) {
        townHallFiles ?: (runCatching { context.assets.list("townhall")?.toSet() }.getOrNull() ?: emptySet()).also { townHallFiles = it }
    }

    val available: Set<String> get() = bundledNames() + remoteNames()

    /** Populates asset/remote file indices off the UI thread so Compose cache lookups stay I/O-free. */
    fun warmUp() {
        available
        townHallNames()
        idsWithLevels()
    }

    fun refreshRemote() {
        synchronized(this) {
            remote = null
            levelIds = null
            resolvedKeyCache.clear()
            cache.evictAll()
            imageCache.evictAll()
        }
    }

    fun onRemoteIconAdded(fileName: String) {
        synchronized(this) {
            remote = (remote ?: remoteDir.list()?.toSet() ?: emptySet()) + fileName
            val base = fileName.substringBeforeLast('.')
            val id = base.substringBefore('_').toIntOrNull()
            if (id != null) {
                levelIds = levelIds?.let { it + id }
                val prefix = "L:$id:"
                resolvedKeyCache.keys.removeAll { it.startsWith(prefix) }
            }
            resolvedKeyCache.remove("F:$base")
            resolvedKeyCache.remove("N:$base")
        }
    }

    private val cacheKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 10L).toInt().coerceIn(8 * 1024, 24 * 1024)
    private val cache = object : LruCache<String, Bitmap>(cacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }
    private val imageCache = object : LruCache<String, ImageBitmap>((cacheKb / 2).coerceAtLeast(4 * 1024)) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            ((value.width * value.height * 4) / 1024).coerceAtLeast(1)
    }
    private val resolvedKeyCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    @Suppress("DEPRECATION")
    fun trimMemory(level: Int) {
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        ) {
            imageCache.evictAll()
            cache.trimToSize(cacheKb / 4)
        }
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE) {
            cache.evictAll()
        }
    }

    private fun toCachedImage(key: String, bmp: Bitmap?): ImageBitmap? {
        if (bmp == null) return null
        imageCache.get(key)?.let { return it }
        return bmp.asImageBitmap().also { imageCache.put(key, it) }
    }

    private fun findFileIn(name: String, set: Set<String>): String? {
        val webp = "$name.webp"
        if (webp in set) return webp
        val png = "$name.png"
        if (png in set) return png
        return null
    }

    private fun findFile(name: String): String? {
        val warm = remote != null && bundledCache != null
        val cacheKey = "F:$name"
        if (warm) {
            resolvedKeyCache[cacheKey]?.let { return it.ifEmpty { null } }
        }
        val hit = findFileIn(name, available)
        if (warm) resolvedKeyCache[cacheKey] = hit.orEmpty()
        return hit
    }

    private fun cachedBitmapKey(name: String): String? {
        val r = remote ?: return null
        val b = bundledCache ?: return null
        val cacheKey = "N:$name"
        resolvedKeyCache[cacheKey]?.let { return it.ifEmpty { null } }
        val hit = findFileIn(name, r) ?: findFileIn(name, b)
        resolvedKeyCache[cacheKey] = hit.orEmpty()
        return hit
    }

    @Volatile private var levelIds: Set<Int>? = null
    private fun idsWithLevels(): Set<Int> = levelIds ?: (bundledNames() + remoteNames())
        .mapNotNullTo(HashSet()) { name -> LEVEL_NAME.matchEntire(name)?.groupValues?.get(1)?.toIntOrNull() }
        .also { levelIds = it }

    private fun requestExactLevelIfMissing(id: Int, level: Int) {
        if (level < 1) return
        val exactName = "${id}_$level"
        val r = remote
        val b = bundledCache
        val hasExact = if (r != null && b != null) {
            findFileIn(exactName, r) != null || findFileIn(exactName, b) != null
        } else {
            findFileIn(exactName, bundledNames()) != null || findFileIn(exactName, remoteNames()) != null
        }
        if (!hasExact) com.snkb.chieftimer.update.RemoteIcons.ensureLevel(context, id, level)
    }

    private fun cachedLevelKey(id: Int, level: Int?): String? {
        if (remote == null || bundledCache == null || levelIds == null) return null
        val cacheKey = "L:$id:${level ?: -1}"
        resolvedKeyCache[cacheKey]?.let { cached ->
            if (level != null && !cached.startsWith("${id}_${level}.")) {
                requestExactLevelIfMissing(id, level)
            }
            return cached.ifEmpty { null }
        }
        var hit: String? = null
        if (level != null) {
            requestExactLevelIfMissing(id, level)
            if (id in idsWithLevels()) {
                for (l in level downTo 1) {
                    hit = cachedBitmapKey("${id}_$l")
                    if (hit != null) break
                }
            }
        }
        if (hit == null) hit = cachedBitmapKey(id.toString())
        resolvedKeyCache[cacheKey] = hit.orEmpty()
        return hit
    }

    private fun cachedTownHallKey(level: Int?, theme: String? = null): String? {
        val top = (level ?: return null).coerceIn(1, 40)
        val files = townHallFiles ?: return null
        if (top == 19 && theme in TH19_THEMES && "th_19_$theme.webp" in files) return "th_19_$theme"
        if ("th_$top.webp" in files) return "th_$top"
        if (top > 19) cachedBitmapKey("1000001")?.let { return it }
        for (l in (top - 1) downTo 1) {
            if ("th_$l.webp" in files) return "th_$l"
        }
        return null
    }

    /** Pure in-memory cache lookup with zero disk/asset I/O; returns null on cache miss or cold index. */
    fun cachedBitmap(name: String, sizePx: Int): Bitmap? {
        val file = cachedBitmapKey(name) ?: return null
        return cache.get("$file@$sizePx")
    }

    /** Pure in-memory [ImageBitmap] lookup for Compose UI, sharing a single wrapper per key. */
    fun cachedImageBitmap(name: String, sizePx: Int): ImageBitmap? {
        val file = cachedBitmapKey(name) ?: return null
        val key = "$file@$sizePx"
        return imageCache.get(key) ?: toCachedImage(key, cache.get(key))
    }

    /** Pure in-memory cache lookup for an item/level icon; returns null on cache miss or cold index. */
    fun cachedBitmapForLevel(id: Int, level: Int?, sizePx: Int): Bitmap? {
        val file = cachedLevelKey(id, level) ?: return null
        return cache.get("$file@$sizePx")
    }

    /** Pure in-memory [ImageBitmap] lookup for an item/level icon. */
    fun cachedImageBitmapForLevel(id: Int, level: Int?, sizePx: Int): ImageBitmap? {
        val file = cachedLevelKey(id, level) ?: return null
        val key = "$file@$sizePx"
        return imageCache.get(key) ?: toCachedImage(key, cache.get(key))
    }

    /** Pure in-memory cache lookup across candidate IDs; returns null if any winning candidate has not been decoded yet. */
    fun cachedFirstBitmapForLevel(ids: List<Int>, level: Int?, sizePx: Int): Bitmap? {
        for (id in ids) {
            cachedLevelKey(id, level)?.let { return cache.get("$it@$sizePx") }
        }
        return null
    }

    /** Pure in-memory [ImageBitmap] lookup across candidate IDs. */
    fun cachedFirstImageBitmapForLevel(ids: List<Int>, level: Int?, sizePx: Int): ImageBitmap? {
        for (id in ids) {
            val file = cachedLevelKey(id, level) ?: continue
            val key = "$file@$sizePx"
            return imageCache.get(key) ?: toCachedImage(key, cache.get(key))
        }
        return null
    }

    /** Pure in-memory cache lookup for a Town Hall image; returns null on cache miss or cold index. */
    fun cachedTownHall(level: Int?, sizePx: Int, theme: String? = null): Bitmap? {
        val k = cachedTownHallKey(level, theme) ?: return null
        return cache.get("$k@$sizePx")
    }

    /** Pure in-memory [ImageBitmap] lookup for Town Hall art. */
    fun cachedTownHallImage(level: Int?, sizePx: Int, theme: String? = null): ImageBitmap? {
        val k = cachedTownHallKey(level, theme) ?: return null
        val key = "$k@$sizePx"
        return imageCache.get(key) ?: toCachedImage(key, cache.get(key))
    }

    private fun decodeScaledBytes(bytes: ByteArray, sizePx: Int, square: Boolean, upscaleToExact: Boolean): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sample = 1
        while ((rawW / (sample * 2)) >= sizePx && (rawH / (sample * 2)) >= sizePx) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val base = if (square) {
            val sq = squared(raw)
            if (sq !== raw) raw.recycle()
            sq
        } else raw

        val maxSide = maxOf(base.width, base.height)
        val needScale = if (upscaleToExact) (base.width != sizePx || base.height != sizePx) else (maxSide > sizePx)
        if (!needScale) return base
        val scale = sizePx.toFloat() / maxSide
        val w = (base.width * scale).roundToInt().coerceAtLeast(1)
        val h = (base.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(base, w, h, true).also {
            if (it !== base) base.recycle()
        }
    }

    fun bitmap(name: String, sizePx: Int): Bitmap? {
        val remoteFile = findFileIn(name, remoteNames())
        val file = if (remoteFile == null) findFileIn(name, bundledNames()) else null
        if (file == null && remoteFile == null) return null
        val key = "${file ?: remoteFile}@$sizePx"
        cache.get(key)?.let { return it }
        val bytes = runCatching {
            if (file != null) context.assets.open("icons/$file").use { it.readBytes() }
            else java.io.File(remoteDir, remoteFile!!).readBytes()
        }.getOrNull() ?: return null
        val scaled = decodeScaledBytes(bytes, sizePx, square = remoteFile != null, upscaleToExact = true) ?: return null
        cache.put(key, scaled)
        return scaled
    }

    fun imageBitmap(name: String, sizePx: Int): ImageBitmap? {
        cachedImageBitmap(name, sizePx)?.let { return it }
        val bmp = bitmap(name, sizePx) ?: return null
        val file = findFileIn(name, remoteNames()) ?: findFileIn(name, bundledNames()) ?: return bmp.asImageBitmap()
        return toCachedImage("$file@$sizePx", bmp)
    }

    private fun squared(b: Bitmap): Bitmap {
        if (b.width == b.height) return b
        val side = maxOf(b.width, b.height)
        val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(b, (side - b.width) / 2f, (side - b.height) / 2f, null)
        return out
    }

    fun bitmapForLevel(id: Int, level: Int?, sizePx: Int): Bitmap? {
        resolvedKeyCache["L:$id:${level ?: -1}"]?.let { cached ->
            if (level != null && !cached.startsWith("${id}_${level}.")) {
                requestExactLevelIfMissing(id, level)
            }
            return if (cached.isEmpty()) null else bitmap(cached.substringBeforeLast('.'), sizePx)
        }
        if (level != null) {
            requestExactLevelIfMissing(id, level)
            if (id in idsWithLevels()) {
                for (l in level downTo 1) bitmap("${id}_$l", sizePx)?.let { return it }
            }
        }
        return bitmap(id.toString(), sizePx)
    }

    fun imageBitmapForLevel(id: Int, level: Int?, sizePx: Int): ImageBitmap? {
        resolvedKeyCache["L:$id:${level ?: -1}"]?.let { cached ->
            if (level != null && !cached.startsWith("${id}_${level}.")) {
                requestExactLevelIfMissing(id, level)
            }
            return if (cached.isEmpty()) null else imageBitmap(cached.substringBeforeLast('.'), sizePx)
        }
        if (level != null) {
            requestExactLevelIfMissing(id, level)
            if (id in idsWithLevels()) {
                for (l in level downTo 1) imageBitmap("${id}_$l", sizePx)?.let { return it }
            }
        }
        return imageBitmap(id.toString(), sizePx)
    }

    /** High-res 384 px Town Hall art for the app & account sheet (`assets/townhall/th_<level>.webp`), falling back safely. */
    fun townHall(level: Int?, sizePx: Int, theme: String? = null): Bitmap? {
        val top = (level ?: return null).coerceIn(1, 40)
        val files = townHallNames()
        fun decodeTownHallAsset(assetLevel: Int, assetTheme: String? = null): Bitmap? {
            val base = if (assetLevel == 19 && assetTheme in TH19_THEMES) "th_19_$assetTheme" else "th_$assetLevel"
            val fname = "$base.webp"
            if (fname !in files) return null
            val key = "$base@$sizePx"
            cache.get(key)?.let { return it }
            val bytes = runCatching { context.assets.open("townhall/$fname").use { it.readBytes() } }.getOrNull() ?: return null
            val out = decodeScaledBytes(bytes, sizePx, square = false, upscaleToExact = false) ?: return null
            cache.put(key, out)
            return out
        }
        if (top == 19 && theme in TH19_THEMES) {
            decodeTownHallAsset(19, theme)?.let { return it }
        }
        decodeTownHallAsset(top)?.let { return it }
        if (top > 19) bitmap("1000001", sizePx)?.let { return it }
        for (l in (top - 1) downTo 1) {
            decodeTownHallAsset(l)?.let { return it }
        }
        return null
    }

    fun townHallImage(level: Int?, sizePx: Int, theme: String? = null): ImageBitmap? {
        cachedTownHallImage(level, sizePx, theme)?.let { return it }
        val bmp = townHall(level, sizePx, theme) ?: return null
        val key = cachedTownHallKey(level, theme)?.let { "$it@$sizePx" } ?: return bmp.asImageBitmap()
        return toCachedImage(key, bmp)
    }

    fun fileFor(ids: List<Int>, level: Int?): String? {
        for (id in ids) {
            if (level != null) for (l in level downTo 1) findFile("${id}_$l")?.let { return it }
            findFile(id.toString())?.let { return it }
        }
        return null
    }

    companion object {
        val TH19_THEMES = setOf("archer", "barbarian", "wizard")
        private val LEVEL_NAME = Regex("^(\\d+)_\\d+\\.(?:webp|png)$")
        @Volatile private var instance: WidgetIcons? = null

        var version by androidx.compose.runtime.mutableIntStateOf(0)
            private set

        fun bumpVersion() {
            synchronized(this) {
                runCatching {
                    androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot { version++ }
                }.onFailure { version++ }
            }
        }

        fun get(context: Context): WidgetIcons = instance ?: synchronized(this) {
            instance ?: WidgetIcons(context.applicationContext).also { instance = it }
        }

        fun trimIfInitialized(level: Int) {
            instance?.trimMemory(level)
        }
    }
}
