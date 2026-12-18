package com.snkb.chieftimer.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.BuilderScheduler
import com.snkb.chieftimer.core.DurationFormat
import com.snkb.chieftimer.core.GemCost
import com.snkb.chieftimer.core.GoldPassReduction
import com.snkb.chieftimer.core.Job
import com.snkb.chieftimer.core.MaxData
import com.snkb.chieftimer.core.MaxStep
import com.snkb.chieftimer.core.NameMap
import com.snkb.chieftimer.core.RoadItem
import com.snkb.chieftimer.core.RoadToMax
import com.snkb.chieftimer.core.RoadTotals
import com.snkb.chieftimer.core.VillageExport
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGoldLight
import com.snkb.chieftimer.ui.theme.TavernGreenLight
import java.util.Locale

private val NinjaGoldText = Color(0xFFFFC82C)
private val NinjaGemText = Color(0xFF7ED321)

private val RESEARCH_TABS = setOf(
    StatusTab.GUARDIANS,
    StatusTab.TROOPS,
    StatusTab.SPELLS,
    StatusTab.DARK_TROOPS,
    StatusTab.SIEGES,
    StatusTab.SQUADS,
    StatusTab.PETS,
)
private val BUILDER_TABS = setOf(
    StatusTab.DEFENSES,
    StatusTab.GUARDIANS,
    StatusTab.TRAPS,
    StatusTab.ARMY,
    StatusTab.RESOURCES,
    StatusTab.HEROES,
)
private val MAX_THREE_BUILDER_TABS = setOf(StatusTab.GUARDIANS, StatusTab.ARMY)
private val FLOOR_ONE_GROUPS = setOf('l', 'x', 'm', 'e')
private val TRAILING_ZEROS = Regex("\\.?0+$")

@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.statusCategoryItems(
    tab: StatusTab,
    road: RoadToMax,
    data: MaxData,
    export: VillageExport,
    names: NameMap,
    gp: GoldPassReduction,
    units: DurationFormat.Units,
    nowSec: Long,
    defaultBuilders: Int,
    subtractActive: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    hideMaxed: Boolean,
    onToggleHideMaxed: () -> Unit,
    hideSupercharges: Boolean,
    onToggleHideSupercharges: () -> Unit,
) {
    val isResearchTab = tab in RESEARCH_TABS
    val supportsBuilders = tab in BUILDER_TABS
    val maxBuildersForTab = if (tab in MAX_THREE_BUILDER_TABS) 3 else 6
    val factor = if (isResearchTab) gp.effectiveFactor(gp.researchPercent) else gp.effectiveFactor(gp.builderPercent)
    val boostPct = if (isResearchTab) gp.effectivePercent(gp.researchPercent) else gp.effectivePercent(gp.builderPercent)

    val allItems = when (tab) {
        StatusTab.DEFENSES -> road.items.filter { it.group == 'd' }
        StatusTab.GUARDIANS -> road.items.filter { it.group == 'g' }
        StatusTab.TRAPS -> road.items.filter { it.group == 't' }
        StatusTab.ARMY -> road.items.filter { it.group == 'b' && it.subGroup == 'a' }
        StatusTab.RESOURCES -> road.items.filter { it.group == 'b' && it.subGroup == 'r' }
        StatusTab.TROOPS -> road.items.filter { it.group == 'l' && it.subGroup == 'l' }
        StatusTab.SPELLS -> road.items.filter { it.group == 'x' }
        StatusTab.DARK_TROOPS -> road.items.filter { it.group == 'l' && it.subGroup == 'k' }
        StatusTab.SIEGES -> road.items.filter { it.group == 'm' }
        StatusTab.SQUADS -> road.items.filter { it.group == 'l' && it.subGroup == 's' }
        StatusTab.HEROES -> road.items.filter { it.group == 'h' }
        StatusTab.PETS -> road.items.filter { it.group == 'p' }
        else -> emptyList()
    }
    val hasSupercharges = allItems.any { it.superchargeMax > 0 }

    item(key = "cat_controls_${tab.name}", contentType = "cat_controls") {
        val pal = LocalChiefPalette.current
        var catBuilders by rememberSaveable(export.tag, tab.name) { mutableIntStateOf(defaultBuilders.coerceIn(1, maxBuildersForTab)) }
        var catGoblin by rememberSaveable(export.tag, tab.name) { mutableStateOf(false) }

        val remTotals = remember(allItems, factor) {
            allItems.fold(RoadTotals()) { acc, it -> acc + it.remainingCost.scaledFactor(factor) }
        }
        val scTotals = remember(allItems, data, factor, road.targetTownHall) {
            var t = RoadTotals()
            for (item in allItems) {
                val scSteps = data.items[item.id]?.superchargeSteps?.filter { it.townHall <= road.targetTownHall }.orEmpty()
                if (scSteps.isEmpty()) continue
                for (copyIdx in 0 until item.count) {
                    val scLvl = item.superchargeLevels.getOrNull(copyIdx) ?: 0
                    for (i in scLvl until scSteps.size) t = t.add(scSteps[i])
                }
            }
            t.scaledFactor(factor)
        }

        TavernStoneCard(verticalSpacing = 4.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ClashOutlinedText(
                    text = stringResource(tab.labelRes),
                    fontSize = 18.sp,
                    color = pal.accent,
                    strokeWidth = 4.5f,
                )
                if (boostPct > 0) {
                    Text(
                        text = stringResource(if (isResearchTab) R.string.status_boost_research else R.string.status_boost_builder, boostPct),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TavernGreenLight,
                    )
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.road_search_hint)) },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = pal.cardBot,
                    unfocusedContainerColor = pal.barTrackBg,
                    focusedBorderColor = pal.accent,
                    unfocusedBorderColor = pal.cardBorder,
                ),
            )
            val pillScroll = rememberScrollState()
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalFadingEdge(pillScroll)
                    .horizontalScroll(pillScroll),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TavernFilterPill(
                    label = stringResource(R.string.road_filter_hide_maxed),
                    selected = hideMaxed,
                    onClick = onToggleHideMaxed,
                )
                if (hasSupercharges) {
                    TavernFilterPill(
                        label = stringResource(R.string.road_hide_supercharges),
                        selected = hideSupercharges,
                        onClick = onToggleHideSupercharges,
                    )
                }
            }

            HorizontalDivider(color = pal.barTrackRim.copy(alpha = 0.55f))
            Text(
                text = stringResource(R.string.status_remaining_title),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = TavernGoldLight,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                RoadCostChip(R.drawable.road_gold, remTotals.gold)
                RoadCostChip(R.drawable.road_elixir, remTotals.elixir)
                RoadCostChip(R.drawable.road_dark_elixir, remTotals.darkElixir)
            }
            if (supportsBuilders) {
                val sched = remember(allItems, data, catBuilders, catGoblin, factor, export, subtractActive) {
                    val (chains, cap) = BuilderScheduler.chainsForItems(
                        items = allItems,
                        data = data,
                        nameLookup = { names.name(it.id).takeUnless { n -> n.startsWith("#") } ?: it.name.orEmpty() },
                        factor = factor,
                        export = export,
                        now = nowSec,
                        subtractActiveTimers = subtractActive,
                    )
                    BuilderScheduler.schedule(chains, catBuilders, catGoblin, cap)
                }
                BuilderSelectorRow(
                    selected = catBuilders,
                    includeGoblin = catGoblin,
                    onSelect = { catBuilders = it },
                    onToggleGoblin = { catGoblin = !catGoblin },
                    maxBuilders = maxBuildersForTab,
                )
                Text(
                    text = stringResource(
                        R.string.status_with_builders,
                        sched.effectiveBuilders,
                        DurationFormat.formatStats(sched.makespanSeconds, units),
                    ) + " · ${sched.balancePercent.toInt()}%",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = pal.accentLight,
                )
                for (bn in sched.bottlenecks.take(2)) {
                    Text(
                        text = "⚠ ${bn.label} (${bn.levelsLeft} · ${DurationFormat.formatCompact(bn.totalSeconds, units)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = TavernGoldLight,
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.status_total_time_line, DurationFormat.formatCompact(remTotals.seconds, units)),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = pal.accentLight,
                )
            }

            if (hasSupercharges && !hideSupercharges && scTotals.seconds > 0L) {
                HorizontalDivider(color = pal.barTrackRim.copy(alpha = 0.55f))
                Text(
                    text = "⚡ " + stringResource(R.string.road_supercharge),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = TavernGoldLight,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    RoadCostChip(R.drawable.road_gold, scTotals.gold)
                    RoadCostChip(R.drawable.road_dark_elixir, scTotals.darkElixir)
                }
                val scSched = remember(allItems, data, catBuilders, catGoblin, factor, export, subtractActive) {
                    val (chains, cap) = BuilderScheduler.chainsForItems(
                        items = allItems.filter { it.superchargeMax > 0 },
                        data = data,
                        nameLookup = { names.name(it.id).takeUnless { n -> n.startsWith("#") } ?: it.name.orEmpty() },
                        factor = factor,
                        export = export,
                        now = nowSec,
                        subtractActiveTimers = subtractActive,
                        includeSupercharge = true,
                        superchargeOnly = true,
                    )
                    BuilderScheduler.schedule(chains, catBuilders, catGoblin, cap)
                }
                Text(
                    text = stringResource(
                        R.string.status_with_builders,
                        scSched.effectiveBuilders,
                        DurationFormat.formatStats(scSched.makespanSeconds, units),
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = pal.accentLight,
                )
            }
        }
    }

    val q = query.trim()
    val visibleItems = allItems.filter { item ->
        val title = names.name(item.id).takeUnless { it.startsWith("#") } ?: item.name.orEmpty()
        val matchQ = q.isEmpty() || title.contains(q, ignoreCase = true)
        val matchMax = !hideMaxed || !item.maxed || (!hideSupercharges && item.superchargeLevelsLeft > 0)
        matchQ && matchMax
    }
    items(items = visibleItems, key = { "cat_${tab.name}_${it.id}" }, contentType = { "cat_item" }) { item ->
        DetailedItemGroupCard(
            item = item,
            data = data,
            export = export,
            names = names,
            factor = factor,
            units = units,
            nowSec = nowSec,
            targetTownHall = road.targetTownHall,
            hideMaxed = hideMaxed,
            hideSupercharges = hideSupercharges,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailedItemGroupCard(
    item: RoadItem,
    data: MaxData,
    export: VillageExport,
    names: NameMap,
    factor: Double,
    units: DurationFormat.Units,
    nowSec: Long,
    targetTownHall: Int,
    hideMaxed: Boolean,
    hideSupercharges: Boolean,
) {
    val pal = LocalChiefPalette.current
    val def = data.items[item.id] ?: return
    val steps = def.steps
    val scSteps = remember(def, targetTownHall) { def.superchargeSteps.filter { it.townHall <= targetTownHall } }
    val floor = if (item.group in FLOOR_ONE_GROUPS) 1 else 0
    val itemTitle = remember(item.id, item.name, names) {
        names.name(item.id).takeUnless { it.startsWith("#") } ?: item.name ?: "#${item.id}"
    }
    val groupIcon = rememberGameIcon(item.id, item.lowest.coerceAtLeast(1), 42.dp, minPx = 112)
    val elapsed = (nowSec - export.timestamp).coerceAtLeast(0L)
    val activeByCopy = remember(export, item.id, item.levels, floor, nowSec) {
        val pool = HashMap<Int, ArrayDeque<Job>>()
        for (job in export.jobs) {
            if (job.dataId == item.id && !job.isSupercharge && job.remainingAtT0 > elapsed) {
                pool.getOrPut(job.currentLevel) { ArrayDeque() }.addLast(job)
            }
        }
        item.levels.map { lvl ->
            val eff = lvl.coerceAtLeast(floor)
            pool[eff]?.removeFirstOrNull()
        }
    }

    val groupTotals = remember(item, factor) {
        item.remainingCost.scaledFactor(factor)
    }

    TavernStoneCard {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TavernIconFrame(size = 46.dp) {
                if (groupIcon != null) {
                    Image(groupIcon, contentDescription = null, filterQuality = FilterQuality.High, modifier = Modifier.size(36.dp))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ClashOutlinedText(
                        text = itemTitle,
                        fontSize = 16.sp,
                        color = Color.White,
                        strokeWidth = 4.2f,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (item.depletesSoon) {
                        Text(
                            text = stringResource(R.string.status_depletes_soon),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 9.5.sp),
                            color = Color(0xFFFFD54F),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF4E2A00))
                                .border(1.dp, Color(0xFFFFB300), RoundedCornerShape(6.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
                if (item.prodBuildingLevel != null && item.levels.all { it == 0 }) {
                    Text(
                        text = stringResource(R.string.status_requires_unlock, item.prodBuildingLevel),
                        style = MaterialTheme.typography.labelSmall,
                        color = TavernGoldLight,
                    )
                }
                if (item.levelsLeft == 0) {
                    Text(
                        text = stringResource(R.string.status_fully_upgraded),
                        style = MaterialTheme.typography.bodySmall,
                        color = TavernGreenLight,
                    )
                } else {
                    val primaryRes = def.resourceCode
                    val resDrawable = resourceDrawable(primaryRes)
                    val totalCostVal = groupTotals.gold + groupTotals.elixir + groupTotals.darkElixir
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "${item.levelsLeft} ×",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (resDrawable != null && totalCostVal > 0L) {
                            Image(painterResource(resDrawable), contentDescription = null, modifier = Modifier.size(13.dp))
                        }
                        Text(
                            text = compactNinja(totalCostVal),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = NinjaGoldText,
                        )
                        Text(
                            text = "· ${DurationFormat.formatStats(groupTotals.seconds, units)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = pal.accentLight,
                        )
                    }
                }
            }
        }

        // Individual instance rows (#1, #2, #3...)
        for ((copyIdx, lvl) in item.levels.withIndex()) {
            val activeJob: Job? = activeByCopy.getOrNull(copyIdx)
            val effectiveLvl = lvl.coerceAtLeast(floor)
            val scOwned = item.superchargeLevels.getOrNull(copyIdx) ?: 0
            val copyAllDone = activeJob == null && effectiveLvl >= item.maxLevel && (hideSupercharges || scOwned >= scSteps.size)
            if (hideMaxed && copyAllDone) continue
            val copyIcon = if (effectiveLvl.coerceAtLeast(1) == item.lowest.coerceAtLeast(1)) {
                groupIcon
            } else {
                rememberGameIcon(item.id, effectiveLvl.coerceAtLeast(1), 24.dp, minPx = 72)
            }

            HorizontalDivider(
                color = pal.barTrackRim.copy(alpha = 0.35f),
                modifier = Modifier.padding(vertical = 2.dp),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (copyIdx % 2 == 1) Color.White.copy(alpha = 0.03f) else Color.Transparent)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (copyIcon != null) {
                        Image(copyIcon, contentDescription = null, filterQuality = FilterQuality.High, modifier = Modifier.size(22.dp))
                    }
                    Text(
                        text = if (item.count > 1) "$itemTitle #${copyIdx + 1}" else itemTitle,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "$effectiveLvl/${item.maxLevel}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (effectiveLvl >= item.maxLevel) TavernGreenLight else Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(pal.barTrackBg)
                            .border(1.dp, pal.cardBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }

                // Active upgrade bar matching Clash Ninja's Multi-Archer Tower screenshot
                if (activeJob != null) {
                    val rem = (activeJob.remainingAtT0 - elapsed).coerceAtLeast(0L)
                    val fullRaw = steps.getOrNull(activeJob.currentLevel)?.seconds ?: 0L
                    val fullReduced = Math.round(fullRaw * factor).coerceAtLeast(rem.coerceAtLeast(1L))
                    val pct = if (fullReduced > 0L) ((fullReduced - rem).toFloat() / fullReduced).coerceIn(0f, 1f) else 0f
                    val gems = GemCost.forSeconds(rem)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(18.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF3A414D)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .fillMaxHeight()
                                    .fillMaxWidth(pct.coerceAtLeast(0.02f))
                                    .background(Brush.horizontalGradient(listOf(Color(0xFF3B82F6), Color(0xFF60A5FA)))),
                            )
                            Text(
                                text = "${(pct * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    shadow = Shadow(color = Color(0xCC000000), offset = Offset(0f, 1f), blurRadius = 2f),
                                ),
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        ) {
                            Text(
                                text = "↑ ${activeJob.targetLevel} ${stringResource(R.string.status_upgrade_complete, DurationFormat.formatStep(rem, units))}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                            GemCostBadge(gems)
                        }
                        Text(
                            text = DurationFormat.formatEta(nowSec + rem),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(
                        color = pal.barTrackRim.copy(alpha = 0.3f),
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }

                val startIdx = if (activeJob != null) (effectiveLvl + 1).coerceAtLeast(floor) else effectiveLvl
                if (startIdx < item.maxLevel) {
                    val (remainingList, scaledRow, rowCost) = remember(startIdx, item.maxLevel, steps, factor) {
                        val list = (startIdx until item.maxLevel).mapNotNull { idx ->
                            steps.getOrNull(idx)?.let { (idx + 1) to it }
                        }
                        var rt = RoadTotals()
                        for ((_, st) in list) rt = rt.add(st)
                        val sr = rt.scaledFactor(factor)
                        Triple(list, sr, sr.gold + sr.elixir + sr.darkElixir)
                    }
                    UpgradeStepsGrid(
                        steps = remainingList,
                        factor = factor,
                        units = units,
                        subtotalCount = remainingList.size,
                        subtotalCost = rowCost,
                        subtotalResource = def.resourceCode,
                        subtotalSeconds = scaledRow.seconds,
                    )
                } else if (activeJob == null) {
                    Text(
                        text = "✓ " + stringResource(R.string.status_fully_upgraded),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TavernGreenLight,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Supercharge inline row
                if (!hideSupercharges && scSteps.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for ((scIdx, st) in scSteps.withIndex()) {
                            val done = scIdx < scOwned
                            val c = Math.round(st.cost * factor)
                            val t = Math.round(st.seconds * factor)
                            val scIcon = resourceDrawable(st.resource)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(pal.barTrackBg)
                                    .padding(horizontal = 7.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "⚡ ${scIdx + 1}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (done) TavernGreenLight else TavernGoldLight,
                                )
                                if (done) {
                                    Text("✓", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = TavernGreenLight)
                                } else {
                                    if (scIcon != null) {
                                        Image(painterResource(scIcon), contentDescription = null, modifier = Modifier.size(12.dp))
                                    }
                                    Text(
                                        text = compactNinja(c),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = NinjaGoldText,
                                    )
                                    Text(
                                        text = DurationFormat.formatStep(t, units),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFE2E8F0),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
internal fun UpgradeStepsGrid(
    steps: List<Pair<Int, MaxStep>>,
    factor: Double,
    units: DurationFormat.Units,
    subtotalCount: Int,
    subtotalCost: Long,
    subtotalResource: Int,
    subtotalSeconds: Long,
) {
    val pal = LocalChiefPalette.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (pair in steps.chunked(2)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UpgradeStepCellRow(pair[0].first, pair[0].second, factor, units, Modifier.weight(1f))
                if (pair.size > 1) {
                    UpgradeStepCellRow(pair[1].first, pair[1].second, factor, units, Modifier.weight(1f))
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
        if (subtotalCount > 1) {
            val subIcon = resourceDrawable(subtotalResource)
            val lvlWord = stringResource(R.string.status_subtotal_levels, subtotalCount)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(pal.barTrackBg)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$lvlWord  -  ",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFE2E8F0),
                )
                if (subIcon != null) {
                    Image(painterResource(subIcon), contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.size(3.dp))
                }
                Text(
                    text = compactNinja(subtotalCost),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    color = NinjaGoldText,
                )
                Text(
                    text = "  -  ${DurationFormat.formatStep(subtotalSeconds, units)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = Color(0xFFE2E8F0),
                )
            }
        }
    }
}

@Composable
private fun UpgradeStepCellRow(
    level: Int,
    step: MaxStep,
    factor: Double,
    units: DurationFormat.Units,
    modifier: Modifier = Modifier,
) {
    val cost = Math.round(step.cost * factor)
    val sec = Math.round(step.seconds * factor)
    val resIcon = resourceDrawable(step.resource)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (resIcon != null) {
            Image(painterResource(resIcon), contentDescription = null, modifier = Modifier.size(13.dp))
        }
        Text(
            text = stringResource(R.string.status_lvl_short, level) + ":",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
            color = Color(0xFFCBD5E1),
            maxLines = 1,
            softWrap = false,
        )
        Text(
            text = compactNinja(cost),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = NinjaGoldText,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
        if (sec > 0L) {
            Text(
                text = DurationFormat.formatStep(sec, units),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = Color(0xFFE2E8F0),
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(min = 34.dp),
            )
        }
    }
}

@Composable
internal fun GemCostBadge(gems: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.road_gem),
            contentDescription = null,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = "$gems",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = NinjaGemText,
        )
    }
}

/** Formats numbers like Clash Ninja (`224.96M`, `74.56M`, `3.2M`, `4M`, `7.38B`, `176K`). */
internal fun compactNinja(n: Long): String {
    fun fmt(value: Double, suffix: String): String {
        val rounded = Math.round(value * 100.0) / 100.0
        val s = String.format(Locale.US, "%.2f", rounded).replace(TRAILING_ZEROS, "")
        return "$s$suffix"
    }
    return when {
        n >= 999_995_000L -> fmt(n / 1e9, "B")
        n >= 999_995L -> fmt(n / 1e6, "M")
        n >= 1_000L -> fmt(n / 1e3, "K")
        else -> n.toString()
    }
}

@DrawableRes
internal fun resourceDrawable(resource: Int): Int? = when (resource) {
    0, 3, 4 -> R.drawable.road_gold
    1, 5 -> R.drawable.road_elixir
    2 -> R.drawable.road_dark_elixir
    else -> null
}
