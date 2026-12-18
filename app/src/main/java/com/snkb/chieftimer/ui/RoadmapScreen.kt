package com.snkb.chieftimer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.AppState
import com.snkb.chieftimer.core.ApprenticeAction
import com.snkb.chieftimer.core.BuilderLanePlan
import com.snkb.chieftimer.core.Countdown
import com.snkb.chieftimer.core.GameEvents
import com.snkb.chieftimer.core.GoldPassReduction
import com.snkb.chieftimer.core.HelperImpactSummary
import com.snkb.chieftimer.core.HelperLevelImpact
import com.snkb.chieftimer.core.HelperRole
import com.snkb.chieftimer.core.LabRoadmap
import com.snkb.chieftimer.core.PlannedUpgrade
import com.snkb.chieftimer.core.RoadmapPlanner
import com.snkb.chieftimer.core.RoadmapReason
import com.snkb.chieftimer.core.RoadmapRule
import com.snkb.chieftimer.core.RoadmapStyle
import com.snkb.chieftimer.core.TimelineBuilder
import com.snkb.chieftimer.core.TimelineScale
import com.snkb.chieftimer.core.TimerEngine
import com.snkb.chieftimer.core.VillageExport
import com.snkb.chieftimer.core.VillageRoadmap
import com.snkb.chieftimer.core.WidgetModel
import com.snkb.chieftimer.update.ClashKingDatesStore
import com.snkb.chieftimer.update.EventsStore
import com.snkb.chieftimer.data.MaxDataStore
import com.snkb.chieftimer.data.Names
import com.snkb.chieftimer.data.RoadmapPrefs
import com.snkb.chieftimer.data.UpgradeQueueStore
import com.snkb.chieftimer.sync.GoldPassStore
import com.snkb.chieftimer.sync.SleepStore
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGold
import com.snkb.chieftimer.ui.theme.TavernGoldLight
import com.snkb.chieftimer.ui.theme.TavernGreenLight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Adaptive builder-by-builder Village Roadmap inside the Plan tab.
 * Recommends an upgrade playstyle from the synced village JSON and generates per-builder lanes,
 * Lab priorities, Apprentice migration guidance, and dynamic Golden Rules.
 */
@Composable
internal fun RoadmapPage(
    export: VillageExport?,
    state: AppState,
    model: WidgetModel,
    now: Long,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val pal = LocalChiefPalette.current
    val listState = rememberLazyListState()
    val dataVersion = MaxDataStore.version
    val gpVersion = GoldPassStore.version
    val queueVersion = UpgradeQueueStore.version
    val prefVersion = RoadmapPrefs.version
    val sleepVersion = SleepStore.version
    val sleepWindow = remember(sleepVersion) { SleepStore.get(context) }
    val accountTag = model.accountTag.ifBlank { export?.tag.orEmpty() }
    val dayUnit = stringResource(R.string.time_day_short)

    var showTimeline by rememberSaveable(accountTag) { mutableStateOf(false) }
    var showSleep by rememberSaveable { mutableStateOf(true) }
    var timelineScale by rememberSaveable { mutableStateOf(TimelineScale.WEEKS) }

    var roadmap by remember { mutableStateOf<VillageRoadmap?>(null) }

    LaunchedEffect(
        export,
        state.links,
        state.boosts,
        state.activeBoosts,
        state.eventSettings,
        model.buildersTotal,
        accountTag,
        now / 60L,
        dataVersion,
        gpVersion,
        queueVersion,
        prefVersion,
    ) {
        roadmap = if (export == null || !model.hasData) null else withContext(Dispatchers.Default) {
            val data = MaxDataStore.get(context)
            val names = Names.get(context)
            val gp = if (accountTag.isNotBlank()) GoldPassStore.reduction(context, accountTag) else GoldPassReduction.NONE
            val selectedStyle = if (accountTag.isNotBlank()) RoadmapPrefs.style(context, accountTag) else null
            val heroOverride = if (accountTag.isNotBlank()) RoadmapPrefs.heroBuilders(context, accountTag) else null
            val pinned = if (accountTag.isNotBlank()) {
                UpgradeQueueStore.list(context, accountTag).map { it.id to it.targetLevel }
            } else emptyList()
            val cwl = GameEvents.upcoming(now, EventsStore.config, ClashKingDatesStore.dates)
                .firstOrNull { it.id == GameEvents.CWL_WARS }
            RoadmapPlanner.compute(
                export = export,
                data = data,
                names = names,
                engine = TimerEngine(),
                state = state,
                totalBuilders = model.buildersTotal,
                now = now,
                goldPass = gp,
                selectedStyle = selectedStyle,
                heroBuildersOverride = heroOverride,
                pinnedIds = pinned,
                cwlEvent = cwl,
            )
        }
    }

    if (export == null || !model.hasData || roadmap == null) {
        LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize().scrollBlur(rememberScrollBlur(listState)),
            contentPadding = listPadding(),
        ) {
            item(key = "roadmap_welcome") {
                TavernWoodBanner {
                    ClashOutlinedText(
                        text = stringResource(R.string.welcome_title),
                        fontSize = 19.sp,
                        color = TavernGoldLight,
                        strokeWidth = 5f,
                    )
                    Text(
                        stringResource(R.string.welcome_sub),
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                    )
                }
            }
        }
        return
    }

    val plan = roadmap!!

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().scrollBlur(rememberScrollBlur(listState)),
        contentPadding = listPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "roadmap_header") {
            RoadmapHeaderBanner(
                plan = plan,
                playerName = model.playerName,
                townHallTheme = model.townHallTheme,
                dayUnit = dayUnit,
                subTextColor = pal.bannerSubText,
            )
        }

        item(key = "roadmap_style_card") {
            val widgetScope = androidx.compose.runtime.rememberCoroutineScope()
            RoadmapStyleCard(
                plan = plan,
                onSelectStyle = { style ->
                    Haptics.tap(view)
                    if (accountTag.isNotBlank()) {
                        RoadmapPrefs.setStyle(context, accountTag, style)
                        widgetScope.launch {
                            runCatching { com.snkb.chieftimer.widget.RoadmapWidgetUpdater.updateAll(context.applicationContext, force = true) }
                        }
                    }
                },
                onSelectHeroSlots = { slots ->
                    Haptics.tap(view)
                    if (accountTag.isNotBlank()) {
                        RoadmapPrefs.setHeroBuilders(context, accountTag, slots)
                        widgetScope.launch {
                            runCatching { com.snkb.chieftimer.widget.RoadmapWidgetUpdater.updateAll(context.applicationContext, force = true) }
                        }
                    }
                },
            )
        }

        item(key = "roadmap_lanes_heading") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, start = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ClashOutlinedText(
                    text = stringResource(R.string.roadmap_lanes_title),
                    fontSize = 17.sp,
                    color = TavernGoldLight,
                    strokeWidth = 4.5f,
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TavernFilterPill(
                        label = stringResource(R.string.roadmap_view_list),
                        selected = !showTimeline,
                        onClick = { showTimeline = false },
                    )
                    TavernFilterPill(
                        label = stringResource(R.string.roadmap_view_timeline),
                        selected = showTimeline,
                        onClick = { showTimeline = true },
                    )
                }
            }
        }

        if (showTimeline && export != null) {
            item(key = "roadmap_timeline") {
                val names = remember(dataVersion) { Names.get(context) }
                val timeline = remember(plan, export, now / 60L, sleepWindow, names) {
                    TimelineBuilder.build(plan, export, names, now, sleepWindow)
                }
                RoadmapTimelineCard(
                    timeline = timeline,
                    accountTag = accountTag,
                    showSleep = showSleep,
                    onToggleSleep = { showSleep = !showSleep },
                    scale = timelineScale,
                    onSelectScale = { timelineScale = it },
                )
            }
        } else {
            items(plan.lanes, key = { "lane_${it.slotNumber}" }) { lane ->
                BuilderLaneCard(lane = lane, dayUnit = dayUnit)
            }

            item(key = "roadmap_lab_card") {
                LabRoadmapCard(lab = plan.lab, dayUnit = dayUnit)
            }
        }

        item(key = "roadmap_helper_impact") {
            HelperImpactCard(
                apprentice = plan.apprenticeImpact,
                labAssistant = plan.labAssistantImpact,
                dayUnit = dayUnit,
            )
        }

        if (plan.rules.isNotEmpty()) {
            item(key = "roadmap_rules_card") {
                RoadmapRulesCard(rules = plan.rules, dayUnit = dayUnit)
            }
        }
    }
}

@Composable
private fun RoadmapHeaderBanner(
    plan: VillageRoadmap,
    playerName: String,
    townHallTheme: String?,
    dayUnit: String,
    subTextColor: Color,
) {
    val thBmp = rememberTownHallIcon(plan.townHall, 64.dp, minPx = 192, theme = townHallTheme)
    TavernWoodBanner {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (thBmp != null) {
                Image(
                    bitmap = thBmp,
                    contentDescription = null,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier.size(60.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                ClashOutlinedText(
                    text = stringResource(R.string.roadmap_title, plan.townHall),
                    fontSize = 19.sp,
                    color = Color.White,
                    strokeWidth = 5.5f,
                    maxLines = 1,
                )
                Text(
                    text = buildString {
                        append(playerName)
                        append(" · ")
                        append(stringResource(R.string.roadmap_builders_chip, plan.busyBuilders, plan.totalBuilders))
                        if (plan.goldPassBuilderPct > 0) {
                            append(" · ")
                            append(stringResource(R.string.roadmap_gp_chip, plan.goldPassBuilderPct))
                        }
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = subTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (plan.apprenticeLevel > 0 || plan.labAssistantLevel > 0) {
                    Text(
                        text = buildList {
                            if (plan.apprenticeLevel > 0) {
                                add(stringResource(R.string.roadmap_apprentice_chip, plan.apprenticeLevel, plan.apprenticeLevel))
                            }
                            if (plan.labAssistantLevel > 0) {
                                add(stringResource(R.string.roadmap_assistant_chip, plan.labAssistantLevel, plan.labAssistantLevel))
                            }
                        }.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = TavernGoldLight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val firstText = when (val s = plan.firstFreeSec) {
                null, 0L -> stringResource(R.string.roadmap_free_now)
                else -> Countdown.text(s, dayUnit)
            }
            val lastText = when (val s = plan.lastFreeSec) {
                null, 0L -> stringResource(R.string.roadmap_free_now)
                else -> Countdown.text(s, dayUnit)
            }
            SummaryChip(
                label = stringResource(R.string.roadmap_first_free),
                value = firstText,
                accent = if ((plan.firstFreeSec ?: 0L) == 0L) TavernGreenLight else TavernGoldLight,
                modifier = Modifier.weight(1f),
            )
            SummaryChip(
                label = stringResource(R.string.roadmap_last_free),
                value = lastText,
                accent = Color.White,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SummaryChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(9.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.28f))
            .border(1.dp, TavernGold.copy(alpha = 0.45f), shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f), maxLines = 1)
        Text(value, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = accent, maxLines = 1)
    }
}

@Composable
private fun RoadmapStyleCard(
    plan: VillageRoadmap,
    onSelectStyle: (RoadmapStyle) -> Unit,
    onSelectHeroSlots: (Int) -> Unit,
) {
    TavernStoneCard(highlighted = true) {
        ClashOutlinedText(
            text = stringResource(R.string.roadmap_style_title),
            fontSize = 16.sp,
            color = TavernGoldLight,
            strokeWidth = 4f,
        )

        val rec = plan.recommended
        val diagRes = when (rec.style) {
            RoadmapStyle.CATCH_UP -> R.string.roadmap_diag_catch_up
            RoadmapStyle.OFFENSE_WAR -> R.string.roadmap_diag_offense_war
            RoadmapStyle.BALANCED -> R.string.roadmap_diag_balanced
            RoadmapStyle.HEAVY_DEFENSE -> R.string.roadmap_diag_heavy_defense
        }
        Text(
            text = stringResource(diagRes, rec.offensePct, rec.defensePct),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val styles = listOf(
            RoadmapStyle.CATCH_UP to R.string.roadmap_style_catch_up,
            RoadmapStyle.OFFENSE_WAR to R.string.roadmap_style_offense_war,
            RoadmapStyle.BALANCED to R.string.roadmap_style_balanced,
            RoadmapStyle.HEAVY_DEFENSE to R.string.roadmap_style_heavy_defense,
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            styles.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    pair.forEach { (style, labelRes) ->
                        val selected = plan.style == style
                        val isIdeal = rec.style == style
                        val shape = RoundedCornerShape(10.dp)
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(shape)
                                .background(
                                    if (selected) TavernGold.copy(alpha = 0.22f)
                                    else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
                                )
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) TavernGold else MaterialTheme.colorScheme.outlineVariant,
                                    shape = shape,
                                )
                                .clickable { onSelectStyle(style) }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (selected) TavernGoldLight else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (isIdeal) {
                                Text(
                                    text = stringResource(R.string.roadmap_style_ideal_badge),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TavernGreenLight,
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        val maxHeroSlots = minOf(3, plan.totalBuilders)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.roadmap_hero_slots_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (0..maxHeroSlots).forEach { count ->
                    TavernFilterPill(
                        label = count.toString(),
                        selected = plan.heroBuilders == count,
                        onClick = { onSelectHeroSlots(count) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BuilderLaneCard(lane: BuilderLanePlan, dayUnit: String) {
    TavernStoneCard(highlighted = lane.current?.hasApprentice == true) {
        val current = lane.current
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (current != null) {
                val bmp = rememberGameIcon(current.dataId, current.toLevel, 38.dp, minPx = 112)
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = null,
                        filterQuality = FilterQuality.High,
                        modifier = Modifier.size(38.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.roadmap_slot_order, lane.slotNumber),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TavernGoldLight,
                        )
                        if (current.hasApprentice) {
                            Text(
                                text = stringResource(R.string.roadmap_apprentice_active),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = TavernGreenLight,
                            )
                        }
                    }
                    Text(
                        text = "${current.name} · Nv. ${current.fromLevel} → ${current.toLevel}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = Countdown.text(current.remainingSec, dayUnit),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = TavernGoldLight,
                )
            } else {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.roadmap_slot_free, lane.slotNumber),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TavernGreenLight,
                    )
                }
            }
        }

        val next = lane.immediateNext
        if (next != null) {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            )
            PlannedUpgradeRow(
                label = stringResource(R.string.roadmap_next_label),
                upgrade = next,
                dayUnit = dayUnit,
            )
            if (lane.followUps.isNotEmpty()) {
                val seqText = lane.followUps.joinToString("  →  ") { "${it.name} (${it.toLevel})" }
                Text(
                    text = stringResource(R.string.roadmap_sequence_label, seqText),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            when (lane.apprenticeAction) {
                ApprenticeAction.MOVE_TO_NEXT -> lane.apprenticeNextTarget?.let { target ->
                    Text(
                        text = stringResource(R.string.roadmap_apprentice_move, target),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TavernGoldLight,
                    )
                }
                ApprenticeAction.ASSIGN_HERE -> {
                    Text(
                        text = stringResource(R.string.roadmap_apprentice_assign),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TavernGreenLight,
                    )
                }
                else -> Unit
            }
        } else {
            Text(
                text = stringResource(R.string.roadmap_all_maxed),
                style = MaterialTheme.typography.bodySmall,
                color = TavernGreenLight,
            )
        }
    }
}

@Composable
private fun PlannedUpgradeRow(
    label: String?,
    upgrade: PlannedUpgrade,
    dayUnit: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val bmp = rememberGameIcon(upgrade.dataId, upgrade.toLevel, 32.dp, minPx = 96)
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                filterQuality = FilterQuality.High,
                modifier = Modifier.size(32.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            if (label != null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "${upgrade.name} · Nv. ${upgrade.fromLevel} → ${upgrade.toLevel}",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${Countdown.text(upgrade.seconds, dayUnit)} · ${formatCompactCost(upgrade.cost, upgrade.resource)}",
                style = MaterialTheme.typography.labelSmall,
                color = resourceAccentColor(upgrade.resource),
            )
        }
        ReasonChip(reason = upgrade.reason)
    }
}

@Composable
private fun ReasonChip(reason: RoadmapReason) {
    val (resId, color) = when (reason) {
        RoadmapReason.PINNED -> R.string.roadmap_reason_pinned to TavernGoldLight
        RoadmapReason.HERO_SLOT -> R.string.roadmap_reason_hero to Color(0xFFFFB74D)
        RoadmapReason.NEW_OR_LOW -> R.string.roadmap_reason_new_low to Color(0xFF4FC3F7)
        RoadmapReason.OFFENSE_CORE -> R.string.roadmap_reason_offense to TavernGreenLight
        RoadmapReason.HEAVY_DEFENSE -> R.string.roadmap_reason_heavy to Color(0xFFEF9A9A)
        RoadmapReason.GUARDIAN -> R.string.roadmap_reason_guardian to Color(0xFFCE93D8)
        RoadmapReason.CATCH_UP_GAP -> R.string.roadmap_reason_catch_up to Color(0xFF81D4FA)
        RoadmapReason.STORAGE_FARM -> R.string.roadmap_reason_storage to Color(0xFFFFE082)
        RoadmapReason.BALANCED_STEP -> R.string.roadmap_reason_balanced to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val shape = RoundedCornerShape(6.dp)
    Text(
        text = stringResource(resId),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = color,
        modifier = Modifier
            .clip(shape)
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.45f), shape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

@Composable
private fun LabRoadmapCard(lab: LabRoadmap, dayUnit: String) {
    TavernStoneCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ClashOutlinedText(
                text = stringResource(R.string.roadmap_lab_title),
                fontSize = 16.sp,
                color = TavernGoldLight,
                strokeWidth = 4f,
            )
            if (lab.assistantLevel > 0) {
                Text(
                    text = stringResource(R.string.roadmap_assistant_chip, lab.assistantLevel, lab.assistantLevel),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (lab.assistantLinked) TavernGreenLight else TavernGoldLight,
                )
            }
        }

        if (lab.activeJobId != null && lab.activeJobName != null && lab.activeRemainingSec != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val bmp = rememberGameIcon(lab.activeJobId, lab.activeTargetLevel, 34.dp, minPx = 100)
                if (bmp != null) {
                    Image(bitmap = bmp, contentDescription = null, filterQuality = FilterQuality.High, modifier = Modifier.size(34.dp))
                }
                Text(
                    text = "${lab.activeJobName} · Nv. ${lab.activeTargetLevel ?: ""}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = Countdown.text(lab.activeRemainingSec, dayUnit),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = TavernGoldLight,
                )
            }
        } else {
            Text(
                text = stringResource(R.string.roadmap_lab_idle),
                style = MaterialTheme.typography.bodySmall,
                color = TavernGoldLight,
            )
        }

        if (lab.nextResearch.isNotEmpty()) {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            )
            Text(
                text = stringResource(R.string.roadmap_lab_next),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                lab.nextResearch.forEach { item ->
                    PlannedUpgradeRow(label = null, upgrade = item, dayUnit = dayUnit)
                }
            }
        }
    }
}

@Composable
private fun HelperImpactCard(
    apprentice: HelperImpactSummary,
    labAssistant: HelperImpactSummary,
    dayUnit: String,
) {
    val view = LocalView.current
    var selectedTab by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    var expanded by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val active = if (selectedTab == 0) apprentice else labAssistant

    TavernStoneCard {
        ClashOutlinedText(
            text = stringResource(R.string.roadmap_helper_impact_title),
            fontSize = 16.sp,
            color = TavernGoldLight,
            strokeWidth = 4f,
        )
        Text(
            text = stringResource(R.string.roadmap_helper_impact_sub),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TavernFilterPill(
                label = stringResource(R.string.roadmap_helper_tab_apprentice, apprentice.currentLevel, apprentice.maxLevel),
                selected = selectedTab == 0,
                onClick = {
                    Haptics.tap(view)
                    selectedTab = 0
                },
                modifier = Modifier.weight(1f),
            )
            TavernFilterPill(
                label = stringResource(R.string.roadmap_helper_tab_lab, labAssistant.currentLevel, labAssistant.maxLevel),
                selected = selectedTab == 1,
                onClick = {
                    Haptics.tap(view)
                    selectedTab = 1
                },
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ImpactMiniTile(
                label = stringResource(R.string.roadmap_helper_col_none),
                value = "${active.baseDaysNoHelper}$dayUnit",
                sub = null,
                accent = Color.White,
                modifier = Modifier.weight(1f),
            )
            val savedNow = (active.baseDaysNoHelper - active.currentDays).coerceAtLeast(0L)
            ImpactMiniTile(
                label = stringResource(R.string.roadmap_helper_col_current, active.currentLevel),
                value = "${active.currentDays}$dayUnit",
                sub = if (savedNow > 0L) stringResource(R.string.roadmap_helper_saved_days, savedNow.toInt(), dayUnit) else null,
                accent = TavernGoldLight,
                modifier = Modifier.weight(1f),
            )
            val savedMax = (active.baseDaysNoHelper - active.maxLevelDays).coerceAtLeast(0L)
            ImpactMiniTile(
                label = stringResource(R.string.roadmap_helper_col_max, active.maxLevel),
                value = "${active.maxLevelDays}$dayUnit",
                sub = if (savedMax > 0L) stringResource(R.string.roadmap_helper_saved_days, savedMax.toInt(), dayUnit) else null,
                accent = TavernGreenLight,
                modifier = Modifier.weight(1f),
            )
        }

        if (active.currentLevel < active.maxLevel && active.gemsToNextLevel != null) {
            val nextInfo = active.levels.getOrNull(active.currentLevel + 1)
            val gainDays = nextInfo?.deltaDaysFromPrev?.toInt() ?: 0
            Text(
                text = stringResource(
                    R.string.roadmap_helper_next_hint,
                    active.currentLevel + 1,
                    active.gemsToNextLevel,
                    gainDays,
                    dayUnit,
                    active.gemsToMax,
                ),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = TavernGoldLight,
            )
        } else {
            val savedMax = (active.baseDaysNoHelper - active.currentDays).coerceAtLeast(0L).toInt()
            Text(
                text = stringResource(R.string.roadmap_helper_maxed_hint, savedMax, dayUnit),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = TavernGreenLight,
            )
        }

        val toggleShape = RoundedCornerShape(8.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(toggleShape)
                .background(Color.Black.copy(alpha = 0.22f))
                .border(1.dp, TavernGold.copy(alpha = 0.4f), toggleShape)
                .clickable {
                    Haptics.tap(view)
                    expanded = !expanded
                }
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (expanded) stringResource(R.string.roadmap_helper_hide_table)
                else stringResource(R.string.roadmap_helper_show_table, active.maxLevel),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = TavernGoldLight,
            )
        }

        if (expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                active.levels.forEach { row ->
                    HelperLevelRow(
                        row = row,
                        isCurrent = row.level == active.currentLevel,
                        dayUnit = dayUnit,
                    )
                }
            }
        }
    }
}

@Composable
private fun ImpactMiniTile(
    label: String,
    value: String,
    sub: String?,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(9.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.26f))
            .border(1.dp, accent.copy(alpha = 0.45f), shape)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = accent, maxLines = 1)
        if (sub != null) {
            Text(sub, style = MaterialTheme.typography.labelSmall, color = TavernGreenLight, maxLines = 1)
        }
    }
}

@Composable
private fun HelperLevelRow(
    row: HelperLevelImpact,
    isCurrent: Boolean,
    dayUnit: String,
) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isCurrent) TavernGold.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.16f))
            .border(
                width = if (isCurrent) 1.2.dp else 0.7.dp,
                color = if (isCurrent) TavernGold else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                shape = shape,
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1.1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = stringResource(R.string.roadmap_helper_lvl_row, row.level),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (isCurrent) TavernGoldLight else Color.White,
                )
                if (isCurrent) {
                    Text(
                        text = stringResource(R.string.roadmap_helper_current_badge),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TavernGreenLight,
                    )
                }
            }
            Text(
                text = if (row.level == 0) "0h/23h" else stringResource(R.string.roadmap_helper_cycle_rate, row.hoursSavedPerCycle),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            Text(
                text = "${row.totalDays}$dayUnit",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
            )
            if (row.level > 0) {
                Text(
                    text = "−${row.savedVsZeroDays}$dayUnit (−${row.deltaDaysFromPrev}$dayUnit)",
                    style = MaterialTheme.typography.labelSmall,
                    color = TavernGreenLight,
                    maxLines = 1,
                )
            }
        }

        when {
            row.level == 0 -> Text(
                text = "—",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = TavernGoldLight,
                modifier = Modifier.weight(0.75f),
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )
            row.stepGemCost == 0 -> Text(
                text = stringResource(R.string.roadmap_helper_free),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = TavernGreenLight,
                modifier = Modifier.weight(0.75f),
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )
            else -> Box(Modifier.weight(0.75f), contentAlignment = Alignment.CenterEnd) {
                GemCostBadge(row.stepGemCost)
            }
        }
    }
}

@Composable
private fun RoadmapRulesCard(rules: List<RoadmapRule>, dayUnit: String) {
    TavernStoneCard {
        ClashOutlinedText(
            text = stringResource(R.string.roadmap_rules_title),
            fontSize = 16.sp,
            color = TavernGoldLight,
            strokeWidth = 4f,
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rules.forEachIndexed { index, rule ->
                val (title, body) = when (rule) {
                    is RoadmapRule.HeroAllocationRule -> {
                        val t = stringResource(R.string.roadmap_rule_heroes_title)
                        val b = if (rule.heroSlots == 0) {
                            stringResource(R.string.roadmap_rule_heroes_zero)
                        } else {
                            stringResource(
                                R.string.roadmap_rule_heroes_body,
                                rule.heroSlots,
                                rule.heroNames.joinToString(", ").ifBlank { "-" },
                            )
                        }
                        t to b
                    }
                    is RoadmapRule.ApprenticeFocusRule -> {
                        val t = stringResource(R.string.roadmap_rule_apprentice_title, rule.level, rule.level)
                        val b = stringResource(
                            R.string.roadmap_rule_apprentice_body,
                            rule.activeName ?: "-",
                            rule.nextTargetName ?: "-",
                            rule.nextTargetMax ?: 0,
                        )
                        t to b
                    }
                    is RoadmapRule.WallOverflowRule -> {
                        val t = stringResource(R.string.roadmap_rule_walls_title)
                        val b = stringResource(
                            R.string.roadmap_rule_walls_body,
                            rule.count,
                            rule.level,
                            formatCompactCost(rule.unitCost, 3),
                        )
                        t to b
                    }
                    is RoadmapRule.MagicItemsRule -> {
                        val t = stringResource(R.string.roadmap_rule_magic_title)
                        val heroTxt = if (rule.topHeroName != null && rule.topHeroLevel != null && rule.topHeroSec != null) {
                            "${rule.topHeroName} Nv.${rule.topHeroLevel} (${Countdown.text(rule.topHeroSec, dayUnit)})"
                        } else "-"
                        val bldTxt = if (rule.topBuildingName != null && rule.topBuildingLevel != null && rule.topBuildingSec != null) {
                            "${rule.topBuildingName} Nv.${rule.topBuildingLevel} (${Countdown.text(rule.topBuildingSec, dayUnit)})"
                        } else "-"
                        val b = stringResource(R.string.roadmap_rule_magic_body, heroTxt, rule.hammerBreakEvenDays, bldTxt)
                        t to b
                    }
                    is RoadmapRule.CwlCautionRule -> {
                        val t = stringResource(R.string.roadmap_rule_cwl_title)
                        val b = if (rule.activeNow) {
                            stringResource(R.string.roadmap_rule_cwl_active)
                        } else {
                            stringResource(R.string.roadmap_rule_cwl_soon, rule.daysAway)
                        }
                        t to b
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = "${index + 1}.",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TavernGoldLight,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun formatCompactCost(cost: Long, resource: Int): String {
    val num = when {
        cost >= 1_000_000L -> String.format("%.1fM", cost / 1_000_000.0)
        cost >= 1_000L -> "${cost / 1_000L}K"
        else -> cost.toString()
    }
    val unit = when (resource) {
        0 -> "Ouro"
        1 -> "Elixir"
        2 -> "Dark"
        3 -> "Ouro/Elixir"
        else -> ""
    }
    return if (unit.isEmpty()) num else "$num $unit"
}

private fun resourceAccentColor(resource: Int): Color = when (resource) {
    0 -> Color(0xFFFFD54F)
    1 -> Color(0xFFF48FB1)
    2 -> Color(0xFFB39DDB)
    else -> Color(0xFFE0E0E0)
}
