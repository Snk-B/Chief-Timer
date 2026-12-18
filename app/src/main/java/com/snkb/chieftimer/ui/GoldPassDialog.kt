@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.snkb.chieftimer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.GoldPassLogic
import com.snkb.chieftimer.core.GoldPassReduction
import com.snkb.chieftimer.sync.GoldPassStore
import com.snkb.chieftimer.sync.SyncRunner
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGold
import com.snkb.chieftimer.ui.theme.TavernGoldLight
import kotlinx.coroutines.launch

/**
 * "Which pass this month?" Gold Pass with quick-set, separate Builder/Research reductions,
 * optional 50% Re-engagement boost, or Silver (free).
 */
@Composable
fun GoldPassDialog(
    initial: GoldPassStore.Answer,
    onSave: (gold: Boolean, builder: Int, research: Int, reEngagement: Boolean) -> Unit,
    onLater: () -> Unit,
    laterLabel: String = stringResource(R.string.gold_pass_later),
) {
    var gold by remember { mutableStateOf(initial.gold) }
    var builder by remember { mutableStateOf(initial.builder) }
    var research by remember { mutableStateOf(initial.research) }
    var reEngagement by remember { mutableStateOf(initial.reEngagement) }

    AlertDialog(
        onDismissRequest = onLater,
        title = { Text(stringResource(R.string.gold_pass_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.gold_pass_body), style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PassCard(R.drawable.gold_pass, stringResource(R.string.gold_pass_gold), gold, Modifier.weight(1f)) { gold = true }
                    PassCard(R.drawable.silver_pass, stringResource(R.string.gold_pass_silver), !gold, Modifier.weight(1f)) { gold = false }
                }
                if (gold) {
                    PercentRow(stringResource(R.string.gold_pass_set_both), if (builder == research) builder else -1) { p ->
                        builder = p
                        research = p
                    }
                    PercentRow(stringResource(R.string.gold_pass_builder), builder) { builder = it }
                    PercentRow(stringResource(R.string.gold_pass_research), research) { research = it }
                    Text(stringResource(R.string.gold_pass_note), style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { reEngagement = !reEngagement }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(R.string.gold_pass_reengagement), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(R.string.gold_pass_reengagement_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = reEngagement, onCheckedChange = { reEngagement = it })
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(gold, builder, research, reEngagement) }) { Text(stringResource(R.string.gold_pass_save)) } },
        dismissButton = { TextButton(onClick = onLater) { Text(laterLabel) } },
    )
}

@Composable
fun BoostsQuickChip(accountTag: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pal = LocalChiefPalette.current
    var open by rememberSaveable { mutableStateOf(false) }
    val month = remember { GoldPassLogic.monthKey(System.currentTimeMillis() / 1000L) }
    val answer = remember(accountTag, GoldPassStore.version) { GoldPassStore.answer(context, accountTag) }
    val bPct = if (answer.gold) answer.builder else 0
    val rPct = if (answer.gold) answer.research else 0
    val active = answer.gold || answer.reEngagement
    val label = buildString {
        append(stringResource(R.string.boosts_chip_prefix))
        append(": ")
        append("$bPct% / $rPct%")
        if (answer.reEngagement) append(" · +50%")
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(pal.barTrackBg)
            .border(1.dp, if (active) TavernGold.copy(alpha = 0.72f) else pal.barTrackRim, RoundedCornerShape(16.dp))
            .clickable { open = true }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = if (active) "★" else "◇",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (active) TavernGoldLight else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (active) TavernGoldLight else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
    if (open) {
        GoldPassDialog(
            initial = answer,
            laterLabel = stringResource(android.R.string.cancel),
            onSave = { gold, b, r, re ->
                GoldPassStore.save(context, accountTag, month, gold, b, r, re)
                open = false
                scope.launch { SyncRunner.refreshWidgets(context.applicationContext, "app") }
            },
            onLater = { open = false },
        )
    }
}

@Composable
private fun PassCard(image: Int, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Image(painterResource(image), contentDescription = null, modifier = Modifier.size(64.dp))
            Text(label, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun PercentRow(label: String, value: Int, onChange: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            GoldPassReduction.CHOICES.forEachIndexed { i, p ->
                SegmentedButton(
                    selected = value == p,
                    onClick = { onChange(p) },
                    shape = SegmentedButtonDefaults.itemShape(i, GoldPassReduction.CHOICES.size),
                    label = { Text(if (p == 0) stringResource(R.string.gold_pass_off) else "$p%", maxLines = 1, softWrap = false) },
                )
            }
        }
    }
}
