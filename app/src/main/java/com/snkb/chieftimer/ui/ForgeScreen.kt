package com.snkb.chieftimer.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.Countdown
import com.snkb.chieftimer.core.normalizeTag
import com.snkb.chieftimer.core.DurationFormat
import com.snkb.chieftimer.locale.LanguageManager
import com.snkb.chieftimer.sync.GoldPassStore
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGoldLight
import com.snkb.chieftimer.ui.theme.TavernGreenLight
import java.util.Locale

private const val FORGE_BASE_SECONDS = 3L * 86_400L

internal object ForgeStore {
    private const val PREFS = "forge_slots"
    private fun key(tag: String, slot: Int) = "${normalizeTag(tag)}:slot_$slot"

    fun finishAt(context: Context, tag: String, slot: Int): Long =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(key(tag, slot), 0L)

    fun start(context: Context, tag: String, slot: Int, finishEpoch: Long) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(key(tag, slot), finishEpoch).apply()
    }

    fun clearAll(context: Context, tag: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ed = prefs.edit()
        for (s in 0..4) ed.remove(key(tag, s))
        ed.apply()
    }
}

internal fun LazyListScope.statusForgeItems(
    accountTag: String?,
    nowState: State<Long>,
) {
    item(key = "forge_content") {
        val context = LocalContext.current
        val pal = LocalChiefPalette.current
        val tag = accountTag.orEmpty()
        val gpVersion = GoldPassStore.version
        val gp = remember(tag, gpVersion) { GoldPassStore.reduction(context, tag) }
        val factor = gp.effectiveFactor(gp.builderPercent)
        val durationSec = Math.round(FORGE_BASE_SECONDS * factor).coerceAtLeast(60L)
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
        var refreshNonce by remember { mutableIntStateOf(0) }
        val now = nowState.value
        val effectiveNow = if (now > 0L) now else System.currentTimeMillis() / 1000L

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TavernStoneCard(verticalSpacing = 4.dp) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    ClashOutlinedText(text = stringResource(R.string.forge_slots_title), fontSize = 17.sp, color = pal.accent, strokeWidth = 4.5f)
                    Clash3DButton(
                        onClick = { ForgeStore.clearAll(context, tag); refreshNonce++ },
                        style = ClashButtonStyle.STONE,
                        minHeight = 32.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        ClashOutlinedText(stringResource(R.string.forge_clear), fontSize = 12.sp, color = Color.White, strokeWidth = 3.5f)
                    }
                }
                Text(
                    text = stringResource(R.string.forge_conversion_note, DurationFormat.formatCompact(durationSec, units)),
                    style = MaterialTheme.typography.bodySmall,
                    color = pal.accentLight,
                )
                for (slot in 0..4) {
                    val finishAt = remember(tag, slot, refreshNonce) { ForgeStore.finishAt(context, tag, slot) }
                    val rem = (finishAt - effectiveNow).coerceAtLeast(0L)
                    val label = if (slot == 0) stringResource(R.string.forge_slot_auto) else stringResource(R.string.forge_slot_n, slot)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(label, style = MaterialTheme.typography.titleSmall, color = Color.White)
                            Text(
                                text = when {
                                    finishAt == 0L -> stringResource(R.string.forge_slot_idle)
                                    rem == 0L -> stringResource(R.string.forge_slot_done)
                                    else -> Countdown.text(rem, dayUnit)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (rem > 0L) pal.accentLight else TavernGreenLight,
                            )
                        }
                        Clash3DButton(
                            onClick = {
                                if (finishAt == 0L || rem == 0L) ForgeStore.start(context, tag, slot, effectiveNow + durationSec)
                                else ForgeStore.start(context, tag, slot, 0L)
                                refreshNonce++
                            },
                            style = if (rem > 0L) ClashButtonStyle.STONE else ClashButtonStyle.GOLD,
                            minHeight = 34.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            ClashOutlinedText(stringResource(if (rem > 0L) R.string.forge_stop else R.string.forge_start), fontSize = 12.sp, color = Color.White, strokeWidth = 3.5f)
                        }
                    }
                    if (slot < 4) HorizontalDivider(color = pal.barTrackRim.copy(alpha = 0.45f))
                }
            }

            TavernStoneCard(verticalSpacing = 4.dp) {
                ClashOutlinedText(text = stringResource(R.string.forge_rates_title), fontSize = 17.sp, color = pal.accent, strokeWidth = 4.5f)
                ForgeRateRow(stringResource(R.string.resource_gold), Math.round(7_200_000L * factor), 2400)
                ForgeRateRow(stringResource(R.string.resource_elixir), Math.round(7_200_000L * factor), 2400)
                ForgeRateRow(stringResource(R.string.resource_dark_elixir), Math.round(72_000L * factor), 2400)
                ForgeRateRow(stringResource(R.string.forge_builder_gold), Math.round(2_400_000L * factor), 1600)
                ForgeRateRow(stringResource(R.string.forge_builder_elixir), Math.round(2_400_000L * factor), 1600)
                Text(stringResource(R.string.forge_auto_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun ForgeScreen(accountTag: String?, now: Long, modifier: Modifier = Modifier) {
    val nowState = androidx.compose.runtime.rememberUpdatedState(now)
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = listPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        statusForgeItems(accountTag, nowState)
    }
}

@Composable
private fun ForgeRateRow(resource: String, cost: Long, capitalGold: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(resource, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = "${compact(cost)} → $capitalGold ${stringResource(R.string.forge_capital_gold)}",
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = TavernGoldLight,
        )
    }
}
