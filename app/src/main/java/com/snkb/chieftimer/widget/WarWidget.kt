@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.snkb.chieftimer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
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
                manager.updateAppWidget(
                    id,
                    render(app, renderer, view, accounts.size > 1, theme, tag, opts, id, now),
                )
            }
        }
        return widgetIds.size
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
        val minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 160)
        val rv = RemoteViews(context.packageName, R.layout.widget_war)

        rv.setInt(R.id.panel, "setBackgroundResource", t.panel)
        rv.setInt(R.id.header, "setBackgroundResource", t.headerBg)
        rv.setInt(R.id.sync_button, "setBackgroundResource", t.syncButton)
        rv.setInt(R.id.war_score_box, "setBackgroundResource", t.rowSlot)
        rv.setInt(R.id.war_my_attacks, "setBackgroundResource", t.pillOff)
        rv.setInt(R.id.war_clan_attacks, "setBackgroundResource", t.pillOff)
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

        val openOnlinePi = PendingIntent.getActivity(
            context,
            appWidgetId + 50_000,
            Intent(context, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_OPEN_PAGE, MainActivity.PAGE_ONLINE)
                if (!tag.isNullOrBlank()) putExtra(MainActivity.EXTRA_SELECT_TAG, tag)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        rv.setOnClickPendingIntent(R.id.body, openOnlinePi)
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
            rv.setViewVisibility(R.id.body, View.GONE)
            rv.setViewVisibility(R.id.empty, View.VISIBLE)
            rv.setTextViewText(R.id.empty, localizeWarMessage(ctx, view.message))
            rv.setTextColor(R.id.empty, t.sub)
            return rv
        }

        rv.setViewVisibility(R.id.empty, View.GONE)
        rv.setViewVisibility(R.id.body, View.VISIBLE)
        rv.setViewVisibility(R.id.war_state, View.VISIBLE)
        rv.setTextViewText(R.id.war_state, stats.shortState(now))
        rv.setTextColor(R.id.war_state, t.gold)

        rv.setTextViewText(R.id.war_us_name, stats.us.name)
        rv.setTextColor(R.id.war_us_name, t.text)
        rv.setTextViewText(R.id.war_us_pct, stats.us.destructionText)
        rv.setTextColor(R.id.war_us_pct, t.sub)

        rv.setTextViewText(R.id.war_score, stats.scoreText)
        rv.setTextColor(R.id.war_score, if (stats.leading) t.gold else t.text)

        rv.setTextViewText(R.id.war_them_name, stats.them.name)
        rv.setTextColor(R.id.war_them_name, t.text)
        rv.setTextViewText(R.id.war_them_pct, stats.them.destructionText)
        rv.setTextColor(R.id.war_them_pct, t.sub)

        rv.setTextViewText(R.id.war_my_attacks, stats.myAttacksText)
        rv.setTextColor(R.id.war_my_attacks, if (stats.myAttacksLeft > 0) t.gold else t.text)
        rv.setTextViewText(R.id.war_clan_attacks, stats.clanAttacksText)
        rv.setTextColor(R.id.war_clan_attacks, t.sub)

        rv.removeAllViews(R.id.war_attacks_list)
        val maxRows = when {
            minHeightDp >= 250 -> 6
            minHeightDp >= 185 -> 3
            else -> 0
        }
        val shownAttacks = stats.attacks.take(maxRows)
        if (shownAttacks.isEmpty()) {
            rv.setViewVisibility(R.id.war_attacks_list, View.GONE)
        } else {
            rv.setViewVisibility(R.id.war_attacks_list, View.VISIBLE)
            for (atk in shownAttacks) {
                val row = RemoteViews(context.packageName, R.layout.widget_war_attack_row)
                row.setInt(R.id.war_atk_row, "setBackgroundResource", t.rowSlot)
                val prefix = if (atk.ours) "⚔ " else "🛡 "
                row.setTextViewText(R.id.war_atk_names, "$prefix${atk.attacker} → ${atk.defender}")
                row.setTextColor(R.id.war_atk_names, t.text)
                row.setTextViewText(R.id.war_atk_res, "${"★".repeat(atk.stars.coerceIn(0, 3))} ${atk.destructionText}")
                row.setTextColor(R.id.war_atk_res, if (atk.ours) t.gold else t.sub)
                rv.addView(R.id.war_attacks_list, row)
            }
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
                    )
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
