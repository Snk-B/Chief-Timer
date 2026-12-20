@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.snkb.chieftimer.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.AccountMeta
import com.snkb.chieftimer.core.AppSettings
import com.snkb.chieftimer.online.ClanViews
import com.snkb.chieftimer.online.CocClient
import com.snkb.chieftimer.online.OnlinePrefsStore
import com.snkb.chieftimer.online.OnlineRefresher
import com.snkb.chieftimer.online.RankedView
import com.snkb.chieftimer.online.RankedZone
import com.snkb.chieftimer.online.TierIcons
import com.snkb.chieftimer.online.WarView
import com.snkb.chieftimer.online.parseApiTime
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGold
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun OnlineScreen(
    settings: AppSettings,
    selectedTag: String?,
    accounts: List<AccountMeta>,
    nowState: State<Long>,
    onSettingsChange: ((AppSettings) -> AppSettings) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = LocalChiefPalette.current
    val listState = rememberLazyListState()
    val blur = rememberScrollBlur(listState)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onMuted = MaterialTheme.colorScheme.onSurfaceVariant

    val storeVersion = OnlinePrefsStore.version.intValue
    val activeTag = selectedTag ?: accounts.firstOrNull()?.tag
    val activeName = accounts.firstOrNull { it.tag == activeTag }?.displayName
        ?: settings.playerName?.takeIf { it.isNotBlank() }
        ?: activeTag.orEmpty()

    val hasKey = remember(storeVersion) { OnlinePrefsStore.hasApiKey(context) }
    val savedKey = remember(storeVersion) { OnlinePrefsStore.apiKey(context).orEmpty() }
    val store = remember(storeVersion) { OnlinePrefsStore.load(context) }
    val cache = remember(store, activeTag) { store.of(activeTag) }
    val nowMinute by remember(nowState) { derivedStateOf { nowState.value / 60L } }
    val now = nowMinute * 60L
    val warView = remember(activeName, cache, hasKey, now) { WarView.build(activeName, cache, hasKey, now) }
    val rankedView = remember(activeName, cache, hasKey, now) { RankedView.build(activeName, cache, hasKey, now) }
    val goldPass = remember(cache) { ClanViews.goldPass(cache) }
    var warReminderOn by remember(storeVersion) { mutableStateOf(OnlinePrefsStore.warReminderEnabled(context)) }

    var apiKeyInput by remember(savedKey) { mutableStateOf(savedKey) }
    var busy by remember { mutableStateOf(false) }
    var guideExpanded by rememberSaveable { mutableStateOf(!hasKey) }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .scrollBlur(blur),
        contentPadding = listPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Live Clan War / CWL Card
        item(key = "online_war") {
            val canExpandWar = warView.stats != null && warView.stats.phase != com.snkb.chieftimer.online.WarView.Phase.PREPARATION
            var warExpanded by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
            TavernStoneCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (canExpandWar) Modifier.clickable { warExpanded = !warExpanded } else Modifier),
                highlighted = warView.stats != null,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Image(
                                painter = androidx.compose.ui.res.painterResource(R.drawable.game_clan_war),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                            ClashOutlinedText(
                                text = warView.stats?.titleText ?: stringResource(R.string.online_war_title),
                                color = TavernGold,
                                fontSize = 16.sp,
                            )
                        }
                        val stats = warView.stats
                        if (stats != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = stats.stateText(now),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TavernGold,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (canExpandWar) {
                                    Text(
                                        text = if (warExpanded) "▴" else "▾",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = onMuted,
                                    )
                                }
                            }
                        }
                    }

                    val stats = warView.stats
                    if (stats == null) {
                        Text(
                            text = localizeWarMessage(context, warView.message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = onMuted,
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(p.cardMid.copy(alpha = 0.65f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stats.us.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stats.us.destructionText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = onMuted,
                                )
                            }
                            ClashOutlinedText(
                                text = stats.scoreText,
                                color = if (stats.leading) TavernGold else onSurface,
                                fontSize = 20.sp,
                                modifier = Modifier.padding(horizontal = 10.dp),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.End,
                            ) {
                                Text(
                                    text = stats.them.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stats.them.destructionText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = onMuted,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StatPill(
                                text = stats.myAttacksText,
                                highlight = stats.myAttacksLeft > 0,
                                modifier = Modifier.weight(1f),
                            )
                            StatPill(
                                text = stats.clanAttacksText,
                                highlight = false,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        androidx.compose.animation.AnimatedVisibility(visible = warExpanded && canExpandWar) {
                            val ourAttacks = stats.attacks.filter { it.ours }
                            val theirAttacks = stats.attacks.filterNot { it.ours }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                androidx.compose.material3.HorizontalDivider(color = onMuted.copy(alpha = 0.25f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Image(
                                        painter = androidx.compose.ui.res.painterResource(R.drawable.game_sword),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.war_details_ours),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TavernGold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "${ourAttacks.size}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = onMuted,
                                    )
                                }
                                if (ourAttacks.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.war_details_none),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = onMuted,
                                    )
                                } else {
                                    ourAttacks.forEach { atk ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(p.cardMid.copy(alpha = 0.45f))
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.war_details_line, atk.attacker, atk.defender.ifBlank { "?" }),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = "${"★".repeat(atk.stars.coerceIn(0, 3))} ${atk.destructionText}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = TavernGold,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                                androidx.compose.material3.HorizontalDivider(color = onMuted.copy(alpha = 0.25f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Image(
                                        painter = androidx.compose.ui.res.painterResource(R.drawable.game_shield),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.war_details_theirs),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "${theirAttacks.size}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = onMuted,
                                    )
                                }
                                if (theirAttacks.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.war_details_none),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = onMuted,
                                    )
                                } else {
                                    theirAttacks.forEach { atk ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(p.cardMid.copy(alpha = 0.45f))
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.war_details_line, atk.attacker, atk.defender.ifBlank { "?" }),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = "${"★".repeat(atk.stars.coerceIn(0, 3))} ${atk.destructionText}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = onMuted,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (warView.footer.isNotBlank()) {
                            Text(
                                text = warView.footer,
                                style = MaterialTheme.typography.labelSmall,
                                color = onMuted,
                            )
                        }
                    }
                }
            }
        }

        // 2. Live Ranked League Card
        item(key = "online_ranked") {
            TavernStoneCard(
                modifier = Modifier.fillMaxWidth(),
                highlighted = rankedView.stats != null,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Image(
                                painter = androidx.compose.ui.res.painterResource(R.drawable.game_trophy),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                            ClashOutlinedText(
                                text = stringResource(R.string.online_ranked_title),
                                color = TavernGold,
                                fontSize = 16.sp,
                            )
                        }
                        val stats = rankedView.stats
                        if (stats != null && stats.weekLeftText.isNotBlank()) {
                            Text(
                                text = stats.weekLeftText,
                                style = MaterialTheme.typography.labelMedium,
                                color = onMuted,
                            )
                        }
                    }

                    val stats = rankedView.stats
                    if (stats == null) {
                        Text(
                            text = localizeRankedMessage(context, rankedView.message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = onMuted,
                        )
                    } else {
                        val tierBmp by produceState<Bitmap?>(
                            initialValue = TierIcons.cachedBitmap(stats.tierId),
                            key1 = stats.tierId,
                        ) {
                            if (value == null) {
                                value = withContext(Dispatchers.IO) { TierIcons.bitmap(context, stats.tierId) }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(p.cardMid.copy(alpha = 0.65f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            tierBmp?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = stats.tierName,
                                    modifier = Modifier.size(38.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stats.tierName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = onMuted,
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val rankLabel = if (stats.tiedWith > 0) {
                                        "#${stats.rank}–${stats.worstRank}/${stats.groupSize}"
                                    } else {
                                        "#${stats.rank}/${stats.groupSize}"
                                    }
                                    ClashOutlinedText(
                                        text = rankLabel,
                                        color = onSurface,
                                        fontSize = 17.sp,
                                    )
                                    val (zoneSymbol, zoneColor) = when (stats.zone) {
                                        RankedZone.PROMOTE -> " ▲" to Color(0xFF66E272)
                                        RankedZone.DEMOTE -> " ▼" to Color(0xFFFF6B6B)
                                        RankedZone.STAY -> " =" to onMuted
                                        null -> "" to onMuted
                                    }
                                    if (zoneSymbol.isNotEmpty()) {
                                        Text(
                                            text = zoneSymbol,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = zoneColor,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                            ClashOutlinedText(
                                text = "🏆 ${stats.trophies}",
                                color = TavernGold,
                                fontSize = 18.sp,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val defSign = if (stats.defenseTrophies >= 0) "+${stats.defenseTrophies}" else "${stats.defenseTrophies}"
                            StatPill(
                                text = "⚔ +${stats.attackTrophies}  🛡 $defSign",
                                highlight = false,
                                modifier = Modifier.weight(1f),
                            )
                            StatPill(
                                text = "⚔ ${stats.attacks}  🛡 ${stats.defenses}",
                                highlight = false,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        if (stats.last.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                stats.last.take(5).forEach { b ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(p.cardMid.copy(alpha = 0.45f))
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "${if (b.attack) "⚔" else "🛡"} ${b.opponent}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        val delta = if (b.trophies >= 0) "+${b.trophies}" else "${b.trophies}"
                                        Text(
                                            text = "${"★".repeat(b.stars.coerceIn(0, 3))} $delta",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (b.attack) TavernGold else onMuted,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }

                        if (rankedView.footer.isNotBlank()) {
                            Text(
                                text = rankedView.footer,
                                style = MaterialTheme.typography.labelSmall,
                                color = onMuted,
                            )
                        }
                    }
                }
            }
        }

        // Official Gold Pass Season Card (when cached from API)
        if (hasKey && goldPass?.endTime != null) {
            item(key = "online_gold_pass") {
                val endLabel = remember(goldPass.endTime) {
                    parseApiTime(goldPass.endTime)?.let { sec ->
                        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                            .withLocale(Locale.getDefault())
                            .format(Instant.ofEpochSecond(sec).atZone(ZoneId.systemDefault()))
                    }
                }
                if (endLabel != null) {
                    TavernStoneCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Image(
                                painter = androidx.compose.ui.res.painterResource(R.drawable.game_gold_pass),
                                contentDescription = null,
                                modifier = Modifier.size(26.dp),
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.online_gold_pass_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TavernGold,
                                )
                                Text(
                                    text = stringResource(R.string.online_gold_pass_ends, endLabel),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = onMuted,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Optional Clash of Clans API Configuration Card
        item(key = "online_api_card") {
            var apiCardOpen by remember(hasKey) { mutableStateOf(hasKey) }
            TavernStoneCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            ClashOutlinedText(
                                text = stringResource(R.string.online_api_card_title),
                                color = onSurface,
                                fontSize = 16.sp,
                            )
                            Text(
                                text = stringResource(R.string.online_api_optional_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = onMuted,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = apiCardOpen,
                            onCheckedChange = { apiCardOpen = it },
                        )
                    }
                    if (apiCardOpen) {

                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = { Text(stringResource(R.string.online_api_key_label)) },
                        placeholder = { Text(stringResource(R.string.online_api_key_hint)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Clash3DButton(
                            style = ClashButtonStyle.GREEN,
                            enabled = !busy && apiKeyInput.isNotBlank(),
                            onClick = {
                                busy = true
                                OnlinePrefsStore.setApiKey(context, apiKeyInput)
                                scope.launch {
                                    try {
                                        OnlineRefresher.applyKeyState(context)
                                        OnlineRefresher.run(context, "setup")
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            ClashOutlinedText(
                                text = if (busy) stringResource(R.string.online_refreshing) else stringResource(R.string.online_api_save),
                                fontSize = 13.sp,
                            )
                        }
                        if (hasKey) {
                            Clash3DButton(
                                style = ClashButtonStyle.STONE,
                                enabled = !busy,
                                onClick = {
                                    busy = true
                                    scope.launch {
                                        try {
                                            OnlineRefresher.run(context, "manual")
                                        } finally {
                                            busy = false
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                ClashOutlinedText(
                                    text = stringResource(R.string.online_api_refresh_now),
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }

                    if (hasKey) {
                        Clash3DButton(
                            style = ClashButtonStyle.STONE,
                            enabled = !busy,
                            onClick = {
                                apiKeyInput = ""
                                OnlinePrefsStore.setApiKey(context, null)
                                scope.launch {
                                    OnlineRefresher.applyKeyState(context)
                                    OnlineRefresher.refreshOnlineWidgets(context)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            ClashOutlinedText(
                                text = stringResource(R.string.online_api_remove),
                                fontSize = 13.sp,
                            )
                        }
                    }

                    // Refresh Interval Pills
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.online_refresh_interval_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = onSurface,
                        )
                        val intervals = listOf(15, 30, 60)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            intervals.forEach { mins ->
                                val selected = settings.onlineRefreshMinutes == mins
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) TavernGold.copy(alpha = 0.22f) else p.cardMid.copy(alpha = 0.55f))
                                        .border(
                                            width = 1.dp,
                                            color = if (selected) TavernGold else p.cardBorder.copy(alpha = 0.4f),
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                        .clickable {
                                            onSettingsChange { it.copy(onlineRefreshMinutes = mins) }
                                            if (hasKey) OnlineRefresher.schedule(context, mins)
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.online_refresh_minutes, mins),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) TavernGold else onSurface,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    )
                                }
                            }
                        }
                    }

                    // 2-hour War Reminder Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.online_war_reminder_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = onSurface,
                            )
                            Text(
                                text = stringResource(R.string.online_war_reminder_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = onMuted,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = warReminderOn,
                            onCheckedChange = { on ->
                                warReminderOn = on
                                OnlinePrefsStore.setWarReminderEnabled(context, on)
                                scope.launch { OnlineRefresher.checkWarReminders(context, allowRefresh = false) }
                            },
                        )
                    }

                    // Expandable API Key Guide
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(p.cardMid.copy(alpha = 0.5f))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { guideExpanded = !guideExpanded },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.online_guide_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = TavernGold,
                            )
                            Text(
                                text = if (guideExpanded) "▲" else "▼",
                                style = MaterialTheme.typography.labelLarge,
                                color = onMuted,
                            )
                        }

                        AnimatedVisibility(visible = guideExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.online_guide_steps, CocClient.PROXY_IP),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = onSurface,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Clash3DButton(
                                        style = ClashButtonStyle.STONE,
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("RoyaleAPI Proxy IP", CocClient.PROXY_IP))
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.online_guide_ip_copied, CocClient.PROXY_IP),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        ClashOutlinedText(
                                            text = stringResource(R.string.online_guide_copy_ip),
                                            fontSize = 12.sp,
                                        )
                                    }
                                    Clash3DButton(
                                        style = ClashButtonStyle.GOLD,
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://developer.clashofclans.com")),
                                                )
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        ClashOutlinedText(
                                            text = stringResource(R.string.online_guide_open_portal),
                                            fontSize = 12.sp,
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
}

@Composable
private fun StatPill(
    text: String,
    highlight: Boolean,
    modifier: Modifier = Modifier,
) {
    val p = LocalChiefPalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (highlight) TavernGold.copy(alpha = 0.2f) else p.cardMid.copy(alpha = 0.55f))
            .border(
                width = 1.dp,
                color = if (highlight) TavernGold else p.cardBorder.copy(alpha = 0.35f),
                shape = RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (highlight) TavernGold else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun localizeWarMessage(ctx: Context, message: String?): String = when (message) {
    WarView.NO_KEY -> ctx.getString(R.string.online_widget_no_key)
    WarView.LOADING -> ctx.getString(R.string.online_widget_loading)
    WarView.NOT_IN_CLAN -> ctx.getString(R.string.online_war_not_in_clan)
    WarView.PRIVATE -> ctx.getString(R.string.online_war_private)
    WarView.NOT_IN_WAR -> ctx.getString(R.string.online_war_not_in_war)
    WarView.NO_DATA, null -> ctx.getString(R.string.online_war_no_data)
    else -> message
}

private fun localizeRankedMessage(ctx: Context, message: String?): String = when (message) {
    RankedView.NO_KEY -> ctx.getString(R.string.online_widget_no_key)
    RankedView.LOADING -> ctx.getString(R.string.online_widget_loading)
    RankedView.NOT_RANKED -> ctx.getString(R.string.online_ranked_unranked)
    RankedView.NO_DATA, null -> ctx.getString(R.string.online_ranked_no_data)
    else -> message
}
