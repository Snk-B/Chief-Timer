package com.snkb.chieftimer.ui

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.DurationFormat
import com.snkb.chieftimer.core.GemCost
import com.snkb.chieftimer.core.TimelineBlock
import com.snkb.chieftimer.core.TimelineBlockKind
import com.snkb.chieftimer.core.TimelineLane
import com.snkb.chieftimer.core.TimelineLaneKind
import com.snkb.chieftimer.core.TimelineModel
import com.snkb.chieftimer.core.TimelineScale
import com.snkb.chieftimer.data.QueuedUpgrade
import com.snkb.chieftimer.data.UpgradeQueueStore
import com.snkb.chieftimer.locale.LanguageManager
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGold
import com.snkb.chieftimer.ui.theme.TavernGoldLight
import com.snkb.chieftimer.ui.theme.TavernGreenLight
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private val dayAxisFormatters = ConcurrentHashMap<Pair<String, Locale>, DateTimeFormatter>()

private fun axisFormatter(pattern: String): DateTimeFormatter {
    val loc = Locale.getDefault()
    return dayAxisFormatters.getOrPut(pattern to loc) { DateTimeFormatter.ofPattern(pattern, loc) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RoadmapTimelineCard(
    timeline: TimelineModel,
    accountTag: String,
    showSleep: Boolean,
    onToggleSleep: () -> Unit,
    scale: TimelineScale,
    onSelectScale: (TimelineScale) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val pal = LocalChiefPalette.current
    val config = LocalConfiguration.current
    val units = remember(config) {
        val lang = LanguageManager.current(context)
        if (lang.startsWith("pt") || (lang == "system" && Locale.getDefault().language.startsWith("pt"))) {
            DurationFormat.PT
        } else {
            DurationFormat.EN
        }
    }

    var selectedBlock by remember { mutableStateOf<TimelineBlock?>(null) }

    TavernStoneCard(modifier = modifier, verticalSpacing = 8.dp) {
        // Controls: zoom pills + sleep toggle
        val ctrlScroll = rememberScrollState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalFadingEdge(ctrlScroll)
                .horizontalScroll(ctrlScroll),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TavernFilterPill(
                label = stringResource(R.string.timeline_scale_days),
                selected = scale == TimelineScale.DAYS,
                onClick = { onSelectScale(TimelineScale.DAYS) },
            )
            TavernFilterPill(
                label = stringResource(R.string.timeline_scale_weeks),
                selected = scale == TimelineScale.WEEKS,
                onClick = { onSelectScale(TimelineScale.WEEKS) },
            )
            TavernFilterPill(
                label = stringResource(R.string.timeline_scale_months),
                selected = scale == TimelineScale.MONTHS,
                onClick = { onSelectScale(TimelineScale.MONTHS) },
            )
            TavernFilterPill(
                label = stringResource(R.string.timeline_sleep_toggle),
                selected = showSleep,
                onClick = onToggleSleep,
            )
        }

        // Insights summary chips (sleep finishes, collisions, resource peaks)
        if ((showSleep && timeline.sleepFinishCount > 0) ||
            timeline.finishCollisions.isNotEmpty() ||
            timeline.resourcePeaks.isNotEmpty()
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (showSleep && timeline.sleepFinishCount > 0) {
                    TimelineInsightPill(
                        text = stringResource(R.string.timeline_sleep_finishes, timeline.sleepFinishCount),
                        bg = Color(0xFF28205C),
                        fg = Color(0xFFC7D2FE),
                    )
                }
                if (timeline.finishCollisions.isNotEmpty()) {
                    TimelineInsightPill(
                        text = stringResource(R.string.timeline_collisions, timeline.finishCollisions.size),
                        bg = Color(0xFF4E2A00),
                        fg = Color(0xFFFFD54F),
                    )
                }
                val topPeak = timeline.resourcePeaks.firstOrNull()
                if (topPeak != null) {
                    val peakTotal = topPeak.gold + topPeak.elixir + topPeak.darkElixir
                    TimelineInsightPill(
                        text = stringResource(R.string.timeline_resource_peak, topPeak.blockCount, compactNinja(peakTotal)),
                        bg = Color(0xFF1E3A2F),
                        fg = TavernGreenLight,
                    )
                }
            }
        }

        // Interactive Gantt canvas + sticky left rail
        val totalSpanSec = (timeline.endSec - timeline.nowSec).coerceAtLeast(86_400L)
        val totalDays = totalSpanSec.toFloat() / 86_400f
        val trackWidthDp = (totalDays * scale.dpPerDay).coerceAtLeast(240f).dp
        val laneHeight = 42.dp
        val headerHeight = 26.dp
        val railWidth = 54.dp
        val hScroll = rememberScrollState()

        val zone = ZoneId.systemDefault()
        val tickStepDays = when (scale) {
            TimelineScale.DAYS -> 1L
            TimelineScale.WEEKS -> 2L
            TimelineScale.MONTHS -> 7L
        }
        val axisFmt = remember(scale, config) {
            axisFormatter(if (scale == TimelineScale.DAYS) "EEE d" else "d MMM")
        }
        val tickMarkers = remember(timeline.nowSec, timeline.endSec, scale, config) {
            val startDate = Instant.ofEpochSecond(timeline.nowSec).atZone(zone).toLocalDate()
            val list = ArrayList<Pair<Float, String>>()
            var dayOffset = 0L
            while (dayOffset <= totalDays.toLong() + 1L) {
                val d = startDate.plusDays(dayOffset)
                val epoch = if (dayOffset == 0L) timeline.nowSec else d.atStartOfDay(zone).toEpochSecond()
                val frac = ((epoch - timeline.nowSec).toFloat() / totalSpanSec.toFloat()).coerceIn(0f, 1f)
                val label = if (dayOffset == 0L) "" else axisFmt.format(d)
                list += frac to label
                dayOffset += tickStepDays
            }
            list
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(pal.barTrackBg)
                .border(1.dp, pal.cardBorder, RoundedCornerShape(10.dp)),
        ) {
            // Left sticky rail
            Column(modifier = Modifier.width(railWidth)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(headerHeight)
                        .background(pal.cardTop),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.status_now),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                        color = TavernGoldLight,
                    )
                }
                for (lane in timeline.lanes) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(laneHeight)
                            .border(0.5.dp, pal.barTrackRim.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = laneShortLabel(lane),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = when (lane.kind) {
                                    TimelineLaneKind.BUILDER -> Color.White
                                    TimelineLaneKind.GOBLIN_BUILDER -> TavernGreenLight
                                    TimelineLaneKind.LAB -> Color(0xFFD8B4FE)
                                    TimelineLaneKind.PETS -> TavernGoldLight
                                },
                            )
                            if (lane.hasHelper) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(TavernGold),
                                )
                            }
                        }
                    }
                }
            }

            // Right horizontally scrollable Gantt viewport
            Box(
                modifier = Modifier
                    .weight(1f)
                    .horizontalFadingEdge(hScroll)
                    .horizontalScroll(hScroll),
            ) {
                val laneCount = timeline.lanes.size
                val bodyHeight = laneHeight * laneCount
                Column(modifier = Modifier.width(trackWidthDp)) {
                    // Date axis header
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(headerHeight)
                            .background(pal.cardTop),
                    ) {
                        for ((frac, label) in tickMarkers) {
                            if (label.isNotEmpty()) {
                                val xOffset = trackWidthDp * frac
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .offset(x = xOffset + 3.dp),
                                )
                            }
                        }
                    }

                    // Lanes + gridlines + sleep bands
                    val nowColor = TavernGold
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(bodyHeight)
                            .drawWithCache {
                                val w = size.width
                                val h = size.height
                                val rowH = if (laneCount > 0) h / laneCount else h
                                val gridColor = pal.barTrackRim.copy(alpha = 0.25f)
                                val sleepColor = Color(0x334338CA)
                                val collisionColor = Color(0x88F59E0B)
                                onDrawBehind {
                                    // Sleep bands
                                    if (showSleep) {
                                        for (band in timeline.sleepBands) {
                                            val sx = ((band.startSec - timeline.nowSec).toFloat() / totalSpanSec) * w
                                            val ex = ((band.endSec - timeline.nowSec).toFloat() / totalSpanSec) * w
                                            if (ex > sx) {
                                                drawRect(
                                                    color = sleepColor,
                                                    topLeft = Offset(sx, 0f),
                                                    size = Size(ex - sx, h),
                                                )
                                            }
                                        }
                                    }
                                    // Vertical day lines
                                    for ((frac, _) in tickMarkers) {
                                        val x = frac * w
                                        drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                                    }
                                    // Horizontal lane separators
                                    for (i in 1 until laneCount) {
                                        val y = i * rowH
                                        drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                                    }
                                    // Collision markers
                                    for (col in timeline.finishCollisions) {
                                        val cx = ((col.epochSec - timeline.nowSec).toFloat() / totalSpanSec) * w
                                        drawLine(collisionColor, Offset(cx, 0f), Offset(cx, h), strokeWidth = 2f)
                                    }
                                    // "Now" vertical indicator
                                    drawLine(nowColor, Offset(1f, 0f), Offset(1f, h), strokeWidth = 2.5f)
                                }
                            },
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            for (lane in timeline.lanes) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(laneHeight),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (lane.blocks.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.forge_slot_idle),
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                            modifier = Modifier.padding(start = 8.dp),
                                        )
                                    }
                                    for (block in lane.blocks) {
                                        val cs = block.startSec.coerceIn(timeline.nowSec, timeline.endSec)
                                        val ce = block.endSec.coerceIn(timeline.nowSec, timeline.endSec)
                                        if (ce <= cs) continue
                                        val xDp = trackWidthDp * ((cs - timeline.nowSec).toFloat() / totalSpanSec)
                                        val wDp = (trackWidthDp * ((ce - cs).toFloat() / totalSpanSec)).coerceAtLeast(10.dp)
                                        TimelineBlockBar(
                                            block = block,
                                            showIcon = wDp >= 58.dp,
                                            showLabel = wDp >= 34.dp,
                                            showSleepBadge = showSleep && block.finishesDuringSleep && wDp >= 26.dp,
                                            modifier = Modifier
                                                .offset(x = xDp)
                                                .width(wDp)
                                                .height(32.dp),
                                            onClick = {
                                                Haptics.tap(view)
                                                selectedBlock = block
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Compact legend
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TimelineLegendItem(Color(0xFF3B82F6), stringResource(R.string.timeline_legend_active))
            TimelineLegendItem(Color(0xFFD97706), stringResource(R.string.timeline_legend_pinned))
            TimelineLegendItem(Color(0xFF475569), stringResource(R.string.timeline_legend_planned))
            if (showSleep) {
                TimelineLegendItem(Color(0xFF4F46E5), stringResource(R.string.timeline_legend_sleep))
            }
        }
    }

    selectedBlock?.let { block ->
        val pinned = accountTag.isNotBlank() && remember(block, accountTag, UpgradeQueueStore.version) {
            UpgradeQueueStore.isPinned(context, accountTag, block.dataId, block.toLevel)
        }
        val icon = rememberGameIcon(block.dataId, block.toLevel.coerceAtLeast(1), 36.dp, minPx = 96)
        val dur = (block.endSec - block.startSec).coerceAtLeast(0L)
        AlertDialog(
            onDismissRequest = { selectedBlock = null },
            icon = icon?.let {
                { Image(it, contentDescription = null, modifier = Modifier.size(36.dp)) }
            },
            title = {
                Text(
                    text = "${block.name} · ${stringResource(R.string.road_item_level_arrow, block.fromLevel, block.toLevel)}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val statusRes = when (block.kind) {
                        TimelineBlockKind.ACTIVE -> R.string.timeline_legend_active
                        TimelineBlockKind.PINNED -> R.string.timeline_legend_pinned
                        TimelineBlockKind.PLANNED -> R.string.timeline_legend_planned
                    }
                    Text(
                        text = stringResource(statusRes),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = TavernGoldLight,
                    )
                    Text(
                        text = "${stringResource(R.string.timeline_starts_at)}: ${DurationFormat.formatEta(block.startSec)}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "${stringResource(R.string.timeline_finishes_at)}: ${DurationFormat.formatEta(block.endSec)}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "${stringResource(R.string.timeline_duration)}: ${DurationFormat.formatStep(dur, units)}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (block.kind == TimelineBlockKind.ACTIVE) {
                        val rem = (block.endSec - timeline.nowSec).coerceAtLeast(0L)
                        GemCostBadge(GemCost.forSeconds(rem))
                    } else if (block.cost > 0L) {
                        val resIcon = resourceDrawable(block.resource)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (resIcon != null) {
                                Image(painterResource(resIcon), contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Text(
                                text = compactNinja(block.cost),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = TavernGoldLight,
                            )
                        }
                    }
                    if (block.finishesDuringSleep) {
                        Text(
                            text = stringResource(R.string.timeline_sleep_warning),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFFD54F),
                        )
                    }
                    if (block.hasHelper) {
                        Text(
                            text = stringResource(R.string.timeline_helper_active),
                            style = MaterialTheme.typography.labelSmall,
                            color = TavernGreenLight,
                        )
                    }
                }
            },
            confirmButton = {
                if (block.kind != TimelineBlockKind.ACTIVE && accountTag.isNotBlank()) {
                    TextButton(
                        onClick = {
                            UpgradeQueueStore.togglePin(
                                context,
                                accountTag,
                                QueuedUpgrade(block.dataId, block.toLevel, block.name, block.cost, block.resource, dur),
                            )
                            selectedBlock = null
                        },
                    ) {
                        Text(stringResource(if (pinned) R.string.timeline_unpin else R.string.timeline_pin))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedBlock = null }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
}

@Composable
private fun TimelineBlockBar(
    block: TimelineBlock,
    showIcon: Boolean,
    showLabel: Boolean,
    showSleepBadge: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val pal = LocalChiefPalette.current
    val shape = RoundedCornerShape(7.dp)
    val (brush, borderColor) = when (block.kind) {
        TimelineBlockKind.ACTIVE -> Brush.horizontalGradient(
            listOf(Color(0xFF2563EB), Color(0xFF3B82F6)),
        ) to Color(0xFF93C5FD)
        TimelineBlockKind.PINNED -> Brush.horizontalGradient(
            listOf(Color(0xFF92400E), Color(0xFFB45309)),
        ) to TavernGold
        TimelineBlockKind.PLANNED -> {
            val base = when (block.resource) {
                0, 3 -> Color(0xFF3A3017)
                1 -> Color(0xFF2F1B3B)
                2 -> Color(0xFF1B2436)
                else -> pal.cardTop
            }
            Brush.horizontalGradient(listOf(base, base.copy(alpha = 0.85f))) to pal.cardBorder
        }
    }
    val icon = if (showIcon) rememberGameIcon(block.dataId, block.toLevel.coerceAtLeast(1), 18.dp, minPx = 48) else null

    Row(
        modifier = modifier
            .clip(shape)
            .background(brush)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (icon != null) {
            Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(16.dp))
        }
        if (showLabel) {
            val prefix = if (block.kind == TimelineBlockKind.PINNED) "★ " else ""
            Text(
                text = "$prefix${block.name} → ${block.toLevel}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (showSleepBadge) {
            Text(
                text = "🌙",
                fontSize = 9.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TimelineInsightPill(text: String, bg: Color, fg: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.5.sp),
        color = fg,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun TimelineLegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun laneShortLabel(lane: TimelineLane): String = when (lane.kind) {
    TimelineLaneKind.BUILDER -> "B${lane.slotIndex}"
    TimelineLaneKind.GOBLIN_BUILDER -> "G"
    TimelineLaneKind.LAB -> stringResource(R.string.timeline_lane_lab)
    TimelineLaneKind.PETS -> stringResource(R.string.planner_lane_pets)
}
