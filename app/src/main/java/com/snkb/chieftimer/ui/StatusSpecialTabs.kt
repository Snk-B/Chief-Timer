package com.snkb.chieftimer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.BuilderScheduler
import com.snkb.chieftimer.core.DurationFormat
import com.snkb.chieftimer.core.GemCost
import com.snkb.chieftimer.core.GoldPassReduction
import com.snkb.chieftimer.core.MaxData
import com.snkb.chieftimer.core.RoadItem
import com.snkb.chieftimer.core.RoadToMax
import com.snkb.chieftimer.core.RoadTotals
import com.snkb.chieftimer.core.VillageExport
import com.snkb.chieftimer.core.NameMap
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGoldLight
import com.snkb.chieftimer.ui.theme.TavernGreenLight

@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.statusCraftedItems(
    road: RoadToMax,
    data: MaxData,
    export: VillageExport,
    names: NameMap,
    gp: GoldPassReduction,
    units: DurationFormat.Units,
    nowSec: Long,
    dayUnit: String,
    subtractActive: Boolean,
) {
    val craftedModules = road.items.filter { it.group == 'c' }
    val byDefense = craftedModules.groupBy { it.parentName ?: "Crafted Defense" }.toList()
    val factor = gp.effectiveFactor(gp.builderPercent)

    item(key = "crafted_summary", contentType = "crafted_summary") {
        val pal = LocalChiefPalette.current
        var cBuilders by rememberSaveable(export.tag) { mutableIntStateOf(3) }
        var cGoblin by rememberSaveable(export.tag) { mutableStateOf(false) }
        val sched = remember(craftedModules, data, cBuilders, cGoblin, factor, export, subtractActive) {
            val (chains, cap) = BuilderScheduler.chainsForItems(
                items = craftedModules,
                data = data,
                nameLookup = { names.name(it.id).takeUnless { n -> n.startsWith("#") } ?: it.name.orEmpty() },
                factor = factor,
                export = export,
                now = nowSec,
                subtractActiveTimers = subtractActive,
            )
            BuilderScheduler.schedule(chains, cBuilders, cGoblin, cap)
        }
        TavernStoneCard(verticalSpacing = 4.dp) {
            ClashOutlinedText(
                text = stringResource(R.string.road_crafted),
                fontSize = 18.sp,
                color = pal.accent,
                strokeWidth = 4.5f,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                RoadCostChip(R.drawable.road_gold, road.crafted.gold)
                RoadCostChip(R.drawable.road_elixir, road.crafted.elixir)
                RoadCostChip(R.drawable.road_dark_elixir, road.crafted.darkElixir)
            }
            BuilderSelectorRow(
                selected = cBuilders,
                includeGoblin = cGoblin,
                onSelect = { cBuilders = it },
                onToggleGoblin = { cGoblin = !cGoblin },
                maxBuilders = 3,
            )
            Text(
                text = stringResource(R.string.status_with_builders, sched.effectiveBuilders, DurationFormat.formatStats(sched.makespanSeconds, units)),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = pal.accentLight,
            )
        }
    }

    items(items = byDefense, key = { "crafted_def_${it.first}" }) { (defName, modules) ->
        val pal = LocalChiefPalette.current
        val elapsed = (nowSec - export.timestamp).coerceAtLeast(0L)
        val totalLvl = modules.sumOf { it.lowest }
        TavernStoneCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ClashOutlinedText(text = defName, fontSize = 17.sp, color = Color.White, strokeWidth = 4.2f)
                Text(
                    text = stringResource(R.string.status_lvl_short, totalLvl),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = TavernGoldLight,
                )
            }
            for (mod in modules) {
                val steps = data.items[mod.id]?.steps.orEmpty()
                val modTitle = craftedItemTitle(mod, names)
                val lvl = mod.lowest
                val activeJob = export.jobs.firstOrNull { it.dataId == mod.id && it.remainingAtT0 > elapsed }
                HorizontalDivider(color = pal.barTrackRim.copy(alpha = 0.45f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(modTitle, style = MaterialTheme.typography.titleSmall, color = Color.White)
                    Text("$lvl/${mod.maxLevel}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = pal.accentLight)
                }
                if (activeJob != null) {
                    val rem = (activeJob.remainingAtT0 - elapsed).coerceAtLeast(0L)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.status_active_upgrade, activeJob.targetLevel, DurationFormat.formatStep(rem, units)),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TavernGreenLight,
                        )
                        GemCostBadge(GemCost.forSeconds(rem))
                    }
                }
                val startIdx = if (activeJob != null) lvl + 1 else lvl
                if (startIdx < mod.maxLevel) {
                    val modList = (startIdx until mod.maxLevel).mapNotNull { idx ->
                        steps.getOrNull(idx)?.let { (idx + 1) to it }
                    }
                    var modTotals = RoadTotals()
                    for ((_, st) in modList) modTotals = modTotals.add(st)
                    val scaled = modTotals.scaledFactor(factor)
                    val costVal = scaled.gold + scaled.elixir + scaled.darkElixir
                    UpgradeStepsGrid(
                        steps = modList,
                        factor = factor,
                        units = units,
                        subtotalCount = modList.size,
                        subtotalCost = costVal,
                        subtotalResource = steps.getOrNull(startIdx)?.resource ?: 0,
                        subtotalSeconds = scaled.seconds,
                    )
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.statusEquipmentItems(
    road: RoadToMax,
    data: MaxData,
    names: NameMap,
    accountTag: String = "",
) {
    val allEquip = road.items.filter { it.group == 'e' }
    val byHero = allEquip.groupBy { it.heroName ?: "Hero" }.toList()

    item(key = "equip_summary") {
        val pal = LocalChiefPalette.current
        TavernStoneCard(verticalSpacing = 4.dp) {
            ClashOutlinedText(
                text = stringResource(R.string.road_equipment),
                fontSize = 18.sp,
                color = pal.accent,
                strokeWidth = 4.5f,
            )
            Text(
                text = stringResource(R.string.status_remaining_title),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = TavernGoldLight,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                RoadOreChips(road.equipment)
            }
        }
    }

    items(items = byHero, key = { "equip_hero_${it.first}" }) { (heroName, list) ->
        val pal = LocalChiefPalette.current
        TavernStoneCard(verticalSpacing = 4.dp) {
            ClashOutlinedText(text = heroName, fontSize = 17.sp, color = TavernGoldLight, strokeWidth = 4.2f)
            for (eq in list) {
                val steps = data.items[eq.id]?.steps.orEmpty()
                val title = names.name(eq.id).takeUnless { it.startsWith("#") } ?: eq.name ?: "#${eq.id}"
                val icon = rememberGameIcon(eq.id, eq.lowest.coerceAtLeast(1), 34.dp, minPx = 96)
                val lvl = eq.lowest
                val effectiveLvl = lvl.coerceAtLeast(1)
                var expanded by rememberSaveable(accountTag, "eq_${eq.id}") { mutableStateOf(false) }
                val isEpic = eq.rarity.equals("Epic", ignoreCase = true)
                val rarityColor = if (isEpic) Color(0xFFCE93D8) else Color(0xFF81D4FA)
                val nextStep = if (effectiveLvl < eq.maxLevel) steps.getOrNull(effectiveLvl) else null

                HorizontalDivider(color = pal.barTrackRim.copy(alpha = 0.45f))
                Column(
                    modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (icon != null) {
                            Image(icon, contentDescription = null, filterQuality = FilterQuality.High, modifier = Modifier.size(32.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                            if (!eq.rarity.isNullOrBlank()) {
                                Text(eq.rarity, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = rarityColor)
                            }
                        }
                        Text(
                            text = "$lvl/${eq.maxLevel}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (eq.maxed) TavernGreenLight else TavernGoldLight,
                        )
                    }
                    if (lvl == 0) {
                        Text(
                            text = stringResource(R.string.status_equip_unowned),
                            style = MaterialTheme.typography.labelSmall,
                            color = TavernGoldLight,
                        )
                    }
                    if (nextStep != null) {
                        Text(
                            text = stringResource(R.string.status_equip_next, effectiveLvl + 1) + ": " + formatOreLine(nextStep.cost, nextStep.glowyOre, nextStep.starryOre),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val left = eq.remainingCost
                        Text(
                            text = "${eq.levelsLeft} lvls · ${formatOreLine(left.shinyOre, left.glowyOre, left.starryOre)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = pal.accentLight,
                        )
                    } else {
                        Text("✓ " + stringResource(R.string.status_fully_upgraded), style = MaterialTheme.typography.labelSmall, color = TavernGreenLight)
                    }
                    AnimatedVisibility(expanded && effectiveLvl < eq.maxLevel) {
                        Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (i in effectiveLvl until eq.maxLevel) {
                                val st = steps.getOrNull(i) ?: continue
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(stringResource(R.string.road_item_level_arrow, i, i + 1), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(formatOreLine(st.cost, st.glowyOre, st.starryOre), style = MaterialTheme.typography.labelSmall, color = pal.accentLight)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatOreLine(shiny: Long, glowy: Long, starry: Long): String = listOfNotNull(
    shiny.takeIf { it > 0 }?.let { "${compact(it)} Shiny" },
    glowy.takeIf { it > 0 }?.let { "${compact(it)} Glowy" },
    starry.takeIf { it > 0 }?.let { "${compact(it)} Starry" },
).joinToString(" · ")

@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.statusWallsItems(
    road: RoadToMax,
    data: MaxData,
    gp: GoldPassReduction,
) {
    val wallItem = road.items.firstOrNull { it.group == 'w' } ?: return
    val steps = data.items[wallItem.id]?.steps.orEmpty()
    val factor = gp.effectiveFactor(gp.builderPercent)

    item(key = "walls_full") {
        val pal = LocalChiefPalette.current
        val grouped = remember(wallItem) { wallItem.levels.groupingBy { it }.eachCount().toSortedMap() }
        val builtCount = remember(wallItem) { wallItem.levels.count { it > 0 } }
        val atOrAbove = remember(wallItem) {
            IntArray(wallItem.maxLevel + 2).apply {
                for (l in wallItem.levels) {
                    val clamped = l.coerceIn(0, wallItem.maxLevel)
                    for (t in 0..clamped) this[t]++
                }
            }
        }
        TavernStoneCard(verticalSpacing = 4.dp) {
            ClashOutlinedText(
                text = stringResource(R.string.road_walls),
                fontSize = 18.sp,
                color = pal.accent,
                strokeWidth = 4.5f,
            )
            Text(
                text = stringResource(R.string.status_walls_built, builtCount, wallItem.count),
                style = MaterialTheme.typography.bodySmall,
                color = TavernGreenLight,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                RoadCostChip(R.drawable.road_gold, road.walls.gold)
                RoadGoldOrElixirChip(road.walls.goldOrElixir)
            }
            Text(
                text = stringResource(R.string.status_walls_either_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            for ((lvl, cnt) in grouped) {
                if (lvl >= wallItem.maxLevel) continue
                val unitCost = Math.round((steps.getOrNull(lvl)?.cost ?: 0L) * factor)
                HorizontalDivider(color = pal.barTrackRim.copy(alpha = 0.5f))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${cnt}× ${stringResource(R.string.status_lvl_short, lvl)}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                        Text(
                            text = stringResource(R.string.status_per_wall, compact(unitCost)),
                            style = MaterialTheme.typography.labelSmall,
                            color = pal.accentLight,
                        )
                    }
                    val wallRowScroll = rememberScrollState()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalFadingEdge(wallRowScroll)
                            .horizontalScroll(wallRowScroll),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        var cum = 0L
                        for (target in (lvl + 1)..wallItem.maxLevel) {
                            val cap = data.wallCaps[target] ?: wallItem.count
                            val already = atOrAbove.getOrElse(target) { 0 }
                            val eligible = (cap - already).coerceAtLeast(0).coerceAtMost(cnt)
                            val stCost = Math.round((steps.getOrNull(target - 1)?.cost ?: 0L) * factor)
                            cum += stCost * eligible
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(pal.barTrackBg)
                                    .border(1.dp, pal.cardBorder, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                            ) {
                                Text("→ ${stringResource(R.string.status_lvl_short, target)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(compact(cum), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = TavernGoldLight)
                            }
                        }
                    }
                }
            }
            val cap20 = data.wallCaps[20]
            if (cap20 != null && wallItem.maxLevel >= 20) {
                Text(
                    text = stringResource(R.string.wall_cap_note, cap20, wallItem.count),
                    style = MaterialTheme.typography.labelSmall,
                    color = TavernGoldLight,
                )
            }
        }
    }
}
