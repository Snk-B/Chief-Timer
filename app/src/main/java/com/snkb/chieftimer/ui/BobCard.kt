package com.snkb.chieftimer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.BobKind
import com.snkb.chieftimer.core.BobPlan
import com.snkb.chieftimer.core.BobRow
import com.snkb.chieftimer.core.Countdown
import com.snkb.chieftimer.data.MaxDataStore
import com.snkb.chieftimer.data.Names
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGold
import com.snkb.chieftimer.ui.theme.TavernGoldLight
import com.snkb.chieftimer.ui.theme.TavernGreenLight
import java.util.Locale

private fun bobDuration(seconds: Long, dayUnit: String): String {
    val days = seconds / 86_400L
    return if (days >= 1L) String.format(Locale.US, "%,d %s", days, dayUnit) else Countdown.text(seconds, dayUnit)
}

/** Compact 3D chip shown on the Timers tab until B.O.B is unlocked; opens the step-by-step planner sheet. */
@Composable
internal fun BobQuickChip(plan: BobPlan, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val pal = LocalChiefPalette.current
    val bobBmp = rememberGameIcon(1000064, null, 20.dp)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(pal.barTrackBg)
            .border(1.dp, TavernGold.copy(alpha = 0.72f), RoundedCornerShape(16.dp))
            .clickable { open = true }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (bobBmp != null) {
            Image(bobBmp, contentDescription = null, filterQuality = FilterQuality.High, modifier = Modifier.size(18.dp))
        }
        Text(
            text = stringResource(R.string.bob_chip, plan.doneCount, plan.rows.size),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = TavernGoldLight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (open) {
        BobPlanSheet(plan = plan, onDismiss = { open = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BobPlanSheet(plan: BobPlan, onDismiss: () -> Unit) {
    val pal = LocalChiefPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = pal.cardBot,
        contentColor = Color.White,
    ) {
        val sheetScroll = rememberScrollState()
        // Disable overscroll stretch inside the sheet so pulling down to close doesn't jiggle.
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.LocalOverscrollFactory provides null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .scrollBlur(rememberScrollBlur(sheetScroll))
                    .verticalScroll(sheetScroll)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ClashOutlinedText(
                    text = stringResource(R.string.bob_title),
                    fontSize = 19.sp,
                    color = TavernGoldLight,
                    strokeWidth = 4.5f,
                    maxLines = 2,
                )
                BobPlanDetailBody(plan = plan)
            }
        }
    }
}

/** Detailed 3D Tavern planner card inside Plan -> Road to max showing all 7 B.O.B steps & fastest picks. */
@Composable
internal fun BobPlannerCard(plan: BobPlan, modifier: Modifier = Modifier) {
    val pal = LocalChiefPalette.current
    val icon = rememberGameIcon(1000064, null, 40.dp, minPx = 128)
    var open by rememberSaveable { mutableStateOf(false) }

    TavernStoneCard(
        contentPadding = PaddingValues(0.dp),
        modifier = modifier,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable { open = !open }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TavernIconFrame(size = 44.dp) {
                    if (icon != null) {
                        Image(icon, contentDescription = null, filterQuality = FilterQuality.High, modifier = Modifier.size(34.dp))
                    } else {
                        Image(painterResource(R.drawable.road_builders), contentDescription = null, modifier = Modifier.size(30.dp))
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ClashOutlinedText(
                        text = stringResource(R.string.bob_title),
                        fontSize = 16.5.sp,
                        color = Color.White,
                        strokeWidth = 4.5f,
                    )
                    Text(
                        text = if (plan.unlocked) {
                            stringResource(R.string.bob_unlocked)
                        } else {
                            stringResource(R.string.bob_progress, plan.doneCount, plan.rows.size)
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (plan.unlocked) TavernGreenLight else pal.accentLight,
                    )
                }
                Text(
                    text = if (open) "▴" else "▾",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            TavernWavyTubeBar(
                progress = if (plan.unlocked || plan.rows.isEmpty()) 1f else (plan.doneCount.toFloat() / plan.rows.size.toFloat()).coerceIn(0f, 1f),
                tone = TavernBarTone.GREEN,
            )

            AnimatedVisibility(open) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BobPlanDetailBody(plan = plan)
                }
            }
        }
    }
}

@Composable
private fun BobPlanDetailBody(plan: BobPlan) {
    val context = LocalContext.current
    val dayUnit = stringResource(R.string.time_day_short)
    val dataVersion = MaxDataStore.version
    val names = remember(dataVersion) { Names.get(context) }

    if (plan.unlocked) {
        Text(
            text = stringResource(R.string.bob_unlocked),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = TavernGreenLight,
        )
    } else {
        Text(
            text = stringResource(
                R.string.bob_total,
                bobDuration(plan.remainingSeconds, dayUnit),
                compact(plan.builderGold),
                compact(plan.gold),
            ),
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = TavernGoldLight,
        )
    }

    val firstNext = plan.next
    plan.rows.sortedBy { it.done }.forEach { row ->
        BobPlanRowView(
            row = row,
            highlight = !plan.unlocked && row == firstNext,
            nameOf = names::name,
            dayUnit = dayUnit,
        )
    }

    Text(
        text = stringResource(R.string.bob_note),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun BobPlanRowView(
    row: BobRow,
    highlight: Boolean,
    nameOf: (Int) -> String,
    dayUnit: String,
) {
    val pal = LocalChiefPalette.current
    val bmp = if (row.itemId != 0) rememberGameIcon(row.itemId, null, 34.dp) else null
    val title = when (row.kind) {
        BobKind.GEAR_UP -> stringResource(R.string.bob_gear_up_item, nameOf(row.itemId))
        BobKind.TROOP -> stringResource(R.string.bob_troop)
        BobKind.DEFENCE -> stringResource(R.string.bob_defense)
        BobKind.HEROES -> stringResource(R.string.bob_heroes)
        BobKind.CONTROL -> stringResource(R.string.bob_control)
    }
    val detail = when {
        row.done -> stringResource(R.string.bob_done)
        row.kind == BobKind.GEAR_UP -> stringResource(R.string.bob_gear_up_left, bobDuration(row.seconds, dayUnit), compact(row.cost))
        row.kind == BobKind.HEROES -> stringResource(R.string.bob_row_levels, row.have, row.need) +
            if (row.machineTarget > 0) " · " + stringResource(R.string.bob_hero_split, row.machineTarget, row.copterTarget) else ""
        else -> stringResource(R.string.bob_row_levels, row.have, row.need)
    }

    val borderCol = when {
        row.done -> TavernGreenLight.copy(alpha = 0.65f)
        highlight -> TavernGold
        else -> pal.barTrackRim
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlight) pal.ribbonEdge.copy(alpha = 0.45f) else pal.barTrackBg)
            .border(1.dp, borderCol, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TavernIconFrame(size = 38.dp) {
            if (bmp != null) {
                Image(bmp, contentDescription = null, filterQuality = FilterQuality.High, modifier = Modifier.size(30.dp))
            } else {
                Image(painterResource(R.drawable.road_builders), contentDescription = null, modifier = Modifier.size(26.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (row.done) TavernGreenLight else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (row.done) {
                    Text(
                        text = "✓",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = TavernGreenLight,
                    )
                }
            }
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = if (row.done) TavernGreenLight else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!row.done && (row.kind == BobKind.TROOP || row.kind == BobKind.DEFENCE) && row.itemId != 0) {
                Text(
                    text = stringResource(R.string.bob_quickest, nameOf(row.itemId)),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TavernGoldLight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!row.done && row.kind != BobKind.GEAR_UP && (row.seconds > 0L || row.cost > 0L)) {
                val stats = listOfNotNull(
                    row.seconds.takeIf { it > 0L }?.let { bobDuration(it, dayUnit) },
                    row.cost.takeIf { it > 0L }?.let { stringResource(R.string.bob_builder_gold, compact(it)) },
                ).joinToString(" · ")
                Text(
                    text = stats,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            row.needsBuilderHall?.takeIf { !row.done }?.let { bhNeed ->
                Text(
                    text = stringResource(R.string.bob_needs_bh, bhNeed),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFFFF8A80),
                    maxLines = 1,
                )
            }
        }
    }
}
