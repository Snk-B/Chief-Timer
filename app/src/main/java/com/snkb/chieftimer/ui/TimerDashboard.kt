@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.snkb.chieftimer.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.AccountMeta
import com.snkb.chieftimer.core.ActiveBoostState
import com.snkb.chieftimer.core.Countdown
import com.snkb.chieftimer.core.EventSettings
import com.snkb.chieftimer.core.GameIds
import com.snkb.chieftimer.core.GoldPassLogic
import com.snkb.chieftimer.core.HelperRole
import com.snkb.chieftimer.core.JobCategory
import com.snkb.chieftimer.core.RowButton
import com.snkb.chieftimer.core.RowKind
import com.snkb.chieftimer.core.StrategyPlanner
import com.snkb.chieftimer.core.SyncLogEntry
import com.snkb.chieftimer.core.VillageExport
import com.snkb.chieftimer.core.WidgetModel
import com.snkb.chieftimer.core.formatTimestamp
import com.snkb.chieftimer.sync.ClipboardAutoSync
import com.snkb.chieftimer.sync.GoldPassStore
import com.snkb.chieftimer.sync.SyncRunner
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGold
import com.snkb.chieftimer.ui.theme.TavernGoldLight
import com.snkb.chieftimer.ui.theme.TavernGreenLight
import kotlinx.coroutines.launch

@Composable
fun TimerDashboard(
    model: WidgetModel,
    lastSync: SyncLogEntry?,
    activeBoostState: ActiveBoostState,
    eventSettings: EventSettings,
    accounts: List<AccountMeta>,
    selectedTag: String?,
    nowState: State<Long>,
    busy: Boolean,
    onSync: () -> Unit,
    onUpdateBoosts: ((ActiveBoostState) -> ActiveBoostState) -> Unit,
    onUpdateEvents: ((EventSettings) -> EventSettings) -> Unit,
    onSelectAccount: (String) -> Unit,
    onRenameAccount: (String, String) -> Unit,
    onDeleteAccount: (String) -> Unit,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
    export: VillageExport? = null,
    appState: com.snkb.chieftimer.core.AppState = com.snkb.chieftimer.core.AppState(),
    onPickTheme: (String) -> Unit = {},
) {
    var filter by rememberSaveable { mutableStateOf(TimerFilter.ALL) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val maxData = remember(com.snkb.chieftimer.data.MaxDataStore.version) {
        com.snkb.chieftimer.data.MaxDataStore.get(context)
    }
    val minuteNow by remember(nowState) { derivedStateOf { (nowState.value / 60L) * 60L } }
    val gridState = rememberLazyGridState()
    // Keep the timer list model steady while actively scrolling/flinging so scroll physics never stutter.
    val scrolling = gridState.isScrollInProgress
    var settledModel by remember { mutableStateOf(model) }
    LaunchedEffect(model, scrolling) {
        if (!scrolling) settledModel = model
    }
    val shownModel = if (scrolling) settledModel else model
    val timers = remember(shownModel, filter) { shownModel.timers(filter) }
    val cwlConflicts = rememberCwlConflicts(export, appState, minuteNow)
    val cwlConflictByKey = remember(cwlConflicts) { cwlConflicts.associateBy { it.jobKey } }
    val helperStatuses = remember(export, minuteNow) {
        StrategyPlanner.helperStatuses(export, minuteNow)
    }
    val hasRunningRegularBuilder = remember(shownModel) {
        shownModel.builderRows.any { it.kind == RowKind.RUNNING && !it.goblin }
    }
    val hasRunningRegularLab = remember(shownModel) {
        (listOf(shownModel.labRow) + shownModel.extraLabRows).any { it.kind == RowKind.RUNNING && !it.goblin }
    }
    val helperStuck = remember(export, helperStatuses, hasRunningRegularBuilder, hasRunningRegularLab) {
        if (export == null) false
        else {
            val builderStuck = JobCategory.BUILDER in export.helperOnFinishedItem &&
                hasRunningRegularBuilder &&
                helperStatuses.any { it.role == HelperRole.APPRENTICE }
            val labStuck = JobCategory.LAB in export.helperOnFinishedItem &&
                hasRunningRegularLab &&
                helperStatuses.any { it.role == HelperRole.LAB_ASSISTANT }
            builderStuck || labStuck
        }
    }
    var dismissGemBox by rememberSaveable(export?.timestamp) { mutableStateOf(false) }
    var dismissObsCap by rememberSaveable(export?.timestamp) { mutableStateOf(false) }
    var dismissHelperStuck by rememberSaveable(export?.timestamp) { mutableStateOf(false) }
    val showGemBoxAlert = shownModel.hasData && export?.collection?.hasGemBox == true && !dismissGemBox
    val showObsCapAlert = shownModel.hasData && export?.collection?.isObstacleSpawnBlocked == true && !dismissObsCap
    val showHelperStuckAlert = shownModel.hasData && helperStuck && !dismissHelperStuck
    val builderHall = remember(export) { export?.let { com.snkb.chieftimer.core.Bedtime.builderHall(it) } }
    val bobPlan = remember(export, maxData) { export?.let { com.snkb.chieftimer.core.BobPlanner.compute(maxData, it) } }
    val dashScope = rememberCoroutineScope()
    val dashView = androidx.compose.ui.platform.LocalView.current
    val dashContext = LocalContext.current
    val onlineVer = com.snkb.chieftimer.online.OnlinePrefsStore.version.intValue
    val cachedProfile = remember(onlineVer, shownModel.accountTag) {
        if (!com.snkb.chieftimer.online.OnlinePrefsStore.hasApiKey(dashContext)) null
        else com.snkb.chieftimer.online.ClanViews.profile(
            com.snkb.chieftimer.online.OnlinePrefsStore.load(dashContext).of(shownModel.accountTag),
        )
    }
    val cachedClan = remember(onlineVer, shownModel.accountTag) {
        if (!com.snkb.chieftimer.online.OnlinePrefsStore.hasApiKey(dashContext)) null
        else com.snkb.chieftimer.online.ClanViews.clan(
            com.snkb.chieftimer.online.OnlinePrefsStore.load(dashContext).of(shownModel.accountTag),
        )
    }
    val cachedLatestRaid = remember(onlineVer, shownModel.accountTag) {
        if (!com.snkb.chieftimer.online.OnlinePrefsStore.hasApiKey(dashContext)) null
        else com.snkb.chieftimer.online.ClanViews.raidSeasons(
            com.snkb.chieftimer.online.OnlinePrefsStore.load(dashContext).of(shownModel.accountTag),
        ).firstOrNull()
    }
    val cardPages = remember(builderHall, cachedClan) {
        buildList {
            add("home")
            if (builderHall != null) add("bb")
            if (cachedClan != null) add("capital")
        }
    }
    val cardPager = androidx.compose.foundation.pager.rememberPagerState(pageCount = { cardPages.size })
    var lastCardPage by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(cardPager.settledPage, cardPages) {
        val settled = cardPager.settledPage.coerceIn(0, (cardPages.size - 1).coerceAtLeast(0))
        if (settled != lastCardPage) {
            lastCardPage = settled
            Haptics.tap(dashView)
            when (cardPages.getOrNull(settled)) {
                "bb" -> filter = TimerFilter.BUILDER_BASE
                "home" -> if (filter == TimerFilter.BUILDER_BASE) filter = TimerFilter.ALL
            }
        }
    }
    var pendingJumpKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pendingJumpKey, timers, calendar) {
        val targetKey = pendingJumpKey ?: return@LaunchedEffect
        if (calendar) return@LaunchedEffect
        val idx = timers.indexOfFirst { (it.row.jobKey ?: "${it.category}_${it.row.name}") == targetKey }
        if (idx >= 0) {
            val headerOffset = gridState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.key == "upgrades_header" }?.index
                ?: 7
            runCatching { gridState.animateScrollToItem((headerOffset + 1 + idx).coerceAtLeast(0)) }
            pendingJumpKey = null
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(if (wide) 2 else 1),
        state = gridState,
        modifier = modifier.fillMaxSize().scrollBlur(rememberScrollBlur(gridState)),
        contentPadding = listPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (shownModel.hasData) {
            item(key = "village_command_banner", span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (cardPages.size == 1) {
                        TavernVillageCommandBanner(
                            model = shownModel,
                            nowState = nowState,
                            lastSync = lastSync,
                            lastDiff = appState.lastDiff,
                            busy = busy,
                            onSync = onSync,
                            onPickTheme = onPickTheme,
                            onJumpToTimer = { key ->
                                calendar = false
                                filter = TimerFilter.ALL
                                pendingJumpKey = key
                            },
                        )
                    } else {
                        androidx.compose.foundation.pager.HorizontalPager(
                            state = cardPager,
                            pageSpacing = 10.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) { pIdx ->
                            when (cardPages.getOrNull(pIdx)) {
                                "bb" -> if (export != null && builderHall != null) {
                                    BuilderBaseCommandCard(
                                        model = shownModel,
                                        export = export,
                                        builderHall = builderHall,
                                        maxData = maxData,
                                        profile = cachedProfile,
                                    )
                                }
                                "capital" -> if (cachedClan != null) {
                                    CapitalCommandCard(
                                        clan = cachedClan,
                                        latestRaid = cachedLatestRaid,
                                    )
                                }
                                else -> TavernVillageCommandBanner(
                                    model = shownModel,
                                    nowState = nowState,
                                    lastSync = lastSync,
                                    lastDiff = appState.lastDiff,
                                    busy = busy,
                                    onSync = onSync,
                                    onPickTheme = onPickTheme,
                                    onJumpToTimer = { key ->
                                        calendar = false
                                        filter = TimerFilter.ALL
                                        pendingJumpKey = key
                                    },
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            cardPages.indices.forEach { dot ->
                                val active = dot == cardPager.currentPage
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 3.dp)
                                        .size(if (active) 7.dp else 5.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(if (active) TavernGold else Color.White.copy(alpha = 0.35f))
                                        .clickable { dashScope.launch { cardPager.animateScrollToPage(dot) } },
                                )
                            }
                        }
                    }
                }
            }
        } else {
            item(key = "welcome_tavern", span = { GridItemSpan(maxLineSpan) }) {
                TavernWelcomeBanner(
                    lastSync = lastSync,
                    busy = busy,
                    onSync = onSync,
                    onShowHelp = { showHelp = true },
                )
            }
        }

        item(key = "gold_pass_banner", span = { GridItemSpan(maxLineSpan) }) {
            GoldPassBanner(selectedTag, minuteNow / 3600L * 3600L)
        }

        if (shownModel.hasData) {
            item(key = "stat_shields", span = { GridItemSpan(maxLineSpan) }) {
                TavernStatShieldsRow(shownModel, nowState)
            }

            if (selectedTag != null || (bobPlan != null && !bobPlan.unlocked)) {
                item(key = "quick_chips", span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (selectedTag != null) {
                            GoldPassQuickChip(tag = selectedTag, now = minuteNow / 3600L * 3600L)
                        }
                        if (bobPlan != null && !bobPlan.unlocked) {
                            BobQuickChip(plan = bobPlan)
                        }
                    }
                }
            }

            if (showGemBoxAlert || showObsCapAlert || showHelperStuckAlert) {
                item(key = "smart_alerts", span = { GridItemSpan(maxLineSpan) }) {
                    SmartVillageAlertsBanner(
                        showGemBox = showGemBoxAlert,
                        onDismissGemBox = { dismissGemBox = true },
                        showObsCap = showObsCapAlert,
                        homeObstacleCount = export?.collection?.homeObstacleCount ?: 0,
                        onDismissObsCap = { dismissObsCap = true },
                        showHelperStuck = showHelperStuckAlert,
                        onDismissHelperStuck = { dismissHelperStuck = true },
                    )
                }
            }

            if (export != null && export.helpers.any { it.level > 0 }) {
                item(key = "helper_cooldowns", span = { GridItemSpan(maxLineSpan) }) {
                    HelperCooldownRow(export, nowState)
                }
            }

            item(key = "timer_strategy", span = { GridItemSpan(maxLineSpan) }) {
                TimerStrategyCard(
                    model = shownModel,
                    export = export,
                    appState = appState,
                    now = minuteNow,
                    cwlConflicts = cwlConflicts,
                )
            }

            item(key = "upgrades_header", span = { GridItemSpan(maxLineSpan) }) {
                UpgradesHeader(
                    filter = filter,
                    onFilter = { filter = it },
                    calendar = calendar,
                    onCalendar = { calendar = it },
                )
            }

            if (calendar) {
                item(key = "calendar_timeline", span = { GridItemSpan(maxLineSpan) }) {
                    TimerCalendar(model = shownModel, export = export, now = minuteNow, filter = filter)
                }
            } else {
                if (timers.isEmpty()) {
                    item(key = "empty_filter", span = { GridItemSpan(maxLineSpan) }) {
                        TavernStoneCard {
                            Text(
                                stringResource(R.string.no_timers_in, stringResource(filter.labelRes)),
                                modifier = Modifier.padding(6.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                items(timers, key = { it.row.jobKey ?: "${it.category}_${it.row.name}" }) { timer ->
                    TavernTimerCard(
                        timer = timer,
                        nowState = nowState,
                        townHall = shownModel.townHall,
                        maxData = maxData,
                        cwlConflict = timer.row.jobKey?.let { cwlConflictByKey[it] },
                        builderHall = builderHall,
                    )
                }
            }
        }
    }

    if (showHelp) HelpDialog(onDismiss = { showHelp = false })
}

private fun com.snkb.chieftimer.core.WidgetRow.liveRemaining(now: Long): Long =
    if (kind == RowKind.RUNNING && finishAt != null) (finishAt - now).coerceAtLeast(0L) else remaining

private fun com.snkb.chieftimer.core.WidgetRow.liveProgress(liveRem: Long): Float {
    if (kind != RowKind.RUNNING || finishAt == null) return progress
    if (remaining <= 0L || progress >= 0.999f) return progress
    val estTotal = remaining.toFloat() / (1f - progress)
    if (estTotal <= 1f) return progress
    return (1f - (liveRem.toFloat() / estTotal)).coerceIn(progress, 0.999f)
}

@Composable
private fun TavernVillageCommandBanner(
    model: WidgetModel,
    nowState: State<Long>,
    lastSync: SyncLogEntry?,
    lastDiff: com.snkb.chieftimer.core.SyncDiff?,
    busy: Boolean,
    onSync: () -> Unit,
    onPickTheme: (String) -> Unit,
    onJumpToTimer: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val failed = lastSync?.ok == false
    var showDetails by rememberSaveable { mutableStateOf(false) }
    var pickTheme by rememberSaveable { mutableStateOf(false) }

    val pal = LocalChiefPalette.current
    val thBitmap = rememberTownHallIcon(model.townHall, 80.dp, minPx = 256, theme = model.townHallTheme)
    val canPick = model.townHallThemes.size > 1
    // A one-time bubble on the picture tells Town Hall 19 players they can change the theme.
    var hint by remember(canPick) { mutableStateOf(canPick && !ThemeHint.seen(context)) }
    fun closeHint() { hint = false; ThemeHint.markSeen(context) }
    LaunchedEffect(hint) { if (hint) { kotlinx.coroutines.delay(9_000); closeHint() } }
    val dayUnit = stringResource(R.string.time_day_short)

    TavernWoodBanner {
        // Top Row: 3D Town Hall Icon + Village Title & Total Work Left
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (thBitmap != null) {
                Box {
                    Image(
                        bitmap = thBitmap,
                        contentDescription = null,
                        filterQuality = FilterQuality.High,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .then(if (canPick) Modifier.clickable { closeHint(); pickTheme = true } else Modifier),
                    )
                    if (hint) {
                        androidx.compose.ui.window.Popup(
                            alignment = Alignment.TopStart,
                            offset = androidx.compose.ui.unit.IntOffset(0, with(density) { (-44).dp.roundToPx() }),
                            onDismissRequest = { closeHint() },
                        ) {
                            androidx.compose.material3.Surface(
                                onClick = { closeHint() },
                                shape = MaterialTheme.shapes.extraLarge,
                                color = MaterialTheme.colorScheme.inverseSurface,
                                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                                shadowElevation = 6.dp,
                            ) {
                                Text(
                                    stringResource(R.string.th_theme_bubble),
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                val titleText = buildString {
                    append(model.playerName)
                    model.townHall?.let {
                        append(" · ")
                        append(stringResource(R.string.town_hall, it))
                    }
                }
                ClashOutlinedText(
                    text = titleText,
                    fontSize = 19.sp,
                    color = Color.White,
                    strokeWidth = 5.5f,
                    maxLines = 1,
                )
                CommandWorkSummaryLeaf(
                    model = model,
                    nowState = nowState,
                    dayUnit = dayUnit,
                    color = pal.bannerSubText,
                )
                if (lastDiff != null && lastDiff.hasChanges) {
                    val parts = listOfNotNull(
                        lastDiff.started.takeIf { it > 0 }?.let { stringResource(R.string.diff_started, it) },
                        lastDiff.finished.takeIf { it > 0 }?.let { stringResource(R.string.diff_finished, it) },
                        lastDiff.levelsGained.takeIf { it > 0 }?.let { stringResource(R.string.diff_levels, it) },
                        lastDiff.wallsUpgraded.takeIf { it > 0 }?.let { stringResource(R.string.diff_walls, it) },
                    ).joinToString(" · ")
                    if (parts.isNotEmpty()) {
                        Text(
                            text = parts,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TavernGreenLight,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Optional Official Profile Strip (shown only when API key is configured & cached)
        val onlineVersion = com.snkb.chieftimer.online.OnlinePrefsStore.version.intValue
        val onlineProfile = remember(onlineVersion, model.accountTag) {
            if (!com.snkb.chieftimer.online.OnlinePrefsStore.hasApiKey(context)) null
            else com.snkb.chieftimer.online.ClanViews.profile(
                com.snkb.chieftimer.online.OnlinePrefsStore.load(context).of(model.accountTag),
            )
        }
        if (onlineProfile != null) {
            val clanBadge = rememberRemoteImage(onlineProfile.clan?.badgeUrls?.small, onlineProfile.clan?.badgeUrls?.medium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (clanBadge != null) {
                    Image(bitmap = clanBadge, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                val line = listOfNotNull(
                    onlineProfile.clan?.name?.takeIf { it.isNotBlank() },
                    onlineProfile.leagueTier?.name?.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (line.isNotBlank()) {
                    Text(
                        text = line,
                        style = MaterialTheme.typography.labelMedium,
                        color = pal.bannerSubText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (onlineProfile.expLevel > 0) {
                        Image(painter = painterResource(R.drawable.game_xp), contentDescription = null, modifier = Modifier.size(14.dp))
                        Text("${onlineProfile.expLevel}", style = MaterialTheme.typography.labelSmall, color = TavernGold)
                    }
                    Image(painter = painterResource(R.drawable.game_trophy), contentDescription = null, modifier = Modifier.size(14.dp))
                    Text("${onlineProfile.trophies}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    Image(painter = painterResource(R.drawable.game_war_star), contentDescription = null, modifier = Modifier.size(14.dp))
                    Text("${onlineProfile.warStars}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }
        }

        if (pickTheme && canPick) {
            TownHallThemePickerDialog(
                townHall = model.townHall,
                current = model.townHallTheme,
                themes = model.townHallThemes,
                onPick = onPickTheme,
                onDismiss = { pickTheme = false },
            )
        }

        // Middle Metallic Ribbon: Next Finish
        model.nextRunningTimer()?.let { next ->
            val ribbonShape = RoundedCornerShape(9.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ribbonShape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(pal.ribbonEdge, pal.ribbonCenter, pal.ribbonEdge),
                        ),
                    )
                    .border(1.dp, TavernGold.copy(alpha = 0.78f), ribbonShape)
                    .clickable { onJumpToTimer(next.row.jobKey ?: "${next.category}_${next.row.name}") }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                CommandNextFinishLeaf(
                    row = next.row,
                    nowState = nowState,
                    dayUnit = dayUnit,
                    color = pal.ribbonText,
                )
            }
        }

        // Bottom Row: Beveled Stone "Detalhes" + Compact 3D Green Sync Icon (spins only while syncing)
        if (!failed && lastSync != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Clash3DButton(
                    onClick = { showDetails = !showDetails },
                    style = ClashButtonStyle.STONE,
                    minHeight = 46.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    AnimatedContent(
                        targetState = showDetails,
                        transitionSpec = {
                            (slideInVertically(tween(200)) { h -> if (targetState) h / 2 else -h / 2 } + fadeIn(tween(200))) togetherWith
                                (slideOutVertically(tween(160)) { h -> if (targetState) -h / 2 else h / 2 } + fadeOut(tween(150)))
                        },
                        label = "detailsBtnText",
                    ) { open ->
                        ClashOutlinedText(
                            text = stringResource(if (open) R.string.hide_details else R.string.sync_details),
                            fontSize = 13.5.sp,
                            color = Color.White,
                            strokeWidth = 4.2f,
                        )
                    }
                }
                Clash3DButton(
                    onClick = { if (!busy) onSync() },
                    enabled = true,
                    style = ClashButtonStyle.GREEN,
                    minHeight = 46.dp,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.width(50.dp),
                ) {
                    SyncSpinIcon(
                        busy = busy,
                        size = 21.dp,
                        contentDescription = stringResource(R.string.sync_from_clipboard),
                    )
                }
            }
        } else {
            Clash3DButton(
                onClick = { if (!busy) onSync() },
                enabled = true,
                style = ClashButtonStyle.GREEN,
                minHeight = 46.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SyncSpinIcon(busy = busy, size = 18.dp)
                Spacer(Modifier.width(6.dp))
                ClashOutlinedText(
                    text = stringResource(
                        if (busy) R.string.syncing else if (failed) R.string.sync_retry else R.string.sync_from_clipboard,
                    ),
                    fontSize = 14.sp,
                    color = Color.White,
                    strokeWidth = 4.5f,
                    maxLines = 2,
                )
            }
        }

        // Sync error or smoothly animated sync log details
        AnimatedVisibility(
            visible = failed,
            enter = expandVertically(animationSpec = spring(dampingRatio = 0.78f, stiffness = 400f)) + fadeIn(tween(220)),
            exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(tween(160)),
        ) {
            Box(
                Modifier
                    .padding(top = 2.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xAA4D1010))
                    .border(1.dp, Color(0xFFFF7A7A), RoundedCornerShape(8.dp))
                    .padding(10.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ClashOutlinedText(
                        text = stringResource(R.string.sync_failed),
                        fontSize = 13.sp,
                        color = Color(0xFFFFB4B4),
                        strokeWidth = 3.8f,
                    )
                    lastSync?.let {
                        SelectionContainer {
                            Text(SyncRunner.plainText(it.message), style = MaterialTheme.typography.bodySmall, color = Color.White)
                        }
                    }
                    Text(stringResource(R.string.sync_retry_hint), style = MaterialTheme.typography.bodySmall, color = Color(0xFFFFE2E2))
                }
            }
        }

        AnimatedVisibility(
            visible = !failed && lastSync != null && showDetails,
            enter = expandVertically(animationSpec = spring(dampingRatio = 0.78f, stiffness = 400f)) + fadeIn(tween(230)),
            exit = shrinkVertically(animationSpec = tween(210)) + fadeOut(tween(160)),
        ) {
            if (lastSync != null) {
                Box(
                    Modifier
                        .padding(top = 2.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(pal.barTrackBg.copy(alpha = 0.72f))
                        .border(1.dp, pal.accent.copy(alpha = 0.42f), RoundedCornerShape(8.dp))
                        .padding(10.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "${stringResource(R.string.sync_last)}: ${formatTimestamp(lastSync.at)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TavernGoldLight,
                        )
                        SelectionContainer {
                            Text(SyncRunner.plainText(lastSync.message), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Text(stringResource(R.string.sync_copy_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncSpinIcon(
    busy: Boolean,
    size: Dp = 20.dp,
    contentDescription: String? = null,
) {
    if (!busy) {
        Icon(
            painter = painterResource(R.drawable.ic_sync),
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(size),
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "syncSpin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 750, easing = LinearEasing)),
        label = "syncAngle",
    )
    Icon(
        painter = painterResource(R.drawable.ic_sync),
        contentDescription = contentDescription,
        tint = Color.White,
        modifier = Modifier.size(size).graphicsLayer { rotationZ = angle },
    )
}

@Composable
private fun TavernWelcomeBanner(
    lastSync: SyncLogEntry?,
    busy: Boolean,
    onSync: () -> Unit,
    onShowHelp: () -> Unit,
) {
    val failed = lastSync?.ok == false
    TavernWoodBanner {
        ClashOutlinedText(
            text = stringResource(R.string.welcome_title),
            fontSize = 21.sp,
            color = TavernGoldLight,
            strokeWidth = 5.5f,
        )
        Text(stringResource(R.string.welcome_sub), style = MaterialTheme.typography.bodyMedium, color = Color.White)
        Text(stringResource(R.string.welcome_step1), style = MaterialTheme.typography.bodyMedium, color = Color(0xFFFFF0D4))
        Text(stringResource(R.string.welcome_step2), style = MaterialTheme.typography.bodyMedium, color = Color(0xFFFFF0D4))
        Text(stringResource(R.string.welcome_step3), style = MaterialTheme.typography.bodyMedium, color = Color(0xFFFFF0D4))
        Text(stringResource(R.string.welcome_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (lastSync != null && lastSync.ok == false) {
            Text(SyncRunner.plainText(lastSync.message), style = MaterialTheme.typography.bodySmall, color = Color(0xFFFFB4B4))
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Clash3DButton(
                onClick = onSync,
                enabled = !busy,
                style = ClashButtonStyle.GREEN,
                modifier = Modifier.weight(1f),
            ) {
                ClashOutlinedText(
                    text = stringResource(if (busy) R.string.syncing else R.string.sync_from_clipboard),
                    fontSize = 14.sp,
                    color = Color.White,
                    strokeWidth = 4.5f,
                )
            }
            Clash3DButton(
                onClick = onShowHelp,
                style = ClashButtonStyle.STONE,
            ) {
                ClashOutlinedText(
                    text = stringResource(R.string.help_link),
                    fontSize = 13.sp,
                    color = Color.White,
                    strokeWidth = 4f,
                )
            }
        }
    }
}

@Composable
private fun CommandWorkSummaryLeaf(
    model: WidgetModel,
    nowState: State<Long>,
    dayUnit: String,
    color: Color,
) {
    val context = LocalContext.current
    val goblinText = stringResource(R.string.goblin_working)
    val runningBuilders = remember(model) { model.builderRows.filter { it.kind == RowKind.RUNNING } }
    val runningLabs = remember(model) { (listOf(model.labRow) + model.extraLabRows).filter { it.kind == RowKind.RUNNING } }
    val workSummary by remember(model, nowState, dayUnit, goblinText) {
        derivedStateOf {
            val now = nowState.value
            val builderTotal = runningBuilders.sumOf { it.liveRemaining(now) }
            val labTotal = runningLabs.sumOf { it.liveRemaining(now) }
            listOfNotNull(
                builderTotal.takeIf { it > 0 }?.let { context.getString(R.string.total_builder_time, Countdown.text(it, dayUnit)) },
                labTotal.takeIf { it > 0 }?.let { context.getString(R.string.total_lab_time, Countdown.text(it, dayUnit)) },
                if (model.goblinWorking) goblinText else null,
            ).joinToString(" · ")
        }
    }
    if (workSummary.isNotEmpty()) {
        ClashOutlinedText(
            text = workSummary,
            fontSize = 12.sp,
            color = color,
            strokeWidth = 3.6f,
            maxLines = 2,
        )
    }
}

@Composable
private fun CommandNextFinishLeaf(
    row: com.snkb.chieftimer.core.WidgetRow,
    nowState: State<Long>,
    dayUnit: String,
    color: Color,
) {
    val context = LocalContext.current
    val nextText by remember(row, nowState, dayUnit) {
        derivedStateOf {
            context.getString(
                R.string.next_finish,
                row.name,
                Countdown.text(row.liveRemaining(nowState.value), dayUnit),
            )
        }
    }
    ClashOutlinedText(
        text = nextText,
        fontSize = 13.sp,
        color = color,
        strokeWidth = 4f,
        maxLines = 1,
    )
}

@Composable
private fun TavernStatShieldsRow(model: WidgetModel, nowState: State<Long>) {
    val dayUnit = stringResource(R.string.time_day_short)
    val freeNowText = stringResource(R.string.stat_free_now)

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TavernStatShield(
            crestRes = R.drawable.ic_tavern_crest_hammer,
            label = "${stringResource(R.string.stat_builders)}:",
            value = "${model.buildersBusy}/${model.buildersTotal}",
            modifier = Modifier.weight(1f),
        )
        NextFreeBuilderShield(
            model = model,
            nowState = nowState,
            dayUnit = dayUnit,
            freeNowText = freeNowText,
            modifier = Modifier.weight(1f),
        )
        NextLabShield(
            model = model,
            nowState = nowState,
            dayUnit = dayUnit,
            freeNowText = freeNowText,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun NextFreeBuilderShield(
    model: WidgetModel,
    nowState: State<Long>,
    dayUnit: String,
    freeNowText: String,
    modifier: Modifier = Modifier,
) {
    val runningRegular = remember(model) { model.builderRows.filter { it.kind == RowKind.RUNNING && !it.goblin } }
    val nextFree by remember(model, nowState, dayUnit, freeNowText) {
        derivedStateOf {
            if (model.buildersBusy < model.buildersTotal) {
                freeNowText
            } else {
                val now = nowState.value
                runningRegular.minOfOrNull { it.liveRemaining(now) }?.let { Countdown.text(it, dayUnit) } ?: "—"
            }
        }
    }
    TavernStatShield(
        crestRes = R.drawable.ic_tavern_crest_clock,
        label = "${stringResource(R.string.stat_next_free)}:",
        value = nextFree,
        modifier = modifier,
    )
}

@Composable
private fun NextLabShield(
    model: WidgetModel,
    nowState: State<Long>,
    dayUnit: String,
    freeNowText: String,
    modifier: Modifier = Modifier,
) {
    val labRunning = remember(model) { (listOf(model.labRow) + model.extraLabRows).filter { it.kind == RowKind.RUNNING } }
    val nextLab by remember(model, nowState, dayUnit, freeNowText) {
        derivedStateOf {
            if (labRunning.isEmpty()) {
                freeNowText
            } else {
                val now = nowState.value
                Countdown.text(labRunning.minOf { it.liveRemaining(now) }, dayUnit)
            }
        }
    }
    TavernStatShield(
        crestRes = R.drawable.ic_tavern_crest_elixir,
        label = "${stringResource(R.string.stat_next_lab)}:",
        value = nextLab,
        modifier = modifier,
    )
}

@Composable
private fun TavernTimerCard(
    timer: DashboardTimer,
    nowState: State<Long>,
    townHall: Int?,
    maxData: com.snkb.chieftimer.core.MaxData,
    cwlConflict: com.snkb.chieftimer.core.CwlConflict? = null,
    builderHall: Int? = null,
) {
    val pal = LocalChiefPalette.current
    val row = timer.row
    val isBb = timer.category == TimerFilter.BUILDER_BASE
    val capHall = if (isBb) builderHall else townHall

    val icon = rememberFirstGameIcon(row.iconIds, row.iconLevel, 52.dp)
    val goblinBmp = rememberNamedGameIcon("goblin", 18.dp, enabled = row.goblin)
    // Highest level this item can reach at the current Town Hall or Builder Hall (skip for idle Lab/Star Lab rows).
    val maxLevel = remember(row.iconIds, row.iconLevel, row.kind, capHall, maxData) {
        val level = row.iconLevel
        val th = capHall
        if (level == null || th == null || row.kind == RowKind.IDLE) null
        else row.iconIds.firstNotNullOfOrNull { maxData.items[it] }
            ?.let { item -> item.steps.indexOfLast { it.townHall <= th } + 1 }
            ?.takeIf { it > 0 }
    }
    val finishDateText = remember(row.finishAt) { row.finishAt?.let { formatTimestamp(it) } }

    val categoryLabel = when (timer.category) {
        TimerFilter.BUILDER_BASE -> stringResource(R.string.filter_bb)
        TimerFilter.BUILDERS -> stringResource(if (row.goblin) R.string.cat_goblin_builder else R.string.cat_home_builder)
        TimerFilter.LAB -> stringResource(R.string.cat_lab)
        TimerFilter.PETS -> stringResource(R.string.cat_pets)
        else -> stringResource(timer.category.labelRes)
    }

    val barTone = when (timer.category) {
        TimerFilter.LAB -> TavernBarTone.ELIXIR
        TimerFilter.PETS -> TavernBarTone.GOLD
        else -> TavernBarTone.GREEN
    }

    TavernStoneCard(contentPadding = PaddingValues(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Left: Beveled Golden Square Frame with 3D Building/Troop/Pet Icon
            TavernIconFrame(size = 62.dp) {
                if (icon != null) {
                    Image(
                        bitmap = icon,
                        contentDescription = null,
                        modifier = Modifier.size(50.dp),
                    )
                } else {
                    ClashOutlinedText(
                        text = row.initials,
                        fontSize = 18.sp,
                        color = TavernGoldLight,
                    )
                }
            }

            // Right: Category, Title + Countdown, Wavy Tube Progress Bar, % & Completion Time
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                // Category label (+ Goblin icon if goblin builder)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = categoryLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (row.goblin) TavernGreenLight else TavernGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (goblinBmp != null) {
                        Image(bitmap = goblinBmp, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }

                // Upgrade Name -> Level (left) + Bold Countdown (right, isolated 1s leaf)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ClashOutlinedText(
                        text = row.label.replace(" → ", " ➛ "),
                        fontSize = 16.sp,
                        color = Color.White,
                        strokeWidth = 4.6f,
                        maxLines = 1,
                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                    )
                    LiveCardCountdownText(row, nowState)
                }

                if (maxLevel != null && row.iconLevel != null) {
                    Text(
                        text = stringResource(
                            when {
                                isBb -> if (row.iconLevel >= maxLevel) R.string.timer_reaches_max_bb else R.string.timer_max_level_bb
                                row.iconLevel >= maxLevel -> R.string.timer_reaches_max
                                else -> R.string.timer_max_level
                            },
                            row.iconLevel,
                            maxLevel,
                            capHall ?: 0,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Glossy Recessed Wavy Tube Bar + % complete (isolated 1s leaf)
                if (row.kind != RowKind.IDLE) {
                    LiveCardProgressBlock(
                        row = row,
                        nowState = nowState,
                        barTone = barTone,
                        finishDateText = finishDateText,
                    )
                }

                if (row.kind != RowKind.RUNNING) {
                    Text(
                        stringResource(if (row.kind == RowKind.COMPLETED) R.string.row_completed_hint else R.string.row_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Assigned Helper Badge + CWL Overlap Warning aligned cleanly at bottom-end
        if (row.kind == RowKind.RUNNING) {
            val helper = when (row.button) {
                RowButton.APPRENTICE -> stringResource(R.string.apprentice_assigned)
                RowButton.LAB_ASSISTANT -> stringResource(R.string.assistant_assigned)
                else -> null
            }
            if (helper != null || cwlConflict != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                ) {
                    if (cwlConflict != null) {
                        val badgeShape = RoundedCornerShape(9.dp)
                        val dayUnit = stringResource(R.string.time_day_short)
                        val msg = if (cwlConflict.cwlActiveNow) {
                            stringResource(R.string.cwl_badge_active, Countdown.text(cwlConflict.overlapSec, dayUnit))
                        } else {
                            stringResource(R.string.cwl_badge_overlap, Countdown.text(cwlConflict.overlapSec, dayUnit))
                        }
                        Box(
                            modifier = Modifier
                                .clip(badgeShape)
                                .background(Color(0x55C87D12))
                                .border(1.dp, TavernGold, badgeShape)
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = TavernGoldLight,
                                maxLines = 1,
                            )
                        }
                    }
                    if (helper != null) {
                        val badgeShape = RoundedCornerShape(9.dp)
                        Box(
                            modifier = Modifier
                                .clip(badgeShape)
                                .background(Brush.horizontalGradient(listOf(pal.ribbonEdge, pal.ribbonCenter)))
                                .border(1.dp, TavernGold.copy(alpha = 0.72f), badgeShape)
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = helper,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = TavernGoldLight,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveCardCountdownText(row: com.snkb.chieftimer.core.WidgetRow, nowState: State<Long>) {
    val text = if (row.kind == RowKind.RUNNING) {
        Countdown.text(row.liveRemaining(nowState.value), stringResource(R.string.time_day_short))
    } else {
        row.staticStatus
    }
    ClashOutlinedText(
        text = text,
        fontSize = 17.sp,
        color = Color.White,
        strokeWidth = 5f,
        maxLines = 1,
        tabularNums = true,
    )
}

internal fun quantizeProgress(raw: Float): Float =
    if (raw >= 0.9995f) 1f else (raw.coerceIn(0f, 1f) * 500f).toInt() / 500f

@Composable
private fun LiveCardProgressBlock(
    row: com.snkb.chieftimer.core.WidgetRow,
    nowState: State<Long>,
    barTone: TavernBarTone,
    finishDateText: String?,
) {
    val pal = LocalChiefPalette.current
    val quantizedProgress by remember(row, nowState) {
        derivedStateOf {
            val raw = if (row.kind == RowKind.RUNNING) {
                row.liveProgress(row.liveRemaining(nowState.value))
            } else {
                row.progress
            }
            quantizeProgress(raw)
        }
    }
    TavernWavyTubeBar(
        progress = quantizedProgress,
        tone = barTone,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        LivePercentLeaf(row = row, nowState = nowState)
        if (row.kind == RowKind.RUNNING && row.finishAt != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(pal.barTrackBg)
                    .border(1.dp, pal.barTrackRim, RoundedCornerShape(10.dp))
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Text(
                    text = stringResource(R.string.finishes_at, finishDateText ?: ""),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun LivePercentLeaf(
    row: com.snkb.chieftimer.core.WidgetRow,
    nowState: State<Long>,
) {
    val pctInt by remember(row, nowState) {
        derivedStateOf {
            val raw = if (row.kind == RowKind.RUNNING) {
                row.liveProgress(row.liveRemaining(nowState.value))
            } else {
                row.progress
            }
            (raw.coerceIn(0f, 1f) * 100f).toInt()
        }
    }
    Text(
        text = stringResource(R.string.percent_complete, pctInt),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
    )
}

/** A dismissible nudge on Day 4 / Day 8 when a Gold Pass player may have unlocked a bigger builder boost. */
@Composable
private fun GoldPassBanner(tag: String?, now: Long) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by rememberSaveable { mutableStateOf(false) }
    val month = GoldPassLogic.monthKey(now)
    val day = GoldPassLogic.dayOfSeason(now)
    val answer = remember(tag, GoldPassStore.version) { GoldPassStore.answer(context, tag) }
    val dismissed = remember(tag, month, GoldPassStore.version) {
        GoldPassStore.dismissedTarget(context, tag, month)
    }
    val target = if (answer.month == month) {
        GoldPassLogic.bannerTarget(day, answer.gold, answer.builder)?.takeIf { it > dismissed }
    } else null
    if (target == null) return

    TavernStoneCard(highlighted = true) {
        Text(
            stringResource(R.string.gold_pass_banner, day, target),
            style = MaterialTheme.typography.bodyMedium,
            color = TavernGoldLight,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Clash3DButton(onClick = { open = true }, style = ClashButtonStyle.GOLD, minHeight = 42.dp) {
                ClashOutlinedText(stringResource(R.string.gold_pass_banner_update), fontSize = 13.5.sp)
            }
            TextButton(onClick = { GoldPassStore.dismissBanner(context, tag, month, target) }) {
                Text(stringResource(R.string.gold_pass_banner_dismiss), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (open) {
        GoldPassDialog(
            initial = answer,
            laterLabel = stringResource(android.R.string.cancel),
            onSave = { gold, b, r, re ->
                GoldPassStore.save(context, tag, month, gold, b, r, re)
                open = false
                scope.launch { SyncRunner.refreshWidgets(context.applicationContext, "settings") }
            },
            onLater = { open = false },
        )
    }
}

@Composable
private fun GoldPassQuickChip(tag: String, now: Long) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pal = LocalChiefPalette.current
    var open by rememberSaveable { mutableStateOf(false) }
    val month = GoldPassLogic.monthKey(now)
    val answer = remember(tag, GoldPassStore.version) { GoldPassStore.answer(context, tag) }
    val labelText = if (answer.gold) {
        if (answer.builder > 0) "${stringResource(R.string.gold_pass_title_short)} -${answer.builder}%"
        else stringResource(R.string.gold_pass_title_short)
    } else {
        stringResource(R.string.gold_pass_chip_f2p)
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(pal.barTrackBg)
            .border(1.dp, if (answer.gold) TavernGold.copy(alpha = 0.72f) else pal.barTrackRim, RoundedCornerShape(16.dp))
            .clickable { open = true }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = if (answer.gold) "★" else "◇",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (answer.gold) TavernGoldLight else Color(0xFFB0BEC5),
        )
        Text(
            text = labelText,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (answer.gold) TavernGoldLight else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
    if (open) {
        GoldPassDialog(
            initial = answer,
            laterLabel = stringResource(android.R.string.cancel),
            onSave = { gold, b, r, re ->
                GoldPassStore.save(context, tag, month, gold, b, r, re)
                open = false
                scope.launch { SyncRunner.refreshWidgets(context.applicationContext, "app") }
            },
            onLater = { open = false },
        )
    }
}

@Composable
private fun SmartVillageAlertsBanner(
    showGemBox: Boolean,
    onDismissGemBox: () -> Unit,
    showObsCap: Boolean,
    homeObstacleCount: Int,
    onDismissObsCap: () -> Unit,
    showHelperStuck: Boolean,
    onDismissHelperStuck: () -> Unit,
) {
    val gemBoxBmp = rememberGameIcon(if (showGemBox) GameIds.OBSTACLE_GEM_BOX else null, null, 20.dp)
    TavernStoneCard(highlighted = true, contentPadding = PaddingValues(10.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (showGemBox) {
                SmartAlertPill(
                    text = stringResource(R.string.alert_gem_box),
                    accent = TavernGreenLight,
                    bg = Color(0x331E7A38),
                    icon = {
                        if (gemBoxBmp != null) {
                            Image(
                                bitmap = gemBoxBmp,
                                contentDescription = null,
                                filterQuality = FilterQuality.High,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Image(
                                painter = painterResource(R.drawable.road_gem),
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    },
                    onDismiss = onDismissGemBox,
                )
            }
            if (showObsCap) {
                SmartAlertPill(
                    text = stringResource(R.string.alert_obstacles_cap, homeObstacleCount),
                    accent = TavernGoldLight,
                    bg = Color(0x44C87D12),
                    icon = { Text("⚠", fontSize = 13.sp, color = TavernGoldLight) },
                    onDismiss = onDismissObsCap,
                )
            }
            if (showHelperStuck) {
                SmartAlertPill(
                    text = stringResource(R.string.alert_helper_stuck),
                    accent = TavernGoldLight,
                    bg = Color(0x44C87D12),
                    icon = { Text("⚠", fontSize = 13.sp, color = TavernGoldLight) },
                    onDismiss = onDismissHelperStuck,
                )
            }
        }
    }
}

@Composable
private fun SmartAlertPill(
    text: String,
    accent: Color,
    bg: Color,
    icon: @Composable () -> Unit,
    onDismiss: () -> Unit,
) {
    val shape = RoundedCornerShape(9.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .border(1.dp, accent.copy(alpha = 0.72f), shape)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        icon()
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = accent,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "✕",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** Pick which Town Hall 19 theme this account uses (the export lists owned themes but not the equipped one). */
@Composable
private fun TownHallThemePickerDialog(
    townHall: Int?,
    current: String?,
    themes: List<String>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.th_theme_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.th_theme_hint), style = MaterialTheme.typography.bodyMedium)
                themes.forEach { theme ->
                    val picture = rememberTownHallIcon(townHall, 48.dp, minPx = 160, theme = theme)
                    val label = when (theme) {
                        "archer" -> R.string.th_theme_archer
                        "barbarian" -> R.string.th_theme_barbarian
                        else -> R.string.th_theme_wizard
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .clickable {
                                onPick(theme)
                                onDismiss()
                            }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (picture != null) {
                            Image(
                                bitmap = picture,
                                contentDescription = null,
                                filterQuality = FilterQuality.High,
                                modifier = Modifier.size(48.dp),
                            )
                        }
                        Text(
                            stringResource(label),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        androidx.compose.material3.RadioButton(selected = theme == current, onClick = null)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}

/** Remembers that the "tap to change theme" bubble was shown, so it appears once. */
private object ThemeHint {
    private const val PREFS = "th_theme_hint"
    fun seen(c: android.content.Context): Boolean =
        runCatching { c.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getBoolean("seen", false) }
            .getOrDefault(false)
    fun markSeen(c: android.content.Context) {
        runCatching { c.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit().putBoolean("seen", true).apply() }
    }
}
