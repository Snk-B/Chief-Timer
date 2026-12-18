package com.snkb.chieftimer.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.Countdown
import com.snkb.chieftimer.core.DurationFormat
import com.snkb.chieftimer.core.GameIds
import com.snkb.chieftimer.core.Job
import com.snkb.chieftimer.core.JobCategory
import com.snkb.chieftimer.core.JobSource
import com.snkb.chieftimer.core.MaxData
import com.snkb.chieftimer.core.RoadToMax
import com.snkb.chieftimer.core.RoadToMaxCalc
import com.snkb.chieftimer.core.VillageExport
import com.snkb.chieftimer.core.WidgetModel
import com.snkb.chieftimer.data.MaxDataStore
import com.snkb.chieftimer.data.Names
import com.snkb.chieftimer.data.UpgradeQueueStore
import com.snkb.chieftimer.locale.LanguageManager
import com.snkb.chieftimer.sync.GoldPassStore
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGoldLight
import com.snkb.chieftimer.ui.theme.TavernGreenLight
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class StatusTab(@StringRes val labelRes: Int) {
    STATS(R.string.status_tab_stats),
    DEFENSES(R.string.road_defences),
    GUARDIANS(R.string.road_guardians),
    CRAFTED(R.string.road_crafted),
    TRAPS(R.string.road_traps),
    ARMY(R.string.road_army),
    RESOURCES(R.string.road_resources_cat),
    TROOPS(R.string.road_troops),
    SPELLS(R.string.road_spells),
    DARK_TROOPS(R.string.road_dark_troops),
    SIEGES(R.string.road_siege),
    SQUADS(R.string.road_squads),
    HEROES(R.string.road_heroes),
    EQUIPMENT(R.string.road_equipment),
    PETS(R.string.road_pets),
    WALLS(R.string.road_walls),
    FORGE(R.string.status_tab_forge),
    PLANNERS(R.string.status_tab_planners),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VillageStatusScreen(
    export: VillageExport?,
    model: WidgetModel,
    nowState: State<Long>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val pal = LocalChiefPalette.current
    val contentPad = PaddingValues(
        start = 12.dp,
        top = 10.dp,
        end = 12.dp,
        bottom = 14.dp + LocalBarInset.current,
    )
    if (export == null || !model.hasData) {
        LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = contentPad) {
            item(key = "status_empty") {
                TavernStoneCard {
                    ClashOutlinedText(
                        text = stringResource(R.string.welcome_title),
                        fontSize = 18.sp,
                        color = TavernGoldLight,
                        strokeWidth = 4.5f,
                    )
                    Text(
                        text = stringResource(R.string.status_no_data),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        return
    }

    val version = MaxDataStore.version
    val gpVersion = GoldPassStore.version
    val queueVersion = UpgradeQueueStore.version
    val gpTag = model.accountTag.ifBlank { export.tag }
    val gp = remember(gpTag, gpVersion) { GoldPassStore.reduction(context, gpTag) }
    val data = remember(version) { MaxDataStore.get(context) }
    val names = remember { Names.get(context) }
    val currentTh = export.townHallLevel ?: data.maxTownHall
    var targetMaxTh by rememberSaveable { mutableStateOf(false) }
    var subtractActive by rememberSaveable { mutableStateOf(true) }
    var selectedTab by rememberSaveable { mutableStateOf(StatusTab.STATS) }
    var completionExpanded by rememberSaveable { mutableStateOf(false) }
    val defaultBuilders = (export.derivedTotalBuilders ?: model.buildersTotal).coerceIn(1, 6)
    var selectedBuilders by rememberSaveable(gpTag) { mutableIntStateOf(defaultBuilders) }
    var includeGoblin by rememberSaveable(gpTag) { mutableStateOf(false) }
    val effectiveBuilders = selectedBuilders + if (includeGoblin) 1 else 0
    var catQuery by rememberSaveable { mutableStateOf("") }
    var catHideMaxed by rememberSaveable { mutableStateOf(false) }
    var catHideSupercharges by rememberSaveable { mutableStateOf(false) }

    val nowMinute by remember(nowState) {
        derivedStateOf {
            val s = nowState.value
            (if (s > 0L) s else System.currentTimeMillis() / 1000L) / 60L
        }
    }
    val nowSec = nowMinute * 60L
    var rawRoad by remember(gpTag) { mutableStateOf<RoadToMax?>(null) }
    var roadLoaded by remember(gpTag, export, version, targetMaxTh, subtractActive) { mutableStateOf(false) }
    LaunchedEffect(export, version, targetMaxTh, subtractActive, nowMinute) {
        val targetTh = if (targetMaxTh) data.maxTownHall else currentTh
        rawRoad = withContext(Dispatchers.Default) {
            RoadToMaxCalc.compute(
                data = data,
                export = export,
                targetTownHall = targetTh,
                now = nowSec,
                subtractActiveTimers = subtractActive,
            )
        }
        roadLoaded = true
    }

    val loadedRaw = rawRoad
    if (loadedRaw == null) {
        if (roadLoaded) {
            LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = contentPad) {
                item(key = "status_no_road") {
                    TavernStoneCard {
                        Text(
                            text = stringResource(R.string.status_no_data),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        return
    }
    val road = remember(loadedRaw, gp) { loadedRaw.withGoldPass(gp) }
    val config = LocalConfiguration.current
    val units = remember(config) {
        val lang = LanguageManager.current(context)
        if (lang.startsWith("pt") || (lang == "system" && Locale.getDefault().language.startsWith("pt"))) {
            DurationFormat.PT
        } else {
            DurationFormat.EN
        }
    }
    val dayUnit = stringResource(R.string.time_day_short)
    val thBmp = rememberTownHallIcon(road.townHall, 56.dp, minPx = 160, theme = model.townHallTheme)

    val itemSubGroupById = remember(road.items) {
        road.items.associate { it.id to Pair(it.group, it.subGroup) }
    }
    val activeCountByTab = remember(export, nowMinute, itemSubGroupById) {
        val elapsed = (nowMinute * 60L - export.timestamp).coerceAtLeast(0L)
        val counts = HashMap<StatusTab, Int>()
        for (job in export.jobs) {
            if (job.remainingAtT0 <= elapsed) continue
            val tab = jobToStatusTab(job, itemSubGroupById) ?: continue
            counts[tab] = (counts[tab] ?: 0) + 1
        }
        counts
    }

    val queue = remember(gpTag, queueVersion) {
        if (gpTag.isBlank()) emptyList() else UpgradeQueueStore.list(context, gpTag)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPad,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "status_overview_header") {
            TavernWoodBanner {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (thBmp != null) {
                        Image(thBmp, contentDescription = null, filterQuality = FilterQuality.High, modifier = Modifier.size(50.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ClashOutlinedText(
                                text = model.playerName,
                                fontSize = 18.sp,
                                color = Color.White,
                                strokeWidth = 4.5f,
                                maxLines = 1,
                            )
                            Text(
                                text = gpTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = if (road.targetTownHall > road.townHall) {
                                stringResource(R.string.status_comparing_max, road.townHall, road.targetTownHall)
                            } else {
                                stringResource(R.string.status_comparing_current, road.townHall)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = pal.accentLight,
                        )
                    }
                    BoostsQuickChip(accountTag = gpTag)
                }

                if (currentTh < data.maxTownHall) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TavernFilterPill(
                            label = stringResource(R.string.road_target_current_th, currentTh),
                            selected = !targetMaxTh,
                            onClick = { targetMaxTh = false },
                            modifier = Modifier.weight(1f),
                        )
                        TavernFilterPill(
                            label = stringResource(R.string.road_target_max_th, data.maxTownHall),
                            selected = targetMaxTh,
                            onClick = { targetMaxTh = true },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Helpers & B.O.B status compact strip
                val elapsed = (nowSec - export.timestamp).coerceAtLeast(0L)
                val helperScroll = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalFadingEdge(helperScroll)
                        .horizontalScroll(helperScroll),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusMiniBadge(
                        title = stringResource(R.string.status_bob_label),
                        value = stringResource(if (export.hasBobsHut) R.string.status_bob_unlocked else R.string.status_bob_locked),
                        highlight = export.hasBobsHut,
                    )
                    HelperMiniBadge(stringResource(R.string.helper_apprentice_short), export.helper(GameIds.HELPER_BUILDERS_APPRENTICE)?.cooldown, elapsed, dayUnit)
                    HelperMiniBadge(stringResource(R.string.helper_lab_short), export.helper(GameIds.HELPER_LAB_ASSISTANT)?.cooldown, elapsed, dayUnit)
                    HelperMiniBadge(stringResource(R.string.helper_alchemist_short), export.helper(GameIds.HELPER_ALCHEMIST)?.cooldown, elapsed, dayUnit)
                }

                // Active Slots Summary Bar (Builders, Lab, Pets, Boosts)
                val regularBusy = export.regularBuilderJobs.count { it.remainingAtT0 > elapsed }
                val regularFree = (defaultBuilders - regularBusy).coerceAtLeast(0)
                val nextFreeRem = export.regularBuilderJobs
                    .mapNotNull { (it.remainingAtT0 - elapsed).takeIf { r -> r > 0L } }
                    .minOrNull()
                val labFree = if (export.labJob?.let { it.remainingAtT0 > elapsed } == true) 0 else 1
                val petFree = if (export.petJob?.let { it.remainingAtT0 > elapsed } == true) 0 else 1
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SlotPill(
                        text = buildString {
                            append(stringResource(R.string.status_slot_builders, regularFree, defaultBuilders))
                            if (regularFree == 0 && nextFreeRem != null) {
                                append(" · ")
                                append(DurationFormat.formatStep(nextFreeRem, units))
                            }
                        },
                        ready = regularFree > 0,
                    )
                    SlotPill(
                        text = stringResource(R.string.status_slot_lab, labFree),
                        ready = labFree > 0,
                    )
                    SlotPill(
                        text = stringResource(R.string.status_slot_pets, petFree),
                        ready = petFree > 0,
                    )
                }

                // Collapsible 8-bar Cost-Weighted Completion panel (expanded on STATS or when toggled)
                val showBars = selectedTab == StatusTab.STATS || completionExpanded
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { completionExpanded = !completionExpanded }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.status_completion_title),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = TavernGoldLight,
                    )
                    val sPct = ((road.costCompletion.structures.done ?: 1.0) * 100.0).toInt()
                    val lPct = ((road.costCompletion.lab.done ?: 1.0) * 100.0).toInt()
                    Text(
                        text = if (showBars) "▴" else "$sPct% · $lPct% ▾",
                        style = MaterialTheme.typography.labelMedium,
                        color = pal.accentLight,
                    )
                }
                AnimatedVisibility(showBars) {
                    val cc = road.costCompletion
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompletionBarRow(stringResource(R.string.status_cat_structures), cc.structures.done, TavernBarTone.GREEN, decimals = 0)
                        if (cc.supercharge.total > 0) {
                            CompletionBarRow(stringResource(R.string.road_supercharge), cc.supercharge.done, TavernBarTone.GOLD, decimals = 0)
                        }
                        if (cc.crafted.total > 0) {
                            CompletionBarRow(stringResource(R.string.road_crafted), cc.crafted.done, TavernBarTone.GOLD, decimals = 0)
                        }
                        CompletionBarRow(stringResource(R.string.road_lab), cc.lab.done, TavernBarTone.ELIXIR, decimals = 0)
                        CompletionBarRow(stringResource(R.string.road_heroes), cc.heroes.done, TavernBarTone.GOLD, decimals = 0)
                        CompletionBarRow(stringResource(R.string.road_equipment), cc.equipment.done, TavernBarTone.GOLD, decimals = 0)
                        CompletionBarRow(stringResource(R.string.road_pets), cc.pets.done, TavernBarTone.ELIXIR, decimals = 0)
                        CompletionBarRow(stringResource(R.string.road_walls), cc.walls.done, TavernBarTone.GOLD, decimals = 1)
                    }
                }
            }
        }

        // 18-Tab Horizontal Strip (exact Clash Ninja mirror)
        item(key = "status_18_tabs", contentType = "status_tabs") {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(pal.cardTop)
                    .border(1.dp, pal.cardBorder, RoundedCornerShape(14.dp)),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(items = StatusTab.entries, key = { it.name }) { tab ->
                    val activeCnt = activeCountByTab[tab] ?: 0
                    val base = stringResource(tab.labelRes)
                    val label = if (activeCnt > 0) "$base ($activeCnt)" else base
                    TavernFilterPill(
                        label = label,
                        selected = selectedTab == tab,
                        onClick = {
                            selectedTab = tab
                            catQuery = ""
                        },
                    )
                }
            }
        }

        when (selectedTab) {
            StatusTab.STATS -> statusStatsItems(
                road = road,
                export = export,
                names = names,
                units = units,
                selectedBuilders = selectedBuilders,
                includeGoblin = includeGoblin,
                effectiveBuilders = effectiveBuilders,
                subtractActive = subtractActive,
                onSubtractActiveChange = { subtractActive = it },
                onSelectBuilders = { selectedBuilders = it },
                onToggleGoblin = { includeGoblin = !includeGoblin },
            )
            StatusTab.FORGE -> statusForgeItems(
                accountTag = gpTag,
                nowState = nowState,
            )
            StatusTab.CRAFTED -> statusCraftedItems(
                road = road,
                data = data,
                export = export,
                names = names,
                gp = gp,
                units = units,
                nowSec = nowSec,
                dayUnit = dayUnit,
                subtractActive = subtractActive,
            )
            StatusTab.EQUIPMENT -> statusEquipmentItems(
                road = road,
                data = data,
                names = names,
                accountTag = gpTag,
            )
            StatusTab.WALLS -> statusWallsItems(
                road = road,
                data = data,
                gp = gp,
            )
            StatusTab.PLANNERS -> statusPlannerItems(
                road = road,
                data = data,
                export = export,
                names = names,
                gp = gp,
                units = units,
                nowSec = nowSec,
                accountTag = gpTag,
                queue = queue,
                defaultBuilders = defaultBuilders,
            )
            else -> statusCategoryItems(
                tab = selectedTab,
                road = road,
                data = data,
                export = export,
                names = names,
                gp = gp,
                units = units,
                nowSec = nowSec,
                defaultBuilders = defaultBuilders,
                subtractActive = subtractActive,
                query = catQuery,
                onQueryChange = { catQuery = it },
                hideMaxed = catHideMaxed,
                onToggleHideMaxed = { catHideMaxed = !catHideMaxed },
                hideSupercharges = catHideSupercharges,
                onToggleHideSupercharges = { catHideSupercharges = !catHideSupercharges },
            )
        }
    }
}

private fun jobToStatusTab(
    job: Job,
    itemSubGroupById: Map<Int, Pair<Char, Char>>,
): StatusTab? = when (job.source) {
    JobSource.GUARDIAN -> StatusTab.GUARDIANS
    JobSource.MODULE -> StatusTab.CRAFTED
    JobSource.TRAP -> StatusTab.TRAPS
    JobSource.HERO -> StatusTab.HEROES
    JobSource.SPELL -> StatusTab.SPELLS
    JobSource.SIEGE_MACHINE -> StatusTab.SIEGES
    JobSource.PET -> StatusTab.PETS
    JobSource.UNIT -> when (itemSubGroupById[job.dataId]?.second) {
        'k' -> StatusTab.DARK_TROOPS
        's' -> StatusTab.SQUADS
        else -> StatusTab.TROOPS
    }
    JobSource.BUILDING -> {
        val pair = itemSubGroupById[job.dataId]
        when {
            pair?.first == 'd' -> StatusTab.DEFENSES
            pair?.second == 'a' -> StatusTab.ARMY
            pair?.second == 'r' -> StatusTab.RESOURCES
            else -> null
        }
    }
    else -> null
}

@Composable
private fun StatusMiniBadge(title: String, value: String, highlight: Boolean) {
    val pal = LocalChiefPalette.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(pal.barTrackBg)
            .border(1.dp, if (highlight) TavernGreenLight.copy(alpha = 0.6f) else pal.barTrackRim, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = if (highlight) TavernGreenLight else Color.White)
    }
}

@Composable
private fun HelperMiniBadge(title: String, cooldownAtT0: Long?, elapsed: Long, dayUnit: String) {
    val rem = cooldownAtT0?.let { (it - elapsed).coerceAtLeast(0L) }
    val ready = rem != null && rem == 0L
    val value = when {
        rem == null -> "—"
        ready -> stringResource(R.string.status_now)
        else -> Countdown.text(rem, dayUnit)
    }
    StatusMiniBadge(title = title, value = value, highlight = ready)
}

@Composable
private fun SlotPill(text: String, ready: Boolean) {
    val pal = LocalChiefPalette.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = if (ready) TavernGreenLight else pal.accentLight,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(pal.barTrackBg)
            .border(1.dp, if (ready) TavernGreenLight.copy(alpha = 0.5f) else pal.barTrackRim, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
internal fun CompletionBarRow(label: String, done: Double?, tone: TavernBarTone, decimals: Int = 0) {
    val pal = LocalChiefPalette.current
    val pct = ((done ?: 1.0) * 100.0).coerceIn(0.0, 100.0)
    val pctText = if (decimals > 0) String.format(Locale.getDefault(), "%.1f%%", pct) else "${pct.toInt()}%"
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            Text(pctText, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = pal.accentLight)
        }
        TavernWavyTubeBar(progress = (done ?: 1.0).toFloat(), tone = tone)
    }
}

@Composable
internal fun BuilderSelectorRow(
    selected: Int,
    includeGoblin: Boolean,
    onSelect: (Int) -> Unit,
    onToggleGoblin: () -> Unit,
    maxBuilders: Int = 6,
) {
    val builderScroll = rememberScrollState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalFadingEdge(builderScroll)
            .horizontalScroll(builderScroll),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.status_set_builders),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        for (b in 1..maxBuilders) {
            TavernFilterPill(
                label = "$b",
                selected = selected == b,
                onClick = { onSelect(b) },
            )
        }
        TavernFilterPill(
            label = "G",
            selected = includeGoblin,
            onClick = onToggleGoblin,
        )
    }
}
