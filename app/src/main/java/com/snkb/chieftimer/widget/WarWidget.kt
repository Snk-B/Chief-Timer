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
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.snkb.chieftimer.core.WarWidgetLogic
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.snkb.chieftimer.MainActivity
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.AccountSettings
import com.snkb.chieftimer.core.WinterVillage
import com.snkb.chieftimer.data.StateRepository
import com.snkb.chieftimer.locale.LanguageManager
import com.snkb.chieftimer.online.OnlinePrefsStore
import com.snkb.chieftimer.online.OnlineRefresher
import com.snkb.chieftimer.online.WarView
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Home-screen widget showing live Clan War / CWL scoreboard, attacks left, and recent attacks. */
class WarWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) =
        refresh(context)

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) =
        refresh(context)

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val repo = StateRepository(context.applicationContext)
        WidgetReceiverDispatch.runAsync(this) {
            runCatching { appWidgetIds.forEach { repo.removeWidgetAccount(it) } }
        }
    }

    private fun refresh(context: Context) {
        WidgetReceiverDispatch.runAsync(this) {
            WarWidgetUpdater.updateAll(context.applicationContext, force = true)
        }
    }

    companion object {
        const val ACTION_SWITCH_WAR_ACCOUNT = "com.snkb.chieftimer.ACTION_SWITCH_WAR_ACCOUNT"
    }
}

object WarWidgetUpdater {
    fun ids(context: Context): IntArray = AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context, WarWidgetReceiver::class.java))

    suspend fun updateAll(context: Context, force: Boolean = false): Int {
        val app = context.applicationContext
        val widgetIds = ids(app)
        if (widgetIds.isEmpty()) return 0
        val manager = AppWidgetManager.getInstance(app)
        val repo = StateRepository(app)
        val renderer = WidgetRenderer(app)
        val accounts = repo.accounts.first()
        val hasKey = OnlinePrefsStore.hasApiKey(app)
        val store = OnlinePrefsStore.load(app)
        val now = System.currentTimeMillis() / 1000

        for (id in widgetIds) {
            val tag = repo.getWidgetAccount(id) ?: repo.selectedAccountTag.first() ?: accounts.firstOrNull()?.tag
            val acct = tag?.let { repo.getAccountSettings(it) } ?: AccountSettings()
            val displayName = accounts.firstOrNull { it.tag == tag }?.displayName ?: acct.playerName?.ifBlank { null } ?: tag ?: ""
            val theme = repo.getWidgetTheme(id)
            val cache = store.of(tag)
            val view = WarView.build(displayName, cache, hasKey, now)
            val opts = manager.getAppWidgetOptions(id)
            runCatching {
                val rv = render(app, renderer, view, accounts.size > 1, theme, tag, opts, id, now)
                manager.updateAppWidget(id, rv)
                if (view.stats != null && Build.VERSION.SDK_INT < 36) {
                    manager.notifyAppWidgetViewDataChanged(id, R.id.war_list)
                }
            }
        }
        return widgetIds.size
    }

    internal suspend fun buildListItems(context: Context, appWidgetId: Int): List<RemoteViews> {
        val app = context.applicationContext
        val repo = StateRepository(app)
        val accounts = repo.accounts.first()
        val hasKey = OnlinePrefsStore.hasApiKey(app)
        val store = OnlinePrefsStore.load(app)
        val now = System.currentTimeMillis() / 1000
        val tag = repo.getWidgetAccount(appWidgetId) ?: repo.selectedAccountTag.first() ?: accounts.firstOrNull()?.tag
        val acct = tag?.let { repo.getAccountSettings(it) } ?: AccountSettings()
        val displayName = accounts.firstOrNull { it.tag == tag }?.displayName ?: acct.playerName?.ifBlank { null } ?: tag ?: ""
        val theme = repo.getWidgetTheme(appWidgetId)
        val view = WarView.build(displayName, store.of(tag), hasKey, now)
        val stats = view.stats ?: return emptyList()
        val ctx = LanguageManager.wrap(app)
        return buildItems(app, ctx, stats, WidgetRenderer(app).palette(theme))
    }

    private fun buildItems(
        context: Context,
        ctx: Context,
        stats: WarView.Stats,
        t: WidgetRenderer.Palette,
    ): List<RemoteViews> {
        val info = WarWidgetLogic.build(stats)
        val density = context.resources.displayMetrics.density
        val items = mutableListOf<RemoteViews>()
        val isGlass = t.panel == R.drawable.widget_panel_frost || t.panel == R.drawable.widget_panel_liquid
        val trackColor = if (isGlass) 0x33000000 else 0xFF2B241E.toInt()
        val ourColor = 0xFF4FC3F7.toInt()
        val theirColor = 0xFFEF5350.toInt()

        // 1. Scoreboard + proportional star share bar
        items += RemoteViews(context.packageName, R.layout.widget_war_i_score).apply {
            setTextViewText(R.id.score_a, "${stats.us.stars}")
            setTextColor(R.id.score_a, if (stats.leading) t.gold else t.text)
            setTextViewText(R.id.score_b, "${stats.them.stars}")
            setTextColor(R.id.score_b, t.text)
            setTextViewText(R.id.sub, "${stats.us.name} (${stats.us.destructionText})  vs  ${stats.them.name} (${stats.them.destructionText})")
            setTextColor(R.id.sub, t.sub)
            setImageViewBitmap(
                R.id.star_bar,
                WarWidgetBars.split((240 * density).toInt(), (5 * density).toInt(), info.starShare, ourColor, theirColor, trackColor),
            )
            setOnClickFillInIntent(R.id.item, Intent())
        }

        // 2. Clan Attacks vs Defenses side by side
        items += RemoteViews(context.packageName, R.layout.widget_war_i_clan).apply {
            setInt(R.id.att_tile, "setBackgroundResource", t.rowSlot)
            setInt(R.id.def_tile, "setBackgroundResource", t.rowSlot)
            setImageViewResource(R.id.att_icon, R.drawable.game_sword)
            setViewVisibility(R.id.att_icon, View.VISIBLE)
            setTextViewText(R.id.att_label, ctx.getString(R.string.war_details_ours))
            setTextColor(R.id.att_label, t.sub)
            setTextViewText(R.id.att_value, "${info.ourUsed}/${info.ourTotal}")
            setTextColor(R.id.att_value, t.text)
            val attFrac = if (info.ourTotal > 0) info.ourUsed.toFloat() / info.ourTotal else 0f
            setImageViewBitmap(R.id.att_bar, WarWidgetBars.fill((110 * density).toInt(), (4 * density).toInt(), attFrac, ourColor, trackColor))

            setImageViewResource(R.id.def_icon, R.drawable.game_shield)
            setViewVisibility(R.id.def_icon, View.VISIBLE)
            setTextViewText(R.id.def_label, ctx.getString(R.string.war_details_theirs))
            setTextColor(R.id.def_label, t.sub)
            setTextViewText(R.id.def_value, "${info.theirUsed}/${info.theirTotal}")
            setTextColor(R.id.def_value, t.text)
            val defFrac = if (info.theirTotal > 0) info.theirUsed.toFloat() / info.theirTotal else 0f
            setImageViewBitmap(R.id.def_bar, WarWidgetBars.fill((110 * density).toInt(), (4 * density).toInt(), defFrac, theirColor, trackColor))
            setOnClickFillInIntent(R.id.item, Intent())
        }

        // 3. Your attacks
        if (info.hasMe) {
            items += RemoteViews(context.packageName, R.layout.widget_war_i_attack).apply {
                setInt(R.id.a1_tile, "setBackgroundResource", t.rowSlot)
                setInt(R.id.a2_tile, "setBackgroundResource", t.rowSlot)
                setTextViewText(R.id.a_title, ctx.getString(R.string.war_widget_your_attacks))
                setTextColor(R.id.a_title, t.sub)
                setTextViewText(R.id.a_left, "${info.myUsed}/${info.myAllowed}")
                setTextColor(R.id.a_left, if (info.myLeft > 0) t.gold else t.sub)

                val a1 = info.myAttacks.getOrNull(0)
                setTextViewText(R.id.a1_label, "#1")
                setTextColor(R.id.a1_label, t.sub)
                if (a1 != null) {
                    setViewVisibility(R.id.a1_vals, View.VISIBLE)
                    setViewVisibility(R.id.a1_none, View.GONE)
                    setTextViewText(R.id.a1_stars, "${a1.stars}")
                    setTextColor(R.id.a1_stars, t.gold)
                    setTextViewText(R.id.a1_pct, a1.destructionText)
                    setTextColor(R.id.a1_pct, t.text)
                } else {
                    setViewVisibility(R.id.a1_vals, View.GONE)
                    setViewVisibility(R.id.a1_none, View.VISIBLE)
                    setTextViewText(R.id.a1_none, "—")
                    setTextColor(R.id.a1_none, t.sub)
                }

                if (info.myAllowed >= 2) {
                    setViewVisibility(R.id.a_gap, View.VISIBLE)
                    setViewVisibility(R.id.a2_tile, View.VISIBLE)
                    val a2 = info.myAttacks.getOrNull(1)
                    setTextViewText(R.id.a2_label, "#2")
                    setTextColor(R.id.a2_label, t.sub)
                    if (a2 != null) {
                        setViewVisibility(R.id.a2_vals, View.VISIBLE)
                        setViewVisibility(R.id.a2_none, View.GONE)
                        setTextViewText(R.id.a2_stars, "${a2.stars}")
                        setTextColor(R.id.a2_stars, t.gold)
                        setTextViewText(R.id.a2_pct, a2.destructionText)
                        setTextColor(R.id.a2_pct, t.text)
                    } else {
                        setViewVisibility(R.id.a2_vals, View.GONE)
                        setViewVisibility(R.id.a2_none, View.VISIBLE)
                        setTextViewText(R.id.a2_none, "—")
                        setTextColor(R.id.a2_none, t.sub)
                    }
                } else {
                    setViewVisibility(R.id.a_gap, View.GONE)
                    setViewVisibility(R.id.a2_tile, View.GONE)
                }
                setOnClickFillInIntent(R.id.item, Intent())
            }
        }

        // 4. Clan mates with attacks left
        if (info.unused.isNotEmpty()) {
            items += RemoteViews(context.packageName, R.layout.widget_war_i_label).apply {
                setTextViewText(R.id.lbl, ctx.getString(R.string.war_widget_attacks_left, info.unused.size))
                setTextColor(R.id.lbl, t.gold)
            }
            items += RemoteViews(context.packageName, R.layout.widget_war_i_text).apply {
                setTextViewText(R.id.t, WarWidgetLogic.unusedLine(info.unused, show = 6))
                setTextColor(R.id.t, t.sub)
            }
        }

        // 5. Recent war attacks log (ours + defenses)
        if (info.others.isNotEmpty()) {
            items += RemoteViews(context.packageName, R.layout.widget_war_i_label).apply {
                setTextViewText(R.id.lbl, ctx.getString(R.string.war_widget_recent_attacks))
                setTextColor(R.id.lbl, t.sub)
            }
            for (atk in info.others) {
                items += RemoteViews(context.packageName, R.layout.widget_war_i_log).apply {
                    setInt(R.id.l_row, "setBackgroundResource", t.rowSlot)
                    setImageViewResource(R.id.l_icon, if (atk.ours) R.drawable.game_sword else R.drawable.game_shield)
                    setTextViewText(R.id.l_text, "${atk.attacker} → ${atk.defender.ifBlank { "?" }}")
                    setTextColor(R.id.l_text, t.text)
                    val sIds = intArrayOf(R.id.l_s1, R.id.l_s2, R.id.l_s3)
                    sIds.forEachIndexed { idx, sid ->
                        if (idx < atk.stars.coerceIn(0, 3)) {
                            setImageViewResource(sid, R.drawable.game_war_star)
                            setViewVisibility(sid, View.VISIBLE)
                        } else {
                            setViewVisibility(sid, View.INVISIBLE)
                        }
                    }
                    setTextViewText(R.id.l_pct, atk.destructionText)
                    setTextColor(R.id.l_pct, if (atk.ours) t.gold else t.sub)
                    setOnClickFillInIntent(R.id.item, Intent())
                }
            }
        }
        return items
    }

    private fun render(
        context: Context,
        renderer: WidgetRenderer,
        view: WarView,
        multiAccount: Boolean,
        theme: String,
        tag: String?,
        options: Bundle,
        appWidgetId: Int,
        now: Long,
    ): RemoteViews {
        val ctx = LanguageManager.wrap(context)
        val t = renderer.palette(theme)
        val rv = RemoteViews(context.packageName, R.layout.widget_war)

        WidgetGlass.panel(context, rv, appWidgetId, t.panel)
        rv.setInt(R.id.header, "setBackgroundResource", t.headerBg)
        rv.setInt(R.id.sync_button, "setBackgroundResource", t.syncButton)
        rv.setInt(R.id.sync_icon, "setColorFilter", t.syncText)
        rv.setInt(R.id.war_state, "setBackgroundResource", t.pillOff)

        val headerTitle = view.name.ifBlank { ctx.getString(R.string.war_widget_title) }
        rv.setTextViewText(R.id.who, headerTitle)
        rv.setTextColor(R.id.who, t.text)
        WidgetTextImage.apply(
            context,
            rv,
            R.id.who,
            R.id.who_img,
            listOf(WidgetTextImage.Part(headerTitle, 14.5f, t.text)),
            maxWidthDp = 170f,
            heightDp = 20f,
        )

        val openOnlineIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_OPEN_PAGE, MainActivity.PAGE_ONLINE)
            if (!tag.isNullOrBlank()) putExtra(MainActivity.EXTRA_SELECT_TAG, tag)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openOnlinePi = PendingIntent.getActivity(
            context,
            appWidgetId + 50_000,
            openOnlineIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        rv.setOnClickPendingIntent(R.id.empty, openOnlinePi)

        if (multiAccount) {
            val switchPi = PendingIntent.getBroadcast(
                context,
                appWidgetId + 52_000,
                Intent(context, WidgetInternalReceiver::class.java).apply {
                    action = WarWidgetReceiver.ACTION_SWITCH_WAR_ACCOUNT
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            rv.setOnClickPendingIntent(R.id.header, switchPi)
        } else {
            rv.setOnClickPendingIntent(R.id.header, openOnlinePi)
        }

        val syncPi = if (view.hasKey) {
            PendingIntent.getBroadcast(
                context,
                appWidgetId + 54_000,
                Intent(context, WidgetInternalReceiver::class.java).apply {
                    action = OnlineRefresher.ACTION_ONLINE_REFRESH
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        } else {
            openOnlinePi
        }
        rv.setOnClickPendingIntent(R.id.sync_button, syncPi)

        val stats = view.stats
        if (stats == null) {
            rv.setViewVisibility(R.id.war_state, View.GONE)
            rv.setViewVisibility(R.id.war_list, View.GONE)
            rv.setViewVisibility(R.id.empty, View.VISIBLE)
            rv.setTextViewText(R.id.empty, localizeWarMessage(ctx, view.message))
            rv.setTextColor(R.id.empty, t.sub)
            rv.setTextViewText(R.id.footer, view.footer)
            rv.setTextColor(R.id.footer, t.sub)
            return rv
        }

        rv.setViewVisibility(R.id.empty, View.GONE)
        rv.setViewVisibility(R.id.war_list, View.VISIBLE)
        rv.setViewVisibility(R.id.war_state, View.VISIBLE)
        rv.setTextViewText(R.id.war_state, stats.shortState(now))
        rv.setTextColor(R.id.war_state, t.gold)

        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE
        val templatePi = PendingIntent.getActivity(context, appWidgetId + 55_000, openOnlineIntent, piFlags)
        rv.setPendingIntentTemplate(R.id.war_list, templatePi)

        if (Build.VERSION.SDK_INT >= 36) {
            val rows = buildItems(context, ctx, stats, t)
            val col = RemoteViews.RemoteCollectionItems.Builder().setViewTypeCount(6).setHasStableIds(false)
            rows.forEachIndexed { idx, row -> col.addItem(idx.toLong(), row) }
            rv.setRemoteAdapter(R.id.war_list, col.build())
        } else {
            val svc = Intent(context, WarListService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            svc.data = Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME))
            rv.setRemoteAdapter(R.id.war_list, svc)
        }

        val footerText = listOfNotNull(
            if (stats.cwl) stats.titleText else null,
            view.footer.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        rv.setTextViewText(R.id.footer, footerText)
        rv.setTextColor(R.id.footer, t.sub)
        return rv
    }

    private fun localizeWarMessage(ctx: Context, message: String?): String = when (message) {
        WarView.NO_KEY -> ctx.getString(R.string.online_widget_no_key)
        WarView.LOADING -> ctx.getString(R.string.online_widget_loading)
        WarView.NOT_IN_CLAN -> ctx.getString(R.string.online_war_not_in_clan)
        WarView.PRIVATE -> ctx.getString(R.string.online_war_private)
        WarView.NOT_IN_WAR -> ctx.getString(R.string.online_war_not_in_war)
        WarView.NO_DATA, null -> ctx.getString(R.string.online_war_no_data)
        else -> message
    }
}

class WarWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))

        val repo = StateRepository(applicationContext)
        setContent {
            var previewTheme by rememberSaveable { mutableStateOf(ChiefThemeMode.CLASH.key) }
            ChiefTimerTheme(themeKey = previewTheme) {
                WarWidgetConfigScreen(
                    repo = repo,
                    appWidgetId = appWidgetId,
                    onThemePreviewChange = { previewTheme = it },
                    onDone = { tag, theme ->
                        lifecycleScope.launch {
                            repo.setWidgetAccount(appWidgetId, tag)
                            repo.setWidgetTheme(appWidgetId, theme)
                            WarWidgetUpdater.updateAll(applicationContext, force = true)
                            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
                            finish()
                        }
                    },
                    onCancel = { finish() },
                )
            }
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrap(newBase))
    }
}

@Composable
private fun WarWidgetConfigScreen(
    repo: StateRepository,
    appWidgetId: Int,
    onThemePreviewChange: (String) -> Unit,
    onDone: (String, String) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val accounts by repo.accounts.collectAsState(initial = emptyList())
    val selectedTag by repo.selectedAccountTag.collectAsState(initial = null)
    var chosenTag by rememberSaveable { mutableStateOf("") }
    var theme by rememberSaveable { mutableStateOf(ChiefThemeMode.CLASH.key) }
    var winterActive by remember { mutableStateOf(false) }

    LaunchedEffect(appWidgetId, accounts, selectedTag) {
        winterActive = WinterVillageGate.active(context)
        val savedAcct = repo.getWidgetAccount(appWidgetId)
        if (chosenTag.isEmpty()) {
            chosenTag = savedAcct ?: selectedTag ?: accounts.firstOrNull()?.tag.orEmpty()
        }
        theme = repo.getWidgetTheme(appWidgetId)
    }
    LaunchedEffect(theme) { onThemePreviewChange(theme) }

    val p = LocalChiefPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(p.screenBgTop, p.screenBgBot)))
            .systemBarsPadding()
            .padding(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TavernWoodBanner(modifier = Modifier.fillMaxWidth()) {
                ClashOutlinedText(
                    text = stringResource(R.string.war_widget_config_title),
                    fontSize = 16.sp,
                    color = TavernGold,
                )
            }
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    ThemeSelectorGrid(
                        selectedTheme = theme,
                        onSelect = { theme = it },
                        includeWinter = winterActive,
                        includeFrost = true,
                    )
                    GlassSetup(appWidgetId, theme)
                }
                if (accounts.size > 1) {
                    item {
                        Text(
                            text = stringResource(R.string.widget_choose_account),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    items(accounts, key = { it.tag }) { acct ->
                        val active = acct.tag == chosenTag
                        TavernStoneCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { chosenTag = acct.tag },
                            highlighted = active,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    ClashOutlinedText(
                                        text = acct.displayName,
                                        color = if (active) TavernGold else MaterialTheme.colorScheme.onSurface,
                                        fontSize = 15.sp,
                                    )
                                    Text(
                                        text = acct.tag,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (active) {
                                    Text(
                                        text = "✓",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TavernGold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Clash3DButton(
                    style = ClashButtonStyle.STONE,
                    onClick = onCancel,
                    modifier = Modifier.weight(1f),
                ) {
                    ClashOutlinedText(stringResource(R.string.action_cancel), fontSize = 14.sp)
                }
                Clash3DButton(
                    style = ClashButtonStyle.GREEN,
                    onClick = { onDone(chosenTag, theme) },
                    modifier = Modifier.weight(1f),
                ) {
                    ClashOutlinedText(stringResource(R.string.action_save), fontSize = 14.sp)
                }
            }
        }
    }
}

class WarListService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        return Factory(applicationContext, id)
    }

    private class Factory(private val context: Context, private val id: Int) : RemoteViewsFactory {
        private var rows: List<RemoteViews> = emptyList()
        override fun onCreate() {}
        override fun onDestroy() { rows = emptyList() }
        override fun onDataSetChanged() {
            rows = runCatching { kotlinx.coroutines.runBlocking { WarWidgetUpdater.buildListItems(context, id) } }
                .getOrNull().orEmpty()
        }
        override fun getCount(): Int = rows.size
        override fun getViewAt(position: Int): RemoteViews? = rows.getOrNull(position)
        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount(): Int = 6
        override fun getItemId(position: Int): Long = position.toLong()
        override fun hasStableIds(): Boolean = false
    }
}
