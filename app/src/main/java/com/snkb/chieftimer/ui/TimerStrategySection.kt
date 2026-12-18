package com.snkb.chieftimer.ui

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.AlchemistPlan
import com.snkb.chieftimer.core.AppState
import com.snkb.chieftimer.core.BookCandidate
import com.snkb.chieftimer.core.BookKind
import com.snkb.chieftimer.core.Countdown
import com.snkb.chieftimer.core.CwlConflict
import com.snkb.chieftimer.core.GameEvents
import com.snkb.chieftimer.core.GameIds
import com.snkb.chieftimer.core.HelperRole
import com.snkb.chieftimer.core.HelperStatus
import com.snkb.chieftimer.core.OreLeague
import com.snkb.chieftimer.core.PotionSlotType
import com.snkb.chieftimer.core.RoadToMaxCalc
import com.snkb.chieftimer.core.RowKind
import com.snkb.chieftimer.core.StrategyPlanner
import com.snkb.chieftimer.core.TimerEngine
import com.snkb.chieftimer.core.VillageExport
import com.snkb.chieftimer.core.WidgetModel
import com.snkb.chieftimer.core.formatTimestamp
import com.snkb.chieftimer.data.MaxDataStore
import com.snkb.chieftimer.data.Names
import com.snkb.chieftimer.notify.Notifier
import com.snkb.chieftimer.sync.SleepStore
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGold
import com.snkb.chieftimer.ui.theme.TavernGoldLight
import com.snkb.chieftimer.ui.theme.TavernGreenLight
import com.snkb.chieftimer.update.ClashKingDatesStore
import com.snkb.chieftimer.update.EventsStore
import java.text.NumberFormat

/** Compact status grid for the village's Helpers (Apprentice Builder, Lab Assistant, Alchemist, Prospector) with live recharge timer. */
@Composable
internal fun HelperCooldownRow(export: VillageExport?, nowState: State<Long>) {
    val pal = LocalChiefPalette.current
    val dayUnit = stringResource(R.string.time_day_short)
    // Snapshot the unlocked helper list once per export so icons and grid containers never recompose on 1s ticks.
    val statuses = remember(export) { StrategyPlanner.helperStatuses(export, 0L) }
    if (statuses.isEmpty()) return

    var selectedHelper by remember { mutableStateOf<HelperStatus?>(null) }

    val rows = remember(statuses) {
        if (statuses.size > 3) statuses.chunked(2) else listOf(statuses)
    }

    TavernStoneCard(contentPadding = PaddingValues(12.dp)) {
        ClashOutlinedText(
            text = stringResource(R.string.helpers_status_title),
            fontSize = 14.sp,
            color = pal.accentLight,
            strokeWidth = 3.8f,
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    rowItems.forEach { h ->
                        HelperStatusCell(
                            h = h,
                            nowState = nowState,
                            dayUnit = dayUnit,
                            trackBg = pal.barTrackBg,
                            trackRim = pal.barTrackRim,
                            onClick = { selectedHelper = h },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rows.size > 1 && rowItems.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }

    selectedHelper?.let { h ->
        HelperDetailSheet(
            helper = h,
            nowState = nowState,
            dayUnit = dayUnit,
            onDismiss = { selectedHelper = null },
        )
    }
}

private fun helperAssetPath(role: HelperRole): String = when (role) {
    HelperRole.APPRENTICE -> "helpers/apprentice.webp"
    HelperRole.LAB_ASSISTANT -> "helpers/lab_assistant.webp"
    HelperRole.ALCHEMIST -> "helpers/alchemist.webp"
    HelperRole.PROSPECTOR -> "helpers/prospector.webp"
}

@Composable
private fun rememberHelperPortrait(role: HelperRole): ImageBitmap? {
    val context = LocalContext.current
    return remember(role) {
        runCatching {
            context.assets.open(helperAssetPath(role)).use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
        }.getOrNull()
    }
}

@Composable
private fun HelperStatusCell(
    h: HelperStatus,
    nowState: State<Long>,
    dayUnit: String,
    trackBg: Color,
    trackRim: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val portrait = rememberHelperPortrait(h.role) ?: rememberGameIcon(h.dataId, null, 24.dp)
    val isReady by remember(nowState, h.readyAt) {
        derivedStateOf { h.readyAt <= 0L || nowState.value >= h.readyAt }
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(trackBg)
            .border(1.dp, if (isReady) TavernGreenLight.copy(alpha = 0.7f) else trackRim, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        ) {
            if (portrait != null) {
                Image(portrait, contentDescription = null, filterQuality = FilterQuality.High, modifier = Modifier.size(20.dp))
            }
            Text(
                text = stringResource(helperRoleShortRes(h.role)),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        Text(
            text = stringResource(R.string.helper_level_n, h.level),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
        HelperCooldownLeafText(
            readyAt = h.readyAt,
            nowState = nowState,
            dayUnit = dayUnit,
        )
    }
}

@Composable
private fun HelperCooldownLeafText(
    readyAt: Long,
    nowState: State<Long>,
    dayUnit: String,
) {
    val readyText = stringResource(R.string.helper_ready_now)
    val context = LocalContext.current
    val statusState by remember(readyAt, nowState, dayUnit, readyText) {
        derivedStateOf {
            val rem = (readyAt - nowState.value).coerceAtLeast(0L)
            if (rem <= 0L) true to readyText
            else false to context.getString(R.string.helper_ready_in, Countdown.text(rem, dayUnit))
        }
    }
    Text(
        text = statusState.second,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.5.sp),
        color = if (statusState.first) TavernGreenLight else TavernGoldLight,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
    )
}

private fun helperRoleShortRes(role: HelperRole): Int = when (role) {
    HelperRole.APPRENTICE -> R.string.helper_apprentice_short
    HelperRole.LAB_ASSISTANT -> R.string.helper_lab_short
    HelperRole.ALCHEMIST -> R.string.helper_alchemist_short
    HelperRole.PROSPECTOR -> R.string.helper_prospector_short
}

private fun helperRoleFullRes(role: HelperRole): Int = when (role) {
    HelperRole.APPRENTICE -> R.string.helper_apprentice
    HelperRole.LAB_ASSISTANT -> R.string.helper_lab_assistant
    HelperRole.ALCHEMIST -> R.string.helper_alchemist
    HelperRole.PROSPECTOR -> R.string.helper_prospector
}

private fun helperDescRes(role: HelperRole): Int = when (role) {
    HelperRole.APPRENTICE -> R.string.helper_desc_apprentice
    HelperRole.LAB_ASSISTANT -> R.string.helper_desc_lab_assistant
    HelperRole.ALCHEMIST -> R.string.helper_desc_alchemist
    HelperRole.PROSPECTOR -> R.string.helper_desc_prospector
}

private fun openHelperChannelSettings(context: Context, role: HelperRole) {
    val channelId = when (role) {
        HelperRole.APPRENTICE -> Notifier.CHANNEL_HELPER_APPRENTICE
        HelperRole.LAB_ASSISTANT -> Notifier.CHANNEL_HELPER_LAB
        else -> return
    }
    Notifier.ensureChannel(context)
    val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HelperDetailSheet(
    helper: HelperStatus,
    nowState: State<Long>,
    dayUnit: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val pal = LocalChiefPalette.current
    val portrait = rememberHelperPortrait(helper.role) ?: rememberGameIcon(helper.dataId, null, 72.dp)
    val rem = (helper.readyAt - nowState.value).coerceAtLeast(0L)
    val isReady = rem <= 0L
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = pal.cardMid,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (portrait != null) {
                Image(
                    bitmap = portrait,
                    contentDescription = null,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier.size(72.dp),
                )
            }
            Text(
                text = stringResource(helperRoleFullRes(helper.role)),
                style = MaterialTheme.typography.headlineSmall,
                color = pal.accentLight,
            )
            Text(
                text = stringResource(R.string.helper_level_n, helper.level),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(helperDescRes(helper.role)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = if (isReady) {
                    stringResource(R.string.helper_ready_now)
                } else {
                    "${stringResource(R.string.helper_ready_in, Countdown.text(rem, dayUnit))} · ${formatTimestamp(helper.readyAt)}"
                },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (isReady) TavernGreenLight else TavernGoldLight,
                textAlign = TextAlign.Center,
            )
            if (helper.role == HelperRole.APPRENTICE || helper.role == HelperRole.LAB_ASSISTANT) {
                OutlinedButton(
                    onClick = { openHelperChannelSettings(context, helper.role) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.helper_channel_settings))
                }
            }
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_close))
            }
        }
    }
}

/**
 * Collapsible 3D strategy workbench on the Timers page:
 * - Builder release timeline & collision detector + ideal upgrade duration hint
 * - 10x Potion simulator (+1..+3 potions) & Book value ranking
 * - Clan War League (CWL) conflict checker for Heroes and Offense buildings
 */
@Composable
internal fun TimerStrategyCard(
    model: WidgetModel,
    export: VillageExport?,
    appState: AppState,
    now: Long,
    cwlConflicts: List<CwlConflict>,
) {
    val context = LocalContext.current
    val pal = LocalChiefPalette.current
    val dayUnit = stringResource(R.string.time_day_short)
    val nowMinute = now / 60L
    val names = remember { Names.get(context) }

    val builderAnalysis = remember(model, nowMinute) {
        val finishes = model.builderRows
            .filter { it.kind == RowKind.RUNNING && !it.goblin && it.finishAt != null }
            .map { it.finishAt!! }
        StrategyPlanner.analyzeBuilderSchedule(finishes, model.buildersTotal, nowMinute * 60L)
    }

    var open by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 Timeline, 1 Magic, 2 CWL

    val summaryParts = buildList {
        if (builderAnalysis.collisions.isNotEmpty()) {
            add(stringResource(R.string.strategy_collisions_short, builderAnalysis.collisions.size))
        }
        if (cwlConflicts.isNotEmpty()) {
            add(stringResource(R.string.strategy_cwl_short, cwlConflicts.size))
        }
    }
    val subtitle = if (summaryParts.isNotEmpty()) {
        summaryParts.joinToString(" · ")
    } else {
        stringResource(R.string.strategy_card_subtitle)
    }

    TavernStoneCard(contentPadding = PaddingValues(0.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().clickable { open = !open }.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ClashOutlinedText(
                    text = stringResource(R.string.strategy_card_title),
                    fontSize = 16.sp,
                    color = if (cwlConflicts.isNotEmpty() || builderAnalysis.collisions.isNotEmpty()) TavernGoldLight else pal.accentLight,
                    strokeWidth = 4.2f,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (open) "▴" else "▾",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (cwlConflicts.isNotEmpty() || builderAnalysis.collisions.isNotEmpty()) TavernGold else MaterialTheme.colorScheme.onSurfaceVariant,
            )

            AnimatedVisibility(open) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TavernFilterPill(
                            label = stringResource(R.string.strategy_tab_builders),
                            selected = tab == 0,
                            onClick = { tab = 0 },
                        )
                        TavernFilterPill(
                            label = stringResource(R.string.strategy_tab_magic),
                            selected = tab == 1,
                            onClick = { tab = 1 },
                        )
                        TavernFilterPill(
                            label = if (cwlConflicts.isNotEmpty()) "${stringResource(R.string.strategy_tab_cwl)} (${cwlConflicts.size})"
                            else stringResource(R.string.strategy_tab_cwl),
                            selected = tab == 2,
                            onClick = { tab = 2 },
                        )
                        TavernFilterPill(
                            label = stringResource(R.string.strategy_tab_alchemist),
                            selected = tab == 3,
                            onClick = { tab = 3 },
                        )
                    }

                    when (tab) {
                        0 -> BuilderScheduleContent(builderAnalysis, now, dayUnit)
                        1 -> MagicSimulatorContent(export, appState, nowMinute * 60L, names, dayUnit)
                        2 -> CwlConflictsContent(cwlConflicts, export, model.buildersTotal, names, dayUnit)
                        else -> AlchemistContent(export, nowMinute * 60L)
                    }
                }
            }
        }
    }
}

@Composable
private fun BuilderScheduleContent(
    analysis: com.snkb.chieftimer.core.BuilderScheduleAnalysis,
    now: Long,
    dayUnit: String,
) {
    val pal = LocalChiefPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (analysis.freeNow > 0) {
            Text(
                text = stringResource(R.string.strategy_builders_free_now, analysis.freeNow),
                style = MaterialTheme.typography.bodyMedium,
                color = TavernGreenLight,
            )
        }
        if (analysis.collisions.isNotEmpty()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0x44C87D12))
                    .border(1.dp, TavernGold.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.strategy_collision_header, analysis.collisions.size),
                        style = MaterialTheme.typography.titleSmall,
                        color = TavernGoldLight,
                    )
                    analysis.collisions.take(3).forEach { c ->
                        Text(
                            text = stringResource(
                                R.string.strategy_collision_item,
                                formatTimestamp(c.firstAt),
                                formatTimestamp(c.secondAt),
                                Countdown.text(c.gapSec.coerceAtLeast(60L), dayUnit),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                        )
                    }
                }
            }
        } else if (analysis.sortedFinishes.size >= 2) {
            Text(
                text = stringResource(R.string.strategy_no_collisions),
                style = MaterialTheme.typography.bodySmall,
                color = TavernGreenLight,
            )
        }

        if (analysis.idealMinSec != null && analysis.idealMaxSec != null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(pal.barTrackBg)
                    .border(1.dp, pal.barTrackRim, RoundedCornerShape(10.dp))
                    .padding(10.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.strategy_ideal_duration,
                        Countdown.text(analysis.idealMinSec, dayUnit),
                        Countdown.text(analysis.idealMaxSec, dayUnit),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = pal.accentLight,
                )
            }
        }

        analysis.sortedFinishes.forEachIndexed { idx, fin ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.strategy_builder_slot_n, idx + 1),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${Countdown.text((fin - now).coerceAtLeast(0L), dayUnit)} · ${formatTimestamp(fin)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
private fun MagicSimulatorContent(
    export: VillageExport?,
    appState: AppState,
    snapshotNow: Long,
    names: com.snkb.chieftimer.core.NameMap,
    dayUnit: String,
) {
    val context = LocalContext.current
    val pal = LocalChiefPalette.current
    var slot by rememberSaveable { mutableStateOf(PotionSlotType.BUILDER) }
    var count by rememberSaveable { mutableIntStateOf(1) }
    val sleepVersion = SleepStore.version
    val sleepWindow = remember(context, sleepVersion) { SleepStore.get(context) }

    val sim = remember(export, appState, snapshotNow, slot, count, sleepWindow) {
        StrategyPlanner.simulatePotions(
            export = export,
            engine = TimerEngine(),
            state = appState,
            now = snapshotNow,
            slotType = slot,
            potionCount = count,
            names = names,
            sleepWindow = sleepWindow,
        )
    }
    val books = remember(export, appState, snapshotNow) {
        StrategyPlanner.rankBookCandidates(
            export = export,
            engine = TimerEngine(),
            state = appState,
            now = snapshotNow,
            names = names,
        ).take(4)
    }
    val helperRoi = remember(export, appState, snapshotNow) {
        StrategyPlanner.helperRoiAnalysis(
            export = export,
            engine = TimerEngine(),
            state = appState,
            now = snapshotNow,
            names = names,
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.strategy_potion_sim_title),
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TavernFilterPill(
                label = stringResource(R.string.potion_builder),
                selected = slot == PotionSlotType.BUILDER,
                onClick = { slot = PotionSlotType.BUILDER },
            )
            TavernFilterPill(
                label = stringResource(R.string.potion_research),
                selected = slot == PotionSlotType.LAB,
                onClick = { slot = PotionSlotType.LAB },
            )
            TavernFilterPill(
                label = stringResource(R.string.potion_pet),
                selected = slot == PotionSlotType.PET,
                onClick = { slot = PotionSlotType.PET },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(1, 2, 3).forEach { n ->
                TavernFilterPill(label = "+$n", selected = count == n, onClick = { count = n })
            }
        }
        if (sim.isEmpty()) {
            Text(
                text = stringResource(R.string.strategy_sim_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            sim.forEach { item ->
                val finishesQuickly = item.afterRemainingSec <= 12 * 3600L
                val borderColor = when {
                    item.finishesDuringSleep -> TavernGold.copy(alpha = 0.85f)
                    finishesQuickly -> TavernGreenLight.copy(alpha = 0.65f)
                    else -> pal.barTrackRim
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(pal.barTrackBg)
                        .border(1.dp, borderColor, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "${item.name} ➛ ${item.levelLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (item.finishesDuringSleep) {
                            Text(
                                text = stringResource(R.string.strategy_potion_sleep_warn),
                                style = MaterialTheme.typography.labelSmall,
                                color = TavernGoldLight,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Text(
                        text = "${Countdown.text(item.beforeRemainingSec, dayUnit)} → ${Countdown.text(item.afterRemainingSec, dayUnit)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (finishesQuickly) TavernGreenLight else TavernGoldLight,
                    )
                }
            }
        }

        if (books.isNotEmpty()) {
            Text(
                text = stringResource(R.string.strategy_book_ranking_title),
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                modifier = Modifier.padding(top = 4.dp),
            )
            books.forEachIndexed { idx, b ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(pal.barTrackBg)
                        .border(1.dp, pal.barTrackRim, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "#${idx + 1} ${b.name} ➛ ${b.targetLevel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(bookKindRes(b)),
                            style = MaterialTheme.typography.labelSmall,
                            color = pal.accentLight,
                        )
                    }
                    Text(
                        text = stringResource(R.string.strategy_saves_time, Countdown.text(b.remainingSec, dayUnit)),
                        style = MaterialTheme.typography.labelMedium,
                        color = TavernGoldLight,
                    )
                }
            }
        }

        if (helperRoi.isNotEmpty()) {
            Text(
                text = stringResource(R.string.helper_roi_title),
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                modifier = Modifier.padding(top = 4.dp),
            )
            helperRoi.forEach { info ->
                val roleLabel = stringResource(
                    if (info.role == HelperRole.APPRENTICE) R.string.helper_apprentice_short else R.string.helper_lab_short,
                )
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(pal.barTrackBg)
                        .border(1.dp, pal.barTrackRim, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(
                            R.string.helper_roi_line,
                            roleLabel,
                            info.level,
                            info.hoursSavedPerDay,
                            info.hoursSavedPerWeek,
                        ),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                    )
                    if (!info.bestJobName.isNullOrBlank() && info.bestJobSavedHours > 0) {
                        Text(
                            text = stringResource(R.string.helper_roi_best, info.bestJobName, info.bestJobSavedHours),
                            style = MaterialTheme.typography.labelSmall,
                            color = pal.accentLight,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        if (export != null) {
            val gemReport = remember(export) { StrategyPlanner.gemEconomyAnalysis(export) }
            val nf = remember { NumberFormat.getIntegerInstance() }
            Text(
                text = stringResource(R.string.helper_gems_title),
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                modifier = Modifier.padding(top = 4.dp),
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(pal.barTrackBg)
                    .border(
                        1.dp,
                        if (gemReport.totalHelperGemsLeft <= 0) TavernGreenLight.copy(alpha = 0.65f) else pal.barTrackRim,
                        RoundedCornerShape(8.dp),
                    )
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (gemReport.totalHelperGemsLeft <= 0 || gemReport.nextBestRole == null) {
                    Text(
                        text = stringResource(R.string.helper_gems_all_max),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TavernGreenLight,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.helper_gems_left, nf.format(gemReport.totalHelperGemsLeft)),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                    )
                    Text(
                        text = stringResource(
                            R.string.helper_gems_next,
                            stringResource(helperRoleShortRes(gemReport.nextBestRole)),
                            nf.format(gemReport.nextBestCostGems),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = TavernGoldLight,
                    )
                }
            }

            val dataVersion = MaxDataStore.version
            val maxData = remember(dataVersion) { MaxDataStore.get(context) }
            val road by androidx.compose.runtime.produceState<com.snkb.chieftimer.core.RoadToMax?>(initialValue = null, export, dataVersion) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    RoadToMaxCalc.compute(maxData, export)
                }
            }
            val equipmentOverview = remember(road, dataVersion) {
                road?.let { StrategyPlanner.equipmentOverview(it, maxData, names) }
            }
            val totalOresNeeded = (equipmentOverview?.totalShinyLeft ?: 0L) +
                (equipmentOverview?.totalGlowyLeft ?: 0L) +
                (equipmentOverview?.totalStarryLeft ?: 0L)
            if (equipmentOverview != null && totalOresNeeded > 0L) {
                var leagueName by rememberSaveable { mutableStateOf(OreLeague.TITAN.name) }
                val league = OreLeague.entries.firstOrNull { it.name == leagueName } ?: OreLeague.TITAN
                var wars by rememberSaveable { mutableIntStateOf(2) }
                val hasProspector = (export.helper(GameIds.HELPER_PROSPECTOR)?.level ?: 0) > 0
                var includeProspector by rememberSaveable(export.timestamp) { mutableStateOf(hasProspector) }
                val oreEstimate = remember(equipmentOverview, league, wars, includeProspector) {
                    StrategyPlanner.estimateOreDays(
                        neededShiny = equipmentOverview.totalShinyLeft,
                        neededGlowy = equipmentOverview.totalGlowyLeft,
                        neededStarry = equipmentOverview.totalStarryLeft,
                        league = league,
                        warsPerWeek = wars,
                        includeProspector = includeProspector,
                    )
                }

                Text(
                    text = stringResource(R.string.ore_forecast_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OreLeague.entries.forEach { lg ->
                        TavernFilterPill(
                            label = stringResource(strategyOreLeagueLabel(lg)),
                            selected = league == lg,
                            onClick = { leagueName = lg.name },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.ore_wars_week),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    listOf(0, 2, 3).forEach { w ->
                        TavernFilterPill(
                            label = "$w",
                            selected = wars == w,
                            onClick = { wars = w },
                        )
                    }
                }
                TavernFilterPill(
                    label = stringResource(R.string.ore_include_prospector),
                    selected = includeProspector,
                    onClick = { includeProspector = !includeProspector },
                )
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(pal.barTrackBg)
                        .border(1.dp, pal.barTrackRim, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (oreEstimate.totalDays >= 999) {
                            stringResource(R.string.ore_forecast_need_war)
                        } else {
                            stringResource(R.string.ore_forecast_days, oreEstimate.totalDays)
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TavernGoldLight,
                    )
                    Text(
                        text = "${stringResource(R.string.ore_shiny)}: ${oreEstimate.daysForShiny}d · " +
                            "${stringResource(R.string.ore_glowy)}: ${oreEstimate.daysForGlowy}d · " +
                            "${stringResource(R.string.ore_starry)}: ${oreEstimate.daysForStarry}d",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.helper_goblin_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun strategyOreLeagueLabel(lg: OreLeague): Int = when (lg) {
    OreLeague.GOLD -> R.string.league_gold
    OreLeague.CRYSTAL -> R.string.league_crystal
    OreLeague.MASTER -> R.string.league_master
    OreLeague.CHAMPION -> R.string.league_champion
    OreLeague.TITAN -> R.string.league_titan
    OreLeague.LEGEND -> R.string.league_legend
}

private fun bookKindRes(b: BookCandidate): Int = when (b.bookKind) {
    BookKind.HEROES -> R.string.book_heroes
    BookKind.FIGHTING -> R.string.book_fighting
    BookKind.SPELLS -> R.string.book_spells
    BookKind.BUILDING -> R.string.book_building
}

@Composable
private fun CwlConflictsContent(
    conflicts: List<CwlConflict>,
    export: VillageExport?,
    buildersTotal: Int,
    names: com.snkb.chieftimer.core.NameMap,
    dayUnit: String,
) {
    val context = LocalContext.current
    val pal = LocalChiefPalette.current
    val dataVersion = MaxDataStore.version
    val maxData = remember(dataVersion) { MaxDataStore.get(context) }
    val road by androidx.compose.runtime.produceState<com.snkb.chieftimer.core.RoadToMax?>(initialValue = null, export, dataVersion) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            export?.let { RoadToMaxCalc.compute(maxData, it) }
        }
    }
    val medalsReport = remember(road, dataVersion, buildersTotal) {
        road?.let { StrategyPlanner.analyzeCwlMedals(it, maxData, names, buildersTotal) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (conflicts.isEmpty()) {
            Text(
                text = stringResource(R.string.strategy_cwl_clear),
                style = MaterialTheme.typography.bodySmall,
                color = TavernGreenLight,
            )
        } else {
            Text(
                text = stringResource(R.string.strategy_cwl_explain),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            conflicts.forEach { c ->
                val msg = if (c.cwlActiveNow) {
                    stringResource(R.string.cwl_badge_active, Countdown.text(c.overlapSec, dayUnit))
                } else {
                    stringResource(R.string.cwl_badge_overlap, Countdown.text(c.overlapSec, dayUnit))
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(pal.barTrackBg)
                        .border(1.dp, if (c.isHero) TavernGold else pal.barTrackRim, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "${c.name} ➛ ${c.targetLevel}",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = formatTimestamp(c.finishAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (c.isHero) TavernGoldLight else pal.accentLight,
                    )
                }
            }
        }

        if (medalsReport != null) {
            val breakEvenText = Countdown.text(medalsReport.fourPotionsTotalBuilderSec, dayUnit)
            Text(
                text = stringResource(R.string.strategy_cwl_medals_title),
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (medalsReport.candidates.isEmpty()) {
                Text(
                    text = stringResource(R.string.strategy_cwl_medals_potions_win, breakEvenText),
                    style = MaterialTheme.typography.bodySmall,
                    color = TavernGreenLight,
                )
            } else {
                Text(
                    text = stringResource(R.string.strategy_cwl_medals_breakeven, medalsReport.builders, breakEvenText),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                medalsReport.candidates.forEach { c ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(pal.barTrackBg)
                            .border(1.dp, pal.barTrackRim, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.strategy_cwl_medals_row,
                                c.name,
                                c.targetLevel,
                                Countdown.text(c.seconds, dayUnit),
                                c.hoursSavedVsPotions,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = TavernGoldLight,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun rememberCwlConflicts(
    export: VillageExport?,
    appState: AppState,
    now: Long,
): List<CwlConflict> {
    val context = LocalContext.current
    val names = remember { Names.get(context) }
    val nowMinute = now / 60L
    val events = remember(nowMinute) {
        GameEvents.upcoming(nowMinute * 60L, EventsStore.config, ClashKingDatesStore.dates)
    }
    return remember(export, appState, events, nowMinute) {
        StrategyPlanner.findCwlConflicts(export, TimerEngine(), appState, nowMinute * 60L, events, names)
    }
}

@Composable
private fun AlchemistContent(export: VillageExport?, snapshotNow: Long) {
    val context = LocalContext.current
    val pal = LocalChiefPalette.current
    val dataVersion = MaxDataStore.version
    val road by androidx.compose.runtime.produceState<com.snkb.chieftimer.core.RoadToMax?>(initialValue = null, export, dataVersion) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            export?.let { RoadToMaxCalc.compute(MaxDataStore.get(context), it) }
        }
    }
    val plan: AlchemistPlan? = remember(export, road, snapshotNow) {
        StrategyPlanner.alchemistAnalysis(export, road, snapshotNow)
    }
    if (plan == null) {
        Text(
            text = stringResource(R.string.alchemist_locked),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val bmp = rememberGameIcon(GameIds.HELPER_ALCHEMIST, null, 28.dp)
    val nf = remember { NumberFormat.getIntegerInstance() }
    var fromRes by rememberSaveable { mutableIntStateOf(if (plan.suggestedTargetResource == 0) 1 else 0) }
    var toRes by rememberSaveable { mutableIntStateOf(plan.suggestedTargetResource) }
    var fractionPct by rememberSaveable { mutableIntStateOf(100) }
    if (fromRes == toRes) toRes = (fromRes + 1) % 3

    fun resLabel(r: Int): Int = when (r) {
        1 -> R.string.resource_elixir
        2 -> R.string.resource_dark_elixir
        else -> R.string.resource_gold
    }

    val capForTarget = if (toRes == 2) plan.maxDarkElixir else plan.maxGoldElixir
    val simInput = (capForTarget * fractionPct) / 100L
    val displayedInput = when {
        fromRes == 2 && toRes != 2 -> (plan.maxDarkElixir * fractionPct) / 100L
        fromRes != 2 && toRes == 2 -> (plan.maxGoldElixir * fractionPct) / 100L
        else -> simInput
    }
    val outputAmount = plan.convertWithBonus(simInput)
    val freeBonus = (outputAmount - simInput).coerceAtLeast(0L)
    val targetLeft = when (plan.suggestedTargetResource) {
        1 -> plan.elixirLeft
        2 -> plan.darkLeft
        else -> plan.goldLeft
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (bmp != null) Image(bmp, null, filterQuality = FilterQuality.High, modifier = Modifier.size(26.dp))
            Text(
                text = stringResource(R.string.alchemist_header, plan.level, plan.bonusPercent),
                style = MaterialTheme.typography.titleSmall,
                color = TavernGoldLight,
            )
        }
        Text(
            text = stringResource(R.string.alchemist_capacity_line, nf.format(plan.maxGoldElixir), nf.format(plan.maxDarkElixir)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (targetLeft > 0L) {
            Text(
                text = stringResource(
                    R.string.alchemist_advice,
                    stringResource(resLabel(plan.suggestedTargetResource)),
                    nf.format(targetLeft),
                ),
                style = MaterialTheme.typography.labelMedium,
                color = pal.accentLight,
            )
        }
        Text(
            text = stringResource(R.string.alchemist_sim_title),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.alchemist_source_label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            listOf(0, 1, 2).forEach { r ->
                TavernFilterPill(
                    label = stringResource(resLabel(r)),
                    selected = fromRes == r,
                    onClick = {
                        fromRes = r
                        if (toRes == r) toRes = (r + 1) % 3
                    },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.alchemist_target_label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            listOf(0, 1, 2).filter { it != fromRes }.forEach { r ->
                TavernFilterPill(
                    label = stringResource(resLabel(r)),
                    selected = toRes == r,
                    onClick = { toRes = r },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(25, 50, 100).forEach { pct ->
                TavernFilterPill(
                    label = "$pct%",
                    selected = fractionPct == pct,
                    onClick = { fractionPct = pct },
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(pal.barTrackBg)
                .border(1.dp, if (plan.isReady) TavernGreenLight.copy(alpha = 0.6f) else pal.barTrackRim, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Text(
                text = stringResource(
                    R.string.alchemist_result,
                    "${nf.format(displayedInput)} ${stringResource(resLabel(fromRes))}",
                    "${nf.format(outputAmount)} ${stringResource(resLabel(toRes))}",
                    nf.format(freeBonus),
                ),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (plan.isReady) TavernGreenLight else Color.White,
            )
        }
    }
}
