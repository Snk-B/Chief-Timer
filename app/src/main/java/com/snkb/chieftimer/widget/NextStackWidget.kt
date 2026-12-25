@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.snkb.chieftimer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.MainActivity
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.AccountMeta
import com.snkb.chieftimer.core.AccountSettings
import com.snkb.chieftimer.core.AppSettings
import com.snkb.chieftimer.core.Countdown
import com.snkb.chieftimer.core.NameMap
import com.snkb.chieftimer.core.RowKind
import com.snkb.chieftimer.core.UpgradeTimes
import com.snkb.chieftimer.core.WidgetModelBuilder
import com.snkb.chieftimer.core.WidgetText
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
import com.snkb.chieftimer.ui.ThemeSelectorGrid
import com.snkb.chieftimer.ui.theme.ChiefThemeMode
import com.snkb.chieftimer.ui.theme.ChiefTimerTheme
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGold
import com.snkb.chieftimer.ui.theme.TavernGreenLight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale

object NextStackStore {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("next_stack_widget", Context.MODE_PRIVATE)

    fun getOrder(c: Context, id: Int): List<String> =
        prefs(c).getString("order_$id", null)?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

    fun setOrder(c: Context, id: Int, tags: List<String>) {
        prefs(c).edit().putString("order_$id", tags.joinToString(",")).apply()
    }

    fun getSources(c: Context, id: Int, tag: String): Set<String> =
        prefs(c).getStringSet("src_${id}_$tag", null)?.filter { it in NextWidgetSources.KEYS }?.toSet()?.takeIf { it.isNotEmpty() }
            ?: NextWidgetSources.KEYS.toSet()

    fun setSources(c: Context, id: Int, tag: String, sources: Set<String>) {
        val clean = sources.filter { it in NextWidgetSources.KEYS }.toSet().ifEmpty { NextWidgetSources.KEYS.toSet() }
        prefs(c).edit().putStringSet("src_${id}_$tag", clean).apply()
    }

    fun getPage(c: Context, id: Int): Int = prefs(c).getInt("page_$id", 0).coerceAtLeast(0)

    fun setPage(c: Context, id: Int, page: Int) {
        prefs(c).edit().putInt("page_$id", page.coerceAtLeast(0)).apply()
    }

    fun clear(c: Context, id: Int) {
        val ed = prefs(c).edit().remove("order_$id").remove("page_$id")
        prefs(c).all.keys.filter { it.startsWith("src_${id}_") }.forEach { ed.remove(it) }
        ed.apply()
    }
}

class NextStackReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refresh(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        refresh(context)
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        ids.forEach {
            NextStackStore.clear(context, it)
            WidgetGlass.forget(context, it)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action == ACTION_NEXT || action == ACTION_PREV) {
            val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val delta = if (action == ACTION_NEXT) 1 else -1
                        NextStackUpdater.step(context.applicationContext, id, delta)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    private fun refresh(context: Context) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                NextStackUpdater.updateAll(context.applicationContext, force = true)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_NEXT = "com.snkb.chieftimer.ACTION_STACK_NEXT"
        const val ACTION_PREV = "com.snkb.chieftimer.ACTION_STACK_PREV"
    }
}

object NextStackUpdater {
    fun ids(context: Context): IntArray = AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context, NextStackReceiver::class.java))

    suspend fun step(context: Context, id: Int, delta: Int) {
        val repo = StateRepository(context)
        val accounts = orderedAccounts(context, id, repo.accounts.first())
        if (accounts.size <= 1) return
        val cur = NextStackStore.getPage(context, id) % accounts.size
        val next = (cur + delta + accounts.size) % accounts.size
        NextStackStore.setPage(context, id, next)
        updateAll(context, force = true)
    }

    private fun orderedAccounts(context: Context, id: Int, all: List<AccountMeta>): List<AccountMeta> {
        val saved = NextStackStore.getOrder(context, id)
        if (saved.isEmpty()) return all
        val byTag = all.associateBy { it.tag }
        return saved.mapNotNull { byTag[it] }.ifEmpty { all }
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
        val allAccounts = repo.accounts.first()
        val global = repo.currentSettings()
        val names = Names.get(app)
        val times = Times.get(app)
        val texts = WidgetTexts.get(app)
        val now = System.currentTimeMillis() / 1000L

        for (id in widgetIds) {
            runCatching {
                val accounts = orderedAccounts(app, id, allAccounts)
                val theme = repo.getWidgetTheme(id)
                val rv = render(app, renderer, repo, global, names, times, texts, now, id, theme, accounts)
                manager.updateAppWidget(id, rv)
            }
        }
        return widgetIds.size
    }

    private suspend fun render(
        context: Context,
        renderer: WidgetRenderer,
        repo: StateRepository,
        global: AppSettings,
        names: NameMap,
        times: UpgradeTimes,
        texts: WidgetText,
        now: Long,
        appWidgetId: Int,
        theme: String,
        accounts: List<AccountMeta>,
    ): RemoteViews {
        val ctx = LanguageManager.wrap(context)
        val t = renderer.palette(theme)
        val rv = RemoteViews(context.packageName, R.layout.widget_next_stack)

        WidgetGlass.panel(context, rv, appWidgetId, t.panel)
        rv.setInt(R.id.stack_icon_slot, "setBackgroundResource", t.iconSlot)

        val openAppPi = PendingIntent.getActivity(
            context,
            appWidgetId + 60_000,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        if (accounts.isEmpty()) {
            rv.setImageViewResource(R.id.stack_icon, R.mipmap.ic_launcher_round)
            rv.setTextViewText(R.id.stack_title, ctx.getString(R.string.next_stack_widget_name))
            rv.setTextColor(R.id.stack_title, t.text)
            rv.setViewVisibility(R.id.stack_chrono, View.GONE)
            rv.setViewVisibility(R.id.stack_text, View.VISIBLE)
            val syncTxt = ctx.getString(R.string.widget_sync)
            rv.setTextViewText(R.id.stack_text, syncTxt)
            rv.setTextColor(R.id.stack_text, t.idle)
            WidgetTextImage.apply(
                context, rv, R.id.stack_text, R.id.stack_text_img,
                listOf(WidgetTextImage.Part(syncTxt, 12f, t.idle)),
                maxWidthDp = 160f, heightDp = 15f, shadow = false,
            )
            rv.setViewVisibility(R.id.stack_pager, View.GONE)
            rv.setOnClickPendingIntent(R.id.stack_card, openAppPi)
            return rv
        }

        val page = NextStackStore.getPage(context, appWidgetId) % accounts.size
        val acctMeta = accounts[page]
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
            theme, texts, GoldPassStore.reduction(context, acctMeta.tag),
        )
        val sources = NextStackStore.getSources(context, appWidgetId, acctMeta.tag)
        val next = NextFreeWidgetUpdater.nextRow(model, sources)
        val icons = WidgetIcons.get(context)
        val density = context.resources.displayMetrics.density
        val iconPx = (32 * density * 1.5f).toInt().coerceAtLeast(48)

        val title = if (next != null) "${acctMeta.displayName} · ${next.name}" else acctMeta.displayName
        rv.setTextViewText(R.id.stack_title, title)
        rv.setTextColor(R.id.stack_title, t.text)
        WidgetTextImage.apply(
            context,
            rv,
            R.id.stack_title,
            R.id.stack_title_img,
            listOf(WidgetTextImage.Part(title, 12.5f, t.text)),
            maxWidthDp = 190f,
            heightDp = 15f,
        )

        noteEdge(next, global.liveCountdown)
        if (!model.hasData || next == null) {
            rv.setImageViewResource(R.id.stack_icon, R.mipmap.ic_launcher_round)
            rv.setViewVisibility(R.id.stack_chrono, View.GONE)
            rv.setViewVisibility(R.id.stack_text, View.VISIBLE)
            val txt = if (!model.hasData) ctx.getString(R.string.widget_sync) else ctx.getString(R.string.next_free_idle)
            rv.setTextViewText(R.id.stack_text, txt)
            rv.setTextColor(R.id.stack_text, t.idle)
            WidgetTextImage.apply(
                context, rv, R.id.stack_text, R.id.stack_text_img,
                listOf(WidgetTextImage.Part(txt, 12f, t.idle)),
                maxWidthDp = 160f, heightDp = 15f, shadow = false,
            )
        } else {
            val bmp = next.iconIds.firstNotNullOfOrNull { icons.bitmapForLevel(it, next.iconLevel, iconPx) }
            if (bmp != null) rv.setImageViewBitmap(R.id.stack_icon, bmp)
            else rv.setImageViewResource(R.id.stack_icon, R.mipmap.ic_launcher_round)

            val nowMs = System.currentTimeMillis()
            val elapsed = SystemClock.elapsedRealtime()
            val locale = ctx.resources.configuration.locales[0] ?: Locale.getDefault()
            val finishLbl = next.finishAt?.let { Countdown.finishLabel(it, nowMs / 1000L, locale = locale) }
            val segment = if (global.liveCountdown && next.kind == RowKind.RUNNING && model.widgetTimeFormat != "finish") {
                next.finishAt?.let { Countdown.segment(it, nowMs, model.text.day) }
            } else null

            rv.setTextColor(R.id.stack_chrono, t.gold)
            rv.setTextColor(R.id.stack_text, t.gold)
            when {
                model.widgetTimeFormat == "finish" && finishLbl != null -> {
                    rv.setViewVisibility(R.id.stack_chrono, View.GONE)
                    rv.setViewVisibility(R.id.stack_text, View.VISIBLE)
                    rv.setTextViewText(R.id.stack_text, finishLbl)
                    WidgetTextImage.apply(
                        context, rv, R.id.stack_text, R.id.stack_text_img,
                        listOf(WidgetTextImage.Part(finishLbl, 12f, t.gold)),
                        maxWidthDp = 160f, heightDp = 15f, shadow = false,
                    )
                }
                segment != null -> {
                    rv.setChronometer(R.id.stack_chrono, elapsed + segment.chronometerMs, segment.format, true)
                    rv.setChronometerCountDown(R.id.stack_chrono, true)
                    rv.setViewVisibility(R.id.stack_chrono, View.VISIBLE)
                    rv.setViewVisibility(R.id.stack_text, View.GONE)
                    rv.setViewVisibility(R.id.stack_text_img, View.GONE)
                }
                else -> {
                    rv.setViewVisibility(R.id.stack_chrono, View.GONE)
                    rv.setViewVisibility(R.id.stack_text, View.VISIBLE)
                    rv.setTextViewText(R.id.stack_text, next.staticStatus)
                    WidgetTextImage.apply(
                        context, rv, R.id.stack_text, R.id.stack_text_img,
                        listOf(WidgetTextImage.Part(next.staticStatus, 12f, t.gold)),
                        maxWidthDp = 160f, heightDp = 15f, shadow = false,
                    )
                }
            }
        }

        if (accounts.size > 1) {
            val nextPi = PendingIntent.getBroadcast(
                context,
                appWidgetId + 62_000,
                Intent(context, NextStackReceiver::class.java).apply {
                    action = NextStackReceiver.ACTION_NEXT
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            rv.setViewVisibility(R.id.stack_pager, View.VISIBLE)
            // Tapping the card cycles accounts (arrows removed for cleaner space)
            rv.setOnClickPendingIntent(R.id.stack_card, nextPi)

            rv.removeAllViews(R.id.stack_dots)
            if (accounts.size <= 5) {
                rv.setViewVisibility(R.id.stack_dots, View.VISIBLE)
                rv.setViewVisibility(R.id.stack_counter, View.GONE)
                for (i in accounts.indices) {
                    val dot = RemoteViews(context.packageName, R.layout.widget_stack_dot)
                    val color = if (i == page) t.gold else t.sub
                    dot.setInt(R.id.dot, "setColorFilter", color)
                    rv.addView(R.id.stack_dots, dot)
                }
            } else {
                rv.setViewVisibility(R.id.stack_dots, View.GONE)
                rv.setViewVisibility(R.id.stack_counter, View.VISIBLE)
                rv.setTextViewText(R.id.stack_counter, "${page + 1} / ${accounts.size}")
                rv.setTextColor(R.id.stack_counter, t.sub)
            }
        } else {
            rv.setViewVisibility(R.id.stack_pager, View.GONE)
            rv.setOnClickPendingIntent(R.id.stack_card, openAppPi)
        }
        return rv
    }
}

class NextStackConfigActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrap(newBase))
    }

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

        val repo = StateRepository(this)
        setContent {
            val global by repo.settings.collectAsState(initial = AppSettings())
            val mode = ChiefThemeMode.fromKey(global.effectiveAppTheme)
            ChiefTimerTheme(mode.key) {
                NextStackConfigScreen(
                    appWidgetId = appWidgetId,
                    repo = repo,
                    onCancel = { finish() },
                    onDone = {
                        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
                        finish()
                    },
                )
            }
        }
    }
}

@Composable
private fun NextStackConfigScreen(
    appWidgetId: Int,
    repo: StateRepository,
    onCancel: () -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pal = LocalChiefPalette.current
    val allAccounts by repo.accounts.collectAsState(initial = emptyList())
    var selectedTheme by remember { mutableStateOf("clash") }
    var orderedTags by remember { mutableStateOf<List<String>>(emptyList()) }
    var enabledTags by remember { mutableStateOf<Set<String>>(emptySet()) }
    val perAccountSources = remember { mutableStateMapOf<String, Set<String>>() }
    var sourceDialogTag by remember { mutableStateOf<String?>(null) }
    var initialized by remember { mutableStateOf(false) }

    LaunchedEffect(allAccounts) {
        if (!initialized && allAccounts.isNotEmpty()) {
            selectedTheme = repo.getWidgetTheme(appWidgetId)
            val saved = NextStackStore.getOrder(context, appWidgetId)
            val validSaved = saved.filter { tag -> allAccounts.any { it.tag == tag } }
            val rest = allAccounts.map { it.tag }.filter { it !in validSaved }
            orderedTags = validSaved + rest
            enabledTags = if (validSaved.isNotEmpty()) validSaved.toSet() else allAccounts.map { it.tag }.toSet()
            allAccounts.forEach { a ->
                perAccountSources[a.tag] = NextStackStore.getSources(context, appWidgetId, a.tag)
            }
            initialized = true
        }
    }

    val byTag = allAccounts.associateBy { it.tag }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(pal.screenBgTop, pal.screenBgMid, pal.screenBgBot)))
            .systemBarsPadding(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ClashOutlinedText(
                text = stringResource(R.string.next_stack_widget_name),
                fontSize = 18.sp,
                color = TavernGold,
                strokeWidth = 4.5f,
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    TavernStoneCard {
                        ClashOutlinedText(text = stringResource(R.string.widget_theme), fontSize = 15.sp, color = TavernGold, strokeWidth = 4f)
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

                item {
                    Text(
                        text = stringResource(R.string.next_stack_accounts_hint),
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                    )
                }

                itemsIndexed(orderedTags, key = { _, tag -> tag }) { idx, tag ->
                    val acct = byTag[tag] ?: return@itemsIndexed
                    val checked = tag in enabledTags
                    val srcs = perAccountSources[tag] ?: NextWidgetSources.KEYS.toSet()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(pal.cardMid)
                            .border(1.dp, if (checked) TavernGold else pal.barTrackRim, RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { on ->
                                enabledTags = if (on) enabledTags + tag else (enabledTags - tag).ifEmpty { enabledTags }
                            },
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = acct.displayName,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${srcs.size}/${NextWidgetSources.KEYS.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TavernGreenLight,
                            )
                        }
                        OutlinedButton(onClick = { sourceDialogTag = tag }) {
                            Text(stringResource(R.string.next_stack_choose), maxLines = 1)
                        }
                        TextButton(
                            enabled = idx > 0,
                            onClick = {
                                val m = orderedTags.toMutableList()
                                m[idx] = m[idx - 1].also { m[idx - 1] = m[idx] }
                                orderedTags = m
                            },
                        ) { Text("↑", color = TavernGold) }
                        TextButton(
                            enabled = idx < orderedTags.lastIndex,
                            onClick = {
                                val m = orderedTags.toMutableList()
                                m[idx] = m[idx + 1].also { m[idx + 1] = m[idx] }
                                orderedTags = m
                            },
                        ) { Text("↓", color = TavernGold) }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Clash3DButton(onClick = onCancel, style = ClashButtonStyle.STONE, modifier = Modifier.weight(1f)) {
                    ClashOutlinedText(stringResource(R.string.action_cancel), fontSize = 14.sp)
                }
                Clash3DButton(
                    onClick = {
                        scope.launch {
                            val chosen = orderedTags.filter { it in enabledTags }
                            repo.setWidgetTheme(appWidgetId, selectedTheme)
                            NextStackStore.setOrder(context, appWidgetId, chosen)
                            NextStackStore.setPage(context, appWidgetId, 0)
                            chosen.forEach { tag ->
                                NextStackStore.setSources(
                                    context,
                                    appWidgetId,
                                    tag,
                                    perAccountSources[tag] ?: NextWidgetSources.KEYS.toSet(),
                                )
                            }
                            NextStackUpdater.updateAll(context, force = true)
                            onDone()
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

    sourceDialogTag?.let { tag ->
        val acctName = byTag[tag]?.displayName ?: tag
        val current = perAccountSources[tag] ?: NextWidgetSources.KEYS.toSet()
        AlertDialog(
            onDismissRequest = { sourceDialogTag = null },
            title = { Text(acctName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val labels = listOf(
                        "builders" to R.string.filter_builders,
                        "lab" to R.string.filter_lab,
                        "pets" to R.string.filter_pets,
                        "bb" to R.string.filter_bb,
                    )
                    labels.forEach { (key, res) ->
                        val on = key in current
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val next = if (on) current - key else current + key
                                    if (next.isNotEmpty()) perAccountSources[tag] = next
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = on,
                                onCheckedChange = { want ->
                                    val next = if (want) current + key else current - key
                                    if (next.isNotEmpty()) perAccountSources[tag] = next
                                },
                            )
                            Text(stringResource(res))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { sourceDialogTag = null }) { Text(stringResource(R.string.whats_new_got_it)) }
            },
        )
    }
}
