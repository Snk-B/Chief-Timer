package com.snkb.chieftimer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.DurationFormat
import com.snkb.chieftimer.core.RoadBottleneck
import com.snkb.chieftimer.core.RoadToMax
import com.snkb.chieftimer.core.RoadTotals
import com.snkb.chieftimer.core.StrategyPlanner
import com.snkb.chieftimer.core.VillageExport
import com.snkb.chieftimer.core.NameMap
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGoldLight
import com.snkb.chieftimer.ui.theme.TavernGreenLight
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal fun LazyListScope.statusStatsItems(
    road: RoadToMax,
    export: VillageExport,
    names: NameMap,
    units: DurationFormat.Units,
    selectedBuilders: Int,
    includeGoblin: Boolean,
    effectiveBuilders: Int,
    subtractActive: Boolean,
    onSubtractActiveChange: (Boolean) -> Unit,
    onSelectBuilders: (Int) -> Unit,
    onToggleGoblin: () -> Unit,
) {
    val builders = effectiveBuilders.coerceAtLeast(1)
    item(key = "stats_controls") {
        val pal = LocalChiefPalette.current
        TavernStoneCard(verticalSpacing = 4.dp) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.status_subtract_active),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = subtractActive,
                    onCheckedChange = onSubtractActiveChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = pal.pillActiveText,
                        checkedTrackColor = pal.pillActiveTop,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = pal.barTrackBg,
                    ),
                )
            }
            BuilderSelectorRow(
                selected = selectedBuilders,
                includeGoblin = includeGoblin,
                onSelect = onSelectBuilders,
                onToggleGoblin = onToggleGoblin,
            )
        }
    }

    item(key = "stats_table1") {
        val pal = LocalChiefPalette.current
        TavernStoneCard(verticalSpacing = 4.dp) {
            ClashOutlinedText(
                text = stringResource(R.string.status_table_categories),
                fontSize = 17.sp,
                color = pal.accent,
                strokeWidth = 4.5f,
            )
            val structs = road.structuresWork
            StatusCategoryRow(
                title = stringResource(R.string.status_cat_structures),
                totals = structs,
                timeText = "${DurationFormat.formatStats(structs.seconds, units)}\n(${stringResource(R.string.status_with_builders, effectiveBuilders, DurationFormat.formatStats(structs.seconds / effectiveBuilders, units))})",
            )
            if (road.guardians.seconds > 0 || road.items.any { it.group == 'g' }) {
                val gBuilders = effectiveBuilders.coerceAtMost(3)
                StatusCategoryRow(
                    title = stringResource(R.string.road_guardians),
                    totals = road.guardians,
                    timeText = "${DurationFormat.formatStats(road.guardians.seconds, units)}\n(${stringResource(R.string.status_with_builders, gBuilders, DurationFormat.formatStats(road.guardians.seconds / gBuilders, units))})",
                )
            }
            if (road.supercharge.seconds > 0 || road.items.any { it.superchargeMax > 0 }) {
                StatusCategoryRow(
                    title = stringResource(R.string.road_supercharge),
                    totals = road.supercharge,
                    timeText = "${DurationFormat.formatStats(road.supercharge.seconds, units)}\n(${stringResource(R.string.status_with_builders, effectiveBuilders, DurationFormat.formatStats(road.supercharge.seconds / effectiveBuilders, units))})",
                )
            }
            if (road.crafted.seconds > 0 || road.items.any { it.group == 'c' }) {
                val cBuilders = effectiveBuilders.coerceAtMost(3)
                StatusCategoryRow(
                    title = stringResource(R.string.road_crafted),
                    totals = road.crafted,
                    timeText = "${DurationFormat.formatStats(road.crafted.seconds, units)}\n(${stringResource(R.string.status_with_builders, cBuilders, DurationFormat.formatStats(road.crafted.seconds / cBuilders, units))})",
                )
            }
            StatusCategoryRow(
                title = stringResource(R.string.road_lab),
                totals = road.lab,
                timeText = DurationFormat.formatStats(road.lab.seconds, units),
                subRows = listOf(
                    stringResource(R.string.road_troops) to road.troops,
                    stringResource(R.string.road_dark_troops) to road.darkTroops,
                    stringResource(R.string.road_spells) to road.spells,
                    stringResource(R.string.road_siege) to road.siege,
                    stringResource(R.string.road_squads) to road.squads,
                ).filter { it.second.seconds > 0L },
                units = units,
            )
            StatusCategoryRow(
                title = stringResource(R.string.road_heroes),
                totals = road.heroes,
                timeText = DurationFormat.formatStats(road.heroes.seconds, units),
            )
            StatusCategoryRow(
                title = stringResource(R.string.road_equipment),
                totals = road.equipment,
                timeText = "—",
            )
            StatusCategoryRow(
                title = stringResource(R.string.road_pets),
                totals = road.pets,
                timeText = DurationFormat.formatStats(road.pets.seconds, units),
            )
            StatusCategoryRow(
                title = stringResource(R.string.road_walls),
                totals = road.walls,
                timeText = "—",
            )
            if (road.townHallUpgrade.seconds > 0) {
                StatusCategoryRow(
                    title = stringResource(R.string.status_cat_town_hall),
                    totals = road.townHallUpgrade,
                    timeText = DurationFormat.formatStats(road.townHallUpgrade.seconds, units),
                )
            }
            if (road.helpers.gems > 0 || road.helperBreakdown.isNotEmpty()) {
                StatusCategoryRow(
                    title = stringResource(R.string.status_cat_helpers),
                    totals = road.helpers,
                    timeText = "—",
                    helperLines = road.helperBreakdown.map { h ->
                        val hName = names.name(h.id).takeUnless { it.startsWith("#") } ?: "#${h.id}"
                        "$hName (${h.currentLevel}/${h.maxLevel}): ${compact(h.gemsLeft)}"
                    },
                    isLast = true,
                )
            }
        }
    }

    item(key = "stats_table2") {
        val pal = LocalChiefPalette.current
        TavernStoneCard(verticalSpacing = 4.dp) {
            ClashOutlinedText(
                text = stringResource(R.string.status_table_resources),
                fontSize = 17.sp,
                color = pal.accent,
                strokeWidth = 4.5f,
            )
            val std = road.standardBuilderWork + road.lab + road.pets + road.walls
            val sc = road.supercharge
            val cr = road.crafted
            val sum = std + sc + cr + road.helpers
            val resScroll = rememberScrollState()
            Column(
                Modifier
                    .fillMaxWidth()
                    .horizontalFadingEdge(resScroll)
                    .horizontalScroll(resScroll),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ResourceMatrixRow(
                    label = stringResource(R.string.status_col_type),
                    c1 = stringResource(R.string.status_col_standard),
                    c2 = "⚡ " + stringResource(R.string.road_supercharge),
                    c3 = stringResource(R.string.road_crafted),
                    c4 = "Σ " + stringResource(R.string.status_col_combined),
                    header = true,
                )
                HorizontalDivider(color = pal.barTrackRim.copy(alpha = 0.65f))
                ResourceMatrixRow(stringResource(R.string.resource_gold), compact(std.gold), compact(sc.gold), compact(cr.gold), compact(sum.gold))
                ResourceMatrixRow(stringResource(R.string.resource_elixir), compact(std.elixir), compact(sc.elixir), compact(cr.elixir), compact(sum.elixir))
                ResourceMatrixRow(stringResource(R.string.status_res_mixed), compact(std.goldOrElixir), "0", "0", compact(sum.goldOrElixir))
                ResourceMatrixRow(stringResource(R.string.resource_dark_elixir), compact(std.darkElixir), compact(sc.darkElixir), compact(cr.darkElixir), compact(sum.darkElixir))
                ResourceMatrixRow(stringResource(R.string.status_res_gems), compact(road.helpers.gems), "0", "0", compact(sum.gems))
            }
        }
    }

    item(key = "stats_table3") {
        val pal = LocalChiefPalette.current
        TavernStoneCard(verticalSpacing = 4.dp) {
            ClashOutlinedText(
                text = stringResource(R.string.status_table_times),
                fontSize = 17.sp,
                color = pal.accent,
                strokeWidth = 4.5f,
            )
            val stdB = road.standardBuilderWork.seconds / builders
            val scB = road.supercharge.seconds / builders
            val cBuilders = builders.coerceAtMost(3)
            val crB = road.crafted.seconds / cBuilders
            val combinedB = road.combinedBuilderWork.seconds / builders

            TimeSummaryLine(stringResource(R.string.status_time_standard, builders), DurationFormat.formatStats(stdB, units))
            if (road.supercharge.seconds > 0) {
                TimeSummaryLine(stringResource(R.string.status_time_supercharge, builders), DurationFormat.formatStats(scB, units))
            }
            if (road.crafted.seconds > 0) {
                TimeSummaryLine(stringResource(R.string.status_time_crafted, cBuilders), DurationFormat.formatStats(crB, units))
            }
            TimeSummaryLine(stringResource(R.string.status_time_combined, builders), DurationFormat.formatStats(combinedB, units), highlight = true)
            HorizontalDivider(color = pal.barTrackRim.copy(alpha = 0.65f), modifier = Modifier.padding(vertical = 2.dp))
            TimeSummaryLine(stringResource(R.string.status_time_lab), DurationFormat.formatStats(road.lab.seconds, units))
            TimeSummaryLine(stringResource(R.string.status_time_pets), DurationFormat.formatStats(road.pets.seconds, units))

            val forecastNow = remember(road, export, builders) { (System.currentTimeMillis() / 60_000L) * 60L }
            val forecast = remember(road, export, builders, forecastNow) {
                StrategyPlanner.roadForecast(road, export, builders, forecastNow)
            }
            val config = androidx.compose.ui.platform.LocalConfiguration.current
            val zone = ZoneId.systemDefault()
            val dateFmt = remember(config, zone) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(zone) }
            if (forecast.builderDaysWithHelpers > 0 || forecast.labDaysWithHelper > 0) {
                HorizontalDivider(color = pal.barTrackRim.copy(alpha = 0.65f), modifier = Modifier.padding(vertical = 2.dp))
                val bDate = dateFmt.format(Instant.ofEpochSecond(forecast.builderFinishEpoch))
                val lDate = dateFmt.format(Instant.ofEpochSecond(forecast.labFinishEpoch))
                Text(
                    text = stringResource(R.string.road_forecast_dates, bDate, lDate),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val bottleneckText = when (forecast.bottleneck) {
                    RoadBottleneck.LAB -> stringResource(R.string.road_bottleneck_lab, forecast.bottleneckGapDays)
                    RoadBottleneck.HEROES -> stringResource(R.string.road_bottleneck_heroes, forecast.bottleneckGapDays)
                    RoadBottleneck.PETS -> stringResource(R.string.road_bottleneck_pets, forecast.bottleneckGapDays)
                    RoadBottleneck.BUILDERS -> stringResource(R.string.road_bottleneck_builders, forecast.bottleneckGapDays)
                    RoadBottleneck.BALANCED -> stringResource(R.string.road_bottleneck_balanced)
                }
                Text(
                    text = bottleneckText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (forecast.bottleneck == RoadBottleneck.BALANCED) TavernGreenLight else TavernGoldLight,
                )
            }
            Text(
                text = stringResource(R.string.status_continuous_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusCategoryRow(
    title: String,
    totals: RoadTotals,
    timeText: String,
    subRows: List<Pair<String, RoadTotals>> = emptyList(),
    helperLines: List<String> = emptyList(),
    units: DurationFormat.Units = DurationFormat.EN,
    isLast: Boolean = false,
) {
    val pal = LocalChiefPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = timeText,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = pal.accentLight,
                textAlign = TextAlign.End,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            RoadCostChip(R.drawable.road_gold, totals.gold)
            RoadCostChip(R.drawable.road_elixir, totals.elixir)
            RoadCostChip(R.drawable.road_dark_elixir, totals.darkElixir)
            RoadGoldOrElixirChip(totals.goldOrElixir)
            RoadOreChips(totals)
            if (totals.gems > 0) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Image(painterResource(R.drawable.road_gem), contentDescription = null, modifier = Modifier.size(14.dp))
                    Text(
                        text = compactNinja(totals.gems),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF7ED321),
                    )
                }
            }
        }
        for ((subLabel, subTotals) in subRows) {
            Row(
                Modifier.fillMaxWidth().padding(start = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("↳ $subLabel", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val costStr = listOfNotNull(
                    subTotals.elixir.takeIf { it > 0 }?.let { "${compact(it)} E" },
                    subTotals.darkElixir.takeIf { it > 0 }?.let { "${compact(it)} DE" },
                ).joinToString(" · ")
                Text(
                    text = "$costStr · ${DurationFormat.formatStats(subTotals.seconds, units)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        for (line in helperLines) {
            Text(
                text = "↳ $line ${stringResource(R.string.status_res_gems)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
        if (!isLast) {
            HorizontalDivider(color = pal.barTrackRim.copy(alpha = 0.45f))
        }
    }
}

@Composable
private fun ResourceMatrixRow(label: String, c1: String, c2: String, c3: String, c4: String, header: Boolean = false) {
    val pal = LocalChiefPalette.current
    val style = if (header) MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodySmall
    val colColor = if (header) pal.accentLight else MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = style, color = colColor, modifier = Modifier.width(96.dp), maxLines = 1)
        Text(c1, style = style, color = colColor, modifier = Modifier.width(68.dp), textAlign = TextAlign.End, maxLines = 1)
        Text(c2, style = style, color = colColor, modifier = Modifier.width(74.dp), textAlign = TextAlign.End, maxLines = 1)
        Text(c3, style = style, color = colColor, modifier = Modifier.width(74.dp), textAlign = TextAlign.End, maxLines = 1)
        Text(c4, style = style.copy(fontWeight = FontWeight.Bold), color = if (header) pal.accentLight else TavernGoldLight, modifier = Modifier.width(76.dp), textAlign = TextAlign.End, maxLines = 1)
    }
}

@Composable
private fun TimeSummaryLine(label: String, value: String, highlight: Boolean = false) {
    val pal = LocalChiefPalette.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (highlight) Color.White else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        ClashOutlinedText(
            text = value,
            fontSize = 14.5.sp,
            color = if (highlight) TavernGoldLight else pal.accentLight,
            strokeWidth = 4f,
            tabularNums = true,
        )
    }
}
