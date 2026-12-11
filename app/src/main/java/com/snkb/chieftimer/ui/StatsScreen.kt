@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.snkb.chieftimer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.AccountMeta
import com.snkb.chieftimer.online.ClanViews
import com.snkb.chieftimer.online.OnlinePrefsStore
import com.snkb.chieftimer.online.PlayerAchievement
import com.snkb.chieftimer.online.PlayerProfile
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGold
import java.text.NumberFormat
import java.util.Locale

private enum class AchievementFilter { ALL, IN_PROGRESS, COMPLETED }

@Composable
fun StatsScreen(
    selectedTag: String?,
    accounts: List<AccountMeta>,
) {
    val context = LocalContext.current
    val p = LocalChiefPalette.current
    val listState = rememberLazyListState()
    val blur = rememberScrollBlur(listState)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onMuted = MaterialTheme.colorScheme.onSurfaceVariant

    val storeVersion = OnlinePrefsStore.version.intValue
    val activeTag = selectedTag ?: accounts.firstOrNull()?.tag
    val hasKey = remember(storeVersion) { OnlinePrefsStore.hasApiKey(context) }
    val store = remember(storeVersion) { OnlinePrefsStore.load(context) }
    val cache = remember(store, activeTag) { store.of(activeTag) }
    val profile = remember(cache) { ClanViews.profile(cache) }

    var filter by rememberSaveable { mutableStateOf(AchievementFilter.ALL) }

    val sections = remember(profile, filter) {
        val list = profile?.achievements.orEmpty().filter {
            when (filter) {
                AchievementFilter.ALL -> true
                AchievementFilter.IN_PROGRESS -> !it.completed
                AchievementFilter.COMPLETED -> it.completed
            }
        }
        listOf("home", "builderBase", "clanCapital").mapNotNull { v ->
            val items = list.filter { it.village == v }
            if (items.isEmpty()) null else v to items
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .scrollBlur(blur),
        contentPadding = listPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!hasKey) {
            item(key = "stats_no_key") {
                TavernStoneCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Image(painterResource(R.drawable.game_xp), contentDescription = null, modifier = Modifier.size(30.dp))
                            ClashOutlinedText(text = stringResource(R.string.clash_tab_stats), color = TavernGold, fontSize = 16.sp)
                        }
                        Text(
                            text = stringResource(R.string.online_widget_no_key),
                            style = MaterialTheme.typography.bodyMedium,
                            color = onMuted,
                        )
                    }
                }
            }
            return@LazyColumn
        }

        if (profile == null) {
            item(key = "stats_empty") {
                TavernStoneCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.stats_no_data),
                        style = MaterialTheme.typography.bodyMedium,
                        color = onMuted,
                    )
                }
            }
            return@LazyColumn
        }

        item(key = "stats_profile") {
            ProfileSummaryCard(profile = profile)
        }

        item(key = "stats_filters") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val tabs = listOf(
                    AchievementFilter.ALL to R.string.stats_filter_all,
                    AchievementFilter.IN_PROGRESS to R.string.stats_filter_progress,
                    AchievementFilter.COMPLETED to R.string.stats_filter_done,
                )
                tabs.forEach { (f, res) ->
                    val selected = filter == f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) TavernGold.copy(alpha = 0.22f) else p.cardMid.copy(alpha = 0.65f))
                            .border(
                                width = 1.dp,
                                color = if (selected) TavernGold else p.cardBorder.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable { filter = f }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(res),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) TavernGold else onSurface,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        sections.forEach { (village, list) ->
            item(key = "sec_$village") {
                val titleRes = when (village) {
                    "builderBase" -> R.string.road_village_bb
                    "clanCapital" -> R.string.clan_tab_capital
                    else -> R.string.road_village_home
                }
                ClashOutlinedText(
                    text = stringResource(titleRes),
                    color = TavernGold,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            items(list, key = { a -> "${village}_${a.name}" }) { ach ->
                AchievementRowCard(a = ach)
            }
        }
    }
}

@Composable
private fun ProfileSummaryCard(profile: PlayerProfile) {
    val onMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val nf = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    val clanBadge = rememberRemoteImage(profile.clan?.badgeUrls?.small, profile.clan?.badgeUrls?.medium)
    TavernStoneCard(modifier = Modifier.fillMaxWidth(), highlighted = true) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (clanBadge != null) {
                    Image(bitmap = clanBadge, contentDescription = null, modifier = Modifier.size(38.dp))
                } else {
                    Image(painterResource(R.drawable.game_xp), contentDescription = null, modifier = Modifier.size(34.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    ClashOutlinedText(text = profile.name, color = TavernGold, fontSize = 17.sp, maxLines = 1)
                    val sub = listOfNotNull(
                        profile.leagueTier?.name?.takeIf { it.isNotBlank() },
                        profile.clan?.name?.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    if (sub.isNotBlank()) {
                        Text(text = sub, style = MaterialTheme.typography.bodySmall, color = onMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Image(painterResource(R.drawable.game_xp), contentDescription = null, modifier = Modifier.size(20.dp))
                    Text("${profile.expLevel}", style = MaterialTheme.typography.titleSmall, color = TavernGold, fontWeight = FontWeight.Bold)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatChip(R.drawable.game_trophy, nf.format(profile.trophies), Modifier.weight(1f))
                StatChip(R.drawable.game_trophy_best, nf.format(profile.bestTrophies), Modifier.weight(1f))
                StatChip(R.drawable.game_war_star, nf.format(profile.warStars), Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatChip(R.drawable.game_donated, nf.format(profile.donations), Modifier.weight(1f))
                StatChip(R.drawable.game_received, nf.format(profile.donationsReceived), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StatChip(iconRes: Int, text: String, modifier: Modifier = Modifier) {
    val p = LocalChiefPalette.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(p.cardMid.copy(alpha = 0.55f))
            .border(1.dp, p.cardBorder.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Image(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(16.dp))
        Text(
            text = " $text",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AchievementRowCard(a: PlayerAchievement) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val nf = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }

    TavernStoneCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(1.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (i in 1..3) {
                        Image(
                            painter = painterResource(if (i <= a.shownStars) R.drawable.game_war_star else R.drawable.game_no_star),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(a.name, style = MaterialTheme.typography.titleSmall, color = onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (a.info.isNotBlank()) {
                        Text(a.info, style = MaterialTheme.typography.bodySmall, color = onMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(max = 115.dp)) {
                    val line = a.completionInfo?.takeIf { it.isNotBlank() }
                        ?: if (a.completed) stringResource(R.string.stats_completed)
                        else "${nf.format(a.value)} / ${nf.format(a.target)}"
                    Text(
                        text = line,
                        style = MaterialTheme.typography.labelSmall,
                        color = onMuted,
                        textAlign = TextAlign.End,
                    )
                    if (a.completed) {
                        Image(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                }
            }
            if (!a.completed) {
                LinearProgressIndicator(
                    progress = { a.progress },
                    color = TavernGold,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
