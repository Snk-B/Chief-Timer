@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.snkb.chieftimer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.saveable.rememberSaveable
import com.snkb.chieftimer.ui.SplashOverlay
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.snkb.chieftimer.core.AppSettings
import com.snkb.chieftimer.core.AppState
import com.snkb.chieftimer.core.SyncLog
import com.snkb.chieftimer.core.WidgetModelBuilder
import com.snkb.chieftimer.data.Names
import com.snkb.chieftimer.data.StateRepository
import com.snkb.chieftimer.data.Times
import com.snkb.chieftimer.data.WidgetTexts
import com.snkb.chieftimer.sync.SyncRunner
import com.snkb.chieftimer.ui.ChiefTimerContent
import com.snkb.chieftimer.ui.PlayerNameDialog
import com.snkb.chieftimer.ui.GoldPassDialog
import com.snkb.chieftimer.core.GoldPassLogic
import com.snkb.chieftimer.sync.GoldPassStore
import com.snkb.chieftimer.sync.ClipboardAutoSync
import androidx.lifecycle.lifecycleScope
import com.snkb.chieftimer.ui.theme.ChiefTimerTheme
import com.snkb.chieftimer.widget.WidgetPreviews
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.snkb.chieftimer.locale.LanguageManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        syncRequestHandled = savedInstanceState != null
        val playSplash = savedInstanceState == null
        intent?.getStringExtra(EXTRA_SELECT_TAG)?.let { rootSelectTag(it) }
        requestedOpenPage.value = intent?.getStringExtra(EXTRA_OPEN_PAGE)
        com.snkb.chieftimer.update.UpdateCheckJob.sync(this)
        if (savedInstanceState == null) {
            if (!com.snkb.chieftimer.update.Connectivity.isOnline(this)) {
                android.widget.Toast.makeText(this, R.string.offline_toast, android.widget.Toast.LENGTH_LONG).show()
            }
            lifecycleScope.launch(Dispatchers.Default) {
                runCatching { com.snkb.chieftimer.widget.WidgetUpdater.updateAll(applicationContext, "app") }
            }
        }
        val rootRepo = StateRepository(this)
        setContent {
            val rootSettings by rootRepo.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            ChiefTimerTheme(themeKey = rootSettings.effectiveAppTheme) {
                var splash by rememberSaveable { mutableStateOf(playSplash) }
                Box(Modifier.fillMaxSize()) {
                    ChiefTimerApp(
                        repo = rootRepo,
                        externalBusy = externalSyncBusy.value,
                        openPageRequest = requestedOpenPage.value,
                        onOpenPageHandled = { requestedOpenPage.value = null },
                    )
                    AnimatedVisibility(
                        visible = splash,
                        exit = fadeOut(tween(320)) + scaleOut(targetScale = 1.12f, animationSpec = tween(320)),
                    ) { SplashOverlay { splash = false } }
                }
            }
        }
    }

    private var syncRequested = false
    private var syncRequestHandled = false
    private var syncGeneration = 0
    private val externalSyncBusy = mutableStateOf(false)
    private val requestedOpenPage = mutableStateOf<String?>(null)

    override fun onResume() {
        super.onResume()
        com.snkb.chieftimer.companion.CompanionService.onHostResumed(this)
        lifecycleScope.launch(Dispatchers.Default) {
            runCatching { com.snkb.chieftimer.online.OnlineRefresher.refreshIfStale(applicationContext, "app") }
        }
    }

    private fun rootSelectTag(tag: String) {
        lifecycleScope.launch { runCatching { StateRepository(applicationContext).selectAccount(tag) } }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        syncRequested = intent.getBooleanExtra(EXTRA_SYNC_NOW, false)
        intent.getStringExtra(EXTRA_SELECT_TAG)?.let { rootSelectTag(it) }
        intent.getStringExtra(EXTRA_OPEN_PAGE)?.let { requestedOpenPage.value = it }
    }

    /** Android 10+ only lets the focused app read the clipboard, so the check waits for window focus. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        if (intent?.getBooleanExtra(EXTRA_SYNC_NOW, false) == true && !syncRequestHandled) {
            syncRequested = true
            syncRequestHandled = true
        }
        if (syncRequested) {
            syncRequested = false
            val rawClip = SyncRunner.readClipboard(this)
            ClipboardAutoSync.markUsed(this, rawClip)
            val gen = ++syncGeneration
            lifecycleScope.launch {
                externalSyncBusy.value = true
                val startedAt = System.currentTimeMillis()
                try {
                    val r = runCatching { SyncRunner.sync(this@MainActivity, rawClip, "widget") }.getOrNull()
                    if (r != null && !r.ok) android.widget.Toast.makeText(this@MainActivity, r.message, android.widget.Toast.LENGTH_LONG).show()
                } finally {
                    val elapsed = System.currentTimeMillis() - startedAt
                    if (elapsed < 600L) delay(600L - elapsed)
                    if (syncGeneration == gen) externalSyncBusy.value = false
                }
            }
            return
        }
        if (!ClipboardAutoSync.enabled(this)) return
        val rawClip = SyncRunner.readClipboard(this)
        val gen = ++syncGeneration
        lifecycleScope.launch {
            val clip = withContext(Dispatchers.Default) { ClipboardAutoSync.pending(this@MainActivity, rawClip) } ?: return@launch
            ClipboardAutoSync.markUsed(this@MainActivity, clip)
            externalSyncBusy.value = true
            val startedAt = System.currentTimeMillis()
            try {
                runCatching { SyncRunner.sync(this@MainActivity, clip, "auto") }
            } finally {
                val elapsed = System.currentTimeMillis() - startedAt
                if (elapsed < 600L) delay(600L - elapsed)
                if (syncGeneration == gen) externalSyncBusy.value = false
            }
        }
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        com.snkb.chieftimer.ui.SnowTouch.x = ev.x
        com.snkb.chieftimer.ui.SnowTouch.y = ev.y
        com.snkb.chieftimer.ui.SnowTouch.down = ev.actionMasked != android.view.MotionEvent.ACTION_UP &&
            ev.actionMasked != android.view.MotionEvent.ACTION_CANCEL
        return super.dispatchTouchEvent(ev)
    }

    companion object {
        const val EXTRA_SYNC_NOW = "sync_now"
        const val EXTRA_SELECT_TAG = "select_tag"
        const val EXTRA_OPEN_PAGE = "open_page"
        const val PAGE_ROADMAP = "roadmap"
        const val PAGE_ONLINE = "online"
    }
}

private data class ScreenData(val state: AppState, val settings: AppSettings, val log: SyncLog)
private sealed interface LoadState {
    data object Loading : LoadState
    data class Ready(val data: ScreenData) : LoadState
    data class Failed(val message: String) : LoadState
}

@Composable
private fun ChiefTimerApp(
    repo: StateRepository = StateRepository(LocalContext.current),
    externalBusy: Boolean = false,
    openPageRequest: String? = null,
    onOpenPageHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val dataVersion = com.snkb.chieftimer.data.MaxDataStore.version
    val namesState = androidx.compose.runtime.produceState<com.snkb.chieftimer.core.NameMap?>(initialValue = null, dataVersion) {
        value = withContext(Dispatchers.IO) { Names.get(context) }
    }
    val timesState = androidx.compose.runtime.produceState<com.snkb.chieftimer.core.UpgradeTimes?>(initialValue = null, dataVersion) {
        value = withContext(Dispatchers.IO) { Times.get(context) }
    }
    val widgetTextState = androidx.compose.runtime.produceState<com.snkb.chieftimer.core.WidgetText?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { WidgetTexts.get(context) }
    }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var retry by remember { mutableIntStateOf(0) }

    // Accounts synced before the Town Hall picture existed get their level filled in once.
    LaunchedEffect(Unit) { repo.backfillTownHall() }
    LaunchedEffect(Unit) {
        val app = context.applicationContext
        runCatching { com.snkb.chieftimer.ui.GameIconCache.warmUp(app) }
        withContext(Dispatchers.IO) {
            runCatching { com.snkb.chieftimer.data.MaxDataStore.get(app) }
            runCatching { com.snkb.chieftimer.update.EventsStore.load(app) }
            runCatching { com.snkb.chieftimer.update.ClashKingDatesStore.load(app) }
            runCatching { com.snkb.chieftimer.widget.WidgetIcons.get(app).warmUp() }
        }
    }
    val accounts by repo.accounts.collectAsStateWithLifecycle(initialValue = emptyList())
    val selectedTag by repo.selectedAccountTag.collectAsStateWithLifecycle(initialValue = null)

    val dataFlow = remember(repo, retry) {
        combine(repo.state, repo.settings, repo.syncLog, ::ScreenData)
            .map<ScreenData, LoadState> { LoadState.Ready(it) }
            .catch { emit(LoadState.Failed(it.message ?: "Could not read saved village data.")) }
    }
    val loadState by dataFlow.collectAsStateWithLifecycle(initialValue = LoadState.Loading)
    val nowState = remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val nowMs = System.currentTimeMillis()
                nowState.longValue = nowMs / 1_000L
                delay(1_005L - (nowMs % 1_000L))
            }
        }
    }
    var busy by remember { mutableStateOf(false) }

    when (val loaded = loadState) {
        LoadState.Loading -> Surface {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LoadingIndicator()
                Text("Loading your village…", Modifier.padding(top = 16.dp))
            }
        }
        is LoadState.Failed -> Surface {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                Text("Could not load your village", style = MaterialTheme.typography.titleLarge)
                Text(loaded.message)
                Button(onClick = { retry++ }) { Text("Try again") }
            }
        }
        is LoadState.Ready -> {
            val names = namesState.value
            val times = timesState.value
            val widgetText = widgetTextState.value
            if (names == null || times == null || widgetText == null) {
                Surface {
                    Column(
                        Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        LoadingIndicator()
                        Text("Loading your village…", Modifier.padding(top = 16.dp))
                    }
                }
                return
            }
            val (state, settings, log) = loaded.data
            val previewLang = com.snkb.chieftimer.locale.LanguageManager.language(context)
            LaunchedEffect(settings.effectiveWidgetTheme, previewLang) {
                withContext(Dispatchers.Default) {
                    runCatching { WidgetPreviews.update(context, settings.effectiveWidgetTheme) }
                }
            }
            val goldPass = remember(selectedTag, GoldPassStore.version) { GoldPassStore.reduction(context, selectedTag) }
            val buildModel = remember(state, settings, names, times, selectedTag, widgetText, goldPass) {
                { ts: Long -> WidgetModelBuilder.build(state, settings, names, times, ts, selectedTag ?: "", text = widgetText, goldPass = goldPass) }
            }
            val changeSettings: ((AppSettings) -> AppSettings) -> Unit = { change ->
                scope.launch {
                    try {
                        repo.updateSettings(change)
                        SyncRunner.refreshWidgets(context, "app")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        snackbar.showSnackbar("Could not finish updating settings: ${e.message}")
                    }
                }
            }
            val changeState: ((AppState) -> AppState) -> Unit = { change ->
                scope.launch {
                    try {
                        repo.modifyState(change)
                        SyncRunner.refreshWidgets(context, "app")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        snackbar.showSnackbar("Could not update boosts or events: ${e.message}")
                    }
                }
            }
            val month by remember { derivedStateOf { GoldPassLogic.monthKey(nowState.longValue) } }
            var goldPassOpen by remember { mutableStateOf(false) }
            LaunchedEffect(selectedTag, month, GoldPassStore.version, settings.needsPlayerName, state.export != null) {
                if (!settings.needsPlayerName && state.export != null &&
                    GoldPassLogic.needsAsk(GoldPassStore.answer(context, selectedTag).month, month, GoldPassStore.askMonthly(context))
                ) goldPassOpen = true
            }
            if (goldPassOpen) {
                GoldPassDialog(
                    initial = GoldPassStore.answer(context, selectedTag),
                    onSave = { gold, b, r, re ->
                        GoldPassStore.save(context, selectedTag, month, gold, b, r, re)
                        goldPassOpen = false
                        scope.launch { SyncRunner.refreshWidgets(context, "app") }
                    },
                    onLater = { goldPassOpen = false },
                )
            }
            if (settings.needsPlayerName && state.export != null) {
                androidx.compose.runtime.key(selectedTag) {
                    val answer = { name: String -> changeSettings { it.copy(playerName = name) } }
                    PlayerNameDialog(null, true, onDone = answer, onDismiss = { answer("") })
                }
            }
            val isBusy = busy || externalBusy
            ChiefTimerContent(
                state = state,
                settings = settings,
                buildModel = buildModel,
                log = log,
                accounts = accounts,
                selectedTag = selectedTag,
                nowState = nowState,
                timesCount = times.size,
                busy = isBusy,
                onSync = {
                    if (!isBusy) {
                        busy = true
                        val clipboard = SyncRunner.readClipboard(context)
                        ClipboardAutoSync.markUsed(context, clipboard)
                        scope.launch {
                            val startedAt = System.currentTimeMillis()
                            try {
                                SyncRunner.sync(context, clipboard, "app")
                                nowState.longValue = System.currentTimeMillis() / 1000
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                snackbar.showSnackbar("Could not finish syncing: ${e.message}")
                            } finally {
                                val elapsed = System.currentTimeMillis() - startedAt
                                if (elapsed < 450L) delay(450L - elapsed)
                                busy = false
                            }
                        }
                    }
                },
                onSettingsChange = changeSettings,
                onStateChange = changeState,
                onSelectAccount = { tag -> scope.launch { repo.selectAccount(tag) } },
                onRenameAccount = { tag, name -> scope.launch { repo.renameAccount(tag, name) } },
                onDeleteAccount = { tag -> scope.launch { repo.deleteAccount(tag); SyncRunner.refreshWidgets(context, "app") } },
                snackbarHost = snackbar,
                openPageRequest = openPageRequest,
                onOpenPageHandled = onOpenPageHandled,
            )
        }
    }
}
