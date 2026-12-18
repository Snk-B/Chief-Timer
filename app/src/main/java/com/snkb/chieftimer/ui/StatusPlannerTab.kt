package com.snkb.chieftimer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.DurationFormat
import com.snkb.chieftimer.core.GemCost
import com.snkb.chieftimer.core.GoldPassReduction
import com.snkb.chieftimer.core.JobCategory
import com.snkb.chieftimer.core.MaxData
import com.snkb.chieftimer.core.RoadToMax
import com.snkb.chieftimer.core.VillageExport
import com.snkb.chieftimer.core.NameMap
import com.snkb.chieftimer.data.QueuedUpgrade
import com.snkb.chieftimer.data.UpgradeQueueStore
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGoldLight
import com.snkb.chieftimer.ui.theme.TavernGreenLight

private enum class PlannerLaneMode { BUILDERS, LAB, PETS }
private enum class PlannerSort { TIME_ASC, TIME_DESC, COST_ASC, COST_DESC, COST_PER_DAY, NAME }

private data class EligibleCandidate(
    val id: Int,
    val name: String,
    val targetLevel: Int,
    val cost: Long,
    val resource: Int,
    val seconds: Long,
    val costPerDay: Long,
)

internal fun LazyListScope.statusPlannerItems(
    road: RoadToMax,
    data: MaxData,
    export: VillageExport,
    names: NameMap,
    gp: GoldPassReduction,
    units: DurationFormat.Units,
    nowSec: Long,
    accountTag: String,
    queue: List<QueuedUpgrade>,
    defaultBuilders: Int,
) {
    item(key = "planner_full_panel") {
        val context = LocalContext.current
        val pal = LocalChiefPalette.current
        var mode by rememberSaveable { mutableStateOf(PlannerLaneMode.BUILDERS) }
        var resFilter by rememberSaveable { mutableIntStateOf(-1) } // -1=All, 0=Gold, 1=Elixir, 2=DE
        var sort by rememberSaveable { mutableStateOf(PlannerSort.TIME_ASC) }
        var query by rememberSaveable { mutableStateOf("") }
        val elapsed = (nowSec - export.timestamp).coerceAtLeast(0L)

        val candidates = remember(road, data, gp, mode, resFilter, sort, query) {
            val allowedGroups = when (mode) {
                PlannerLaneMode.BUILDERS -> setOf('d', 't', 'b', 'h', 'g', 'c')
                PlannerLaneMode.LAB -> setOf('l', 'x', 'm')
                PlannerLaneMode.PETS -> setOf('p')
            }
            val list = ArrayList<EligibleCandidate>()
            for (item in road.items) {
                if (item.group !in allowedGroups || item.maxed) continue
                val def = data.items[item.id] ?: continue
                val floor = if (item.group in setOf('l', 'x', 'm')) 1 else 0
                val nextIdx = item.lowest.coerceAtLeast(floor)
                val st = def.steps.getOrNull(nextIdx) ?: continue
                if (resFilter >= 0 && st.resource != resFilter) continue
                val title = names.name(item.id).takeUnless { it.startsWith("#") } ?: item.name ?: "#${item.id}"
                if (query.isNotBlank() && !title.contains(query.trim(), ignoreCase = true)) continue
                val factor = gp.factorForGroup(item.group)
                val cost = Math.round(st.cost * factor)
                val sec = Math.round(st.seconds * factor).coerceAtLeast(0L)
                val cpd = if (sec > 0L) (cost.toDouble() / (sec.toDouble() / 86_400.0)).toLong() else 0L
                list += EligibleCandidate(item.id, title, nextIdx + 1, cost, st.resource, sec, cpd)
            }
            when (sort) {
                PlannerSort.TIME_ASC -> list.sortedBy { it.seconds }
                PlannerSort.TIME_DESC -> list.sortedByDescending { it.seconds }
                PlannerSort.COST_ASC -> list.sortedBy { it.cost }
                PlannerSort.COST_DESC -> list.sortedByDescending { it.cost }
                PlannerSort.COST_PER_DAY -> list.sortedByDescending { it.costPerDay }
                PlannerSort.NAME -> list.sortedBy { it.name }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TavernStoneCard(verticalSpacing = 4.dp) {
                ClashOutlinedText(
                    text = stringResource(R.string.status_tab_planners),
                    fontSize = 18.sp,
                    color = pal.accent,
                    strokeWidth = 4.5f,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TavernFilterPill(
                        label = stringResource(R.string.planner_lane_builders),
                        selected = mode == PlannerLaneMode.BUILDERS,
                        onClick = { mode = PlannerLaneMode.BUILDERS },
                        modifier = Modifier.weight(1f),
                    )
                    TavernFilterPill(
                        label = stringResource(R.string.road_lab),
                        selected = mode == PlannerLaneMode.LAB,
                        onClick = { mode = PlannerLaneMode.LAB },
                        modifier = Modifier.weight(1f),
                    )
                    TavernFilterPill(
                        label = stringResource(R.string.planner_lane_pets),
                        selected = mode == PlannerLaneMode.PETS,
                        onClick = { mode = PlannerLaneMode.PETS },
                        modifier = Modifier.weight(1f),
                    )
                }

                // Active Slots for selected mode
                val activeJobs = when (mode) {
                    PlannerLaneMode.BUILDERS -> export.builderJobs.filter { it.remainingAtT0 > elapsed }
                    PlannerLaneMode.LAB -> export.labJobs.filter { it.remainingAtT0 > elapsed }
                    PlannerLaneMode.PETS -> export.petJobs.filter { it.remainingAtT0 > elapsed }
                }
                val laneTotal = maxOf(
                    if (mode == PlannerLaneMode.BUILDERS) defaultBuilders else 1,
                    activeJobs.size,
                )
                for (lane in 0 until laneTotal) {
                    val job = activeJobs.getOrNull(lane)
                    val laneTitle = if (mode == PlannerLaneMode.BUILDERS) "${stringResource(R.string.planner_builder_n, lane + 1)}" else stringResource(if (mode == PlannerLaneMode.LAB) R.string.road_lab else R.string.road_pets)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(pal.barTrackBg).padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (job != null) {
                            val rem = (job.remainingAtT0 - elapsed).coerceAtLeast(0L)
                            val jName = names.name(job.dataId).takeUnless { it.startsWith("#") } ?: "#${job.dataId}"
                            Column(Modifier.weight(1f)) {
                                Text("$laneTitle · $jName → ${job.targetLevel}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
                                Text("${DurationFormat.formatStep(rem, units)} · ${DurationFormat.formatEta(nowSec + rem)}", style = MaterialTheme.typography.labelSmall, color = TavernGreenLight)
                            }
                            GemCostBadge(GemCost.forSeconds(rem))
                        } else {
                            Text("$laneTitle · ${stringResource(R.string.forge_slot_idle)}", style = MaterialTheme.typography.labelMedium, color = TavernGoldLight)
                        }
                    }
                }

                // Queued items
                if (queue.isNotEmpty()) {
                    HorizontalDivider(color = pal.barTrackRim.copy(alpha = 0.5f))
                    Text(stringResource(R.string.planner_queue_title, queue.size), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = TavernGoldLight)
                    for ((idx, q) in queue.withIndex()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${idx + 1}. ${q.name} → ${q.targetLevel}", style = MaterialTheme.typography.bodySmall, color = Color.White, modifier = Modifier.weight(1f))
                            Text(
                                text = "✕",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFFEF9A9A),
                                modifier = Modifier.clickable { UpgradeQueueStore.removeItem(context, accountTag, q.id, q.targetLevel) }.padding(6.dp),
                            )
                        }
                    }
                }
            }

            // Unassigned Eligible Upgrades Panel
            TavernStoneCard(verticalSpacing = 4.dp) {
                ClashOutlinedText(
                    text = stringResource(R.string.planner_eligible_title, candidates.size),
                    fontSize = 16.sp,
                    color = TavernGoldLight,
                    strokeWidth = 4f,
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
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
                val resScroll = rememberScrollState()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalFadingEdge(resScroll)
                        .horizontalScroll(resScroll),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TavernFilterPill(stringResource(R.string.planner_filter_all), resFilter == -1, { resFilter = -1 })
                    TavernFilterPill(stringResource(R.string.resource_gold), resFilter == 0, { resFilter = 0 })
                    TavernFilterPill(stringResource(R.string.resource_elixir), resFilter == 1, { resFilter = 1 })
                    TavernFilterPill(stringResource(R.string.resource_dark_elixir), resFilter == 2, { resFilter = 2 })
                }
                val sortScroll = rememberScrollState()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalFadingEdge(sortScroll)
                        .horizontalScroll(sortScroll),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TavernFilterPill(stringResource(R.string.planner_sort_time_asc), sort == PlannerSort.TIME_ASC, { sort = PlannerSort.TIME_ASC })
                    TavernFilterPill(stringResource(R.string.planner_sort_time_desc), sort == PlannerSort.TIME_DESC, { sort = PlannerSort.TIME_DESC })
                    TavernFilterPill(stringResource(R.string.planner_sort_cost_asc), sort == PlannerSort.COST_ASC, { sort = PlannerSort.COST_ASC })
                    TavernFilterPill(stringResource(R.string.planner_sort_cost_desc), sort == PlannerSort.COST_DESC, { sort = PlannerSort.COST_DESC })
                    TavernFilterPill(stringResource(R.string.planner_sort_cpd), sort == PlannerSort.COST_PER_DAY, { sort = PlannerSort.COST_PER_DAY })
                    TavernFilterPill(stringResource(R.string.planner_sort_name), sort == PlannerSort.NAME, { sort = PlannerSort.NAME })
                }
                val pinnedKeys = remember(queue) { queue.mapTo(HashSet()) { it.id to it.targetLevel } }
                for (cand in candidates.take(40)) {
                    HorizontalDivider(color = pal.barTrackRim.copy(alpha = 0.4f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${cand.name} → ${cand.targetLevel}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                            val timeStr = if (cand.seconds > 0L) "${DurationFormat.formatStep(cand.seconds, units)} (${compact(cand.costPerDay)}/d)" else "0s"
                            Text(
                                "${compact(cand.cost)} · $timeStr",
                                style = MaterialTheme.typography.labelSmall,
                                color = pal.accentLight,
                            )
                        }
                        if (accountTag.isNotBlank()) {
                            val pinned = (cand.id to cand.targetLevel) in pinnedKeys
                            Clash3DButton(
                                onClick = {
                                    UpgradeQueueStore.togglePin(
                                        context,
                                        accountTag,
                                        QueuedUpgrade(cand.id, cand.targetLevel, cand.name, cand.cost, cand.resource, cand.seconds),
                                    )
                                },
                                style = if (pinned) ClashButtonStyle.STONE else ClashButtonStyle.GOLD,
                                minHeight = 30.dp,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            ) {
                                ClashOutlinedText(if (pinned) "✓" else "+", fontSize = 13.sp, color = Color.White, strokeWidth = 3f)
                            }
                        }
                    }
                }
            }
        }
    }
}
