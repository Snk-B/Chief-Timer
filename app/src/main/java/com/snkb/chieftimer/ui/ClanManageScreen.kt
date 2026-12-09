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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.AccountMeta
import com.snkb.chieftimer.online.ClanDetail
import com.snkb.chieftimer.online.ClanMember
import com.snkb.chieftimer.online.ClanViews
import com.snkb.chieftimer.online.OnlinePrefsStore
import com.snkb.chieftimer.online.RaidSeason
import com.snkb.chieftimer.online.RosterSort
import com.snkb.chieftimer.online.WarLogEntry
import com.snkb.chieftimer.online.parseApiTime
import com.snkb.chieftimer.online.sortMembers
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGold
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private enum class ClanSubView { ROSTER, WAR_LOG, CAPITAL }

@Composable
fun ClanManageScreen(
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
    val clan = remember(cache) { ClanViews.clan(cache) }
    val warLog = remember(cache) { ClanViews.warLog(cache) }
    val warLogPrivate = remember(cache) { ClanViews.warLogPrivate(cache) }
    val raidSeasons = remember(cache) { ClanViews.raidSeasons(cache) }

    var subView by rememberSaveable { mutableStateOf(ClanSubView.ROSTER) }
    var rosterSort by rememberSaveable { mutableStateOf(RosterSort.CLAN_RANK) }
    var sortMenuOpen by remember { mutableStateOf(false) }

    val sortedMembers = remember(clan, rosterSort) {
        clan?.memberList?.let { sortMembers(it, rosterSort) }.orEmpty()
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
            item(key = "clan_no_key") {
                TavernStoneCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Image(
                                painter = painterResource(R.drawable.game_clan_castle),
                                contentDescription = null,
                                modifier = Modifier.size(34.dp),
                            )
                            ClashOutlinedText(
                                text = stringResource(R.string.clash_tab_clan),
                                color = TavernGold,
                                fontSize = 16.sp,
                            )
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

        if (clan == null) {
            item(key = "clan_empty") {
                TavernStoneCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.clan_no_data),
                        style = MaterialTheme.typography.bodyMedium,
                        color = onMuted,
                    )
                }
            }
            return@LazyColumn
        }

        // Clan Header Card
        item(key = "clan_header") {
            ClanHeaderCard(clan = clan)
        }

        // Sub-view Selector: Roster / War Log / Capital
        item(key = "clan_sub_tabs") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val tabs = listOf(
                    ClanSubView.ROSTER to R.string.clan_tab_roster,
                    ClanSubView.WAR_LOG to R.string.clan_tab_war_log,
                    ClanSubView.CAPITAL to R.string.clan_tab_capital,
                )
                tabs.forEach { (view, labelRes) ->
                    val selected = subView == view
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
                            .clickable { subView = view }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) TavernGold else onSurface,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        when (subView) {
            ClanSubView.ROSTER -> {
                item(key = "roster_sort_bar") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.clan_roster_count, sortedMembers.size),
                            style = MaterialTheme.typography.titleSmall,
                            color = onSurface,
                        )
                        Box {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(p.cardMid.copy(alpha = 0.7f))
                                    .border(1.dp, p.cardBorder.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .clickable { sortMenuOpen = true }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.clan_sort_label, sortLabel(rosterSort)),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TavernGold,
                                )
                                Text("▾", color = TavernGold, style = MaterialTheme.typography.labelMedium)
                            }
                            DropdownMenu(
                                expanded = sortMenuOpen,
                                onDismissRequest = { sortMenuOpen = false },
                            ) {
                                RosterSort.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(sortLabel(option)) },
                                        onClick = {
                                            rosterSort = option
                                            sortMenuOpen = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                items(sortedMembers, key = { it.tag }) { member ->
                    RosterMemberRow(member = member, sort = rosterSort)
                }
            }

            ClanSubView.WAR_LOG -> {
                if (warLogPrivate || !clan.isWarLogPublic) {
                    item(key = "warlog_private") {
                        TavernStoneCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(R.string.online_war_private),
                                style = MaterialTheme.typography.bodyMedium,
                                color = onMuted,
                            )
                        }
                    }
                } else if (warLog.isEmpty()) {
                    item(key = "warlog_empty") {
                        TavernStoneCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(R.string.clan_war_log_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = onMuted,
                            )
                        }
                    }
                } else {
                    items(warLog.size, key = { idx -> "wl_$idx" }) { idx ->
                        WarLogRowCard(entry = warLog[idx])
                    }
                }
            }

            ClanSubView.CAPITAL -> {
                val season = raidSeasons.firstOrNull()
                if (season == null) {
                    item(key = "capital_empty") {
                        TavernStoneCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(R.string.clan_capital_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = onMuted,
                            )
                        }
                    }
                } else {
                    item(key = "capital_summary") {
                        RaidSeasonCard(season = season)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClanHeaderCard(clan: ClanDetail) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val badge = rememberRemoteImage(clan.badgeUrls?.medium, clan.badgeUrls?.small)
    TavernStoneCard(modifier = Modifier.fillMaxWidth(), highlighted = true) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (badge != null) {
                    Image(bitmap = badge, contentDescription = clan.name, modifier = Modifier.size(48.dp))
                } else {
                    Image(painterResource(R.drawable.game_clan_castle), contentDescription = null, modifier = Modifier.size(48.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    ClashOutlinedText(text = clan.name, color = TavernGold, fontSize = 17.sp, maxLines = 1)
                    Text(
                        text = stringResource(R.string.clan_header_sub, clan.clanLevel, clan.members),
                        style = MaterialTheme.typography.bodySmall,
                        color = onMuted,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconStatBadge(
                    iconRes = R.drawable.game_clan_war,
                    text = "${clan.warWins}W · ${clan.warLosses}L · ${clan.warTies}T" +
                        if (clan.warWinStreak > 0) " (🔥${clan.warWinStreak})" else "",
                    modifier = Modifier.weight(1f),
                )
                clan.warLeague?.name?.takeIf { it.isNotBlank() }?.let { league ->
                    IconStatBadge(
                        iconRes = R.drawable.game_cwl_medal,
                        text = league,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            clan.capitalLeague?.name?.takeIf { it.isNotBlank() }?.let { cap ->
                IconStatBadge(
                    iconRes = R.drawable.game_capital_trophy,
                    text = "${stringResource(R.string.clan_capital_league)}: $cap",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                text = clan.tag,
                style = MaterialTheme.typography.labelSmall,
                color = onMuted.copy(alpha = 0.8f),
                modifier = Modifier.align(Alignment.End),
            )
            if (false) Text("", color = onSurface)
        }
    }
}

@Composable
private fun RosterMemberRow(member: ClanMember, sort: RosterSort) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val nf = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }

    val (iconRes, metricText) = when (sort) {
        RosterSort.CLAN_RANK, RosterSort.TROPHIES -> R.drawable.game_trophy to nf.format(member.trophies)
        RosterSort.TOWN_HALL -> R.drawable.game_clan_castle to "TH${member.townHallLevel}"
        RosterSort.DONATIONS -> R.drawable.game_donated to nf.format(member.donations)
        RosterSort.RECEIVED -> R.drawable.game_received to nf.format(member.donationsReceived)
        RosterSort.BUILDER_TROPHIES -> R.drawable.game_builder_base to nf.format(member.builderBaseTrophies)
        RosterSort.EXP_LEVEL -> R.drawable.game_xp to "${member.expLevel}"
        RosterSort.ROLE -> R.drawable.game_flag to roleLabel(member.role)
    }

    TavernStoneCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "#${member.clanRank}",
                style = MaterialTheme.typography.labelLarge,
                color = TavernGold,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(30.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = member.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "TH${member.townHallLevel} · ${roleLabel(member.role)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = onMuted,
                    maxLines = 1,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Image(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    text = metricText,
                    style = MaterialTheme.typography.labelLarge,
                    color = TavernGold,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun WarLogRowCard(entry: WarLogEntry) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val oppBadge = rememberRemoteImage(entry.opponent?.badgeUrls?.small, entry.opponent?.badgeUrls?.medium)
    val resultColor = when (entry.result) {
        "win" -> Color(0xFF66E272)
        "lose" -> Color(0xFFFF6B6B)
        else -> TavernGold
    }
    val resultLabel = when (entry.result) {
        "win" -> stringResource(R.string.clan_war_win)
        "lose" -> stringResource(R.string.clan_war_lose)
        "tie" -> stringResource(R.string.clan_war_tie)
        else -> stringResource(R.string.clan_war_cwl)
    }
    val endText = remember(entry.endTime) {
        parseApiTime(entry.endTime)?.let { sec ->
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(Locale.getDefault())
                .format(Instant.ofEpochSecond(sec).atZone(ZoneId.systemDefault()))
        }.orEmpty()
    }

    TavernStoneCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (oppBadge != null) {
                Image(bitmap = oppBadge, contentDescription = null, modifier = Modifier.size(34.dp))
            } else {
                Image(painterResource(R.drawable.game_clan_war), contentDescription = null, modifier = Modifier.size(34.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.opponent?.name?.ifBlank { null } ?: stringResource(R.string.clan_war_unknown_opp),
                    style = MaterialTheme.typography.titleSmall,
                    color = onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val usStars = entry.clan?.stars ?: 0
                val themStars = entry.opponent?.stars ?: 0
                Text(
                    text = "${entry.teamSize}v${entry.teamSize} · ★ $usStars : $themStars" +
                        if (endText.isNotEmpty()) " · $endText" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = onMuted,
                )
            }
            Text(
                text = resultLabel,
                style = MaterialTheme.typography.labelMedium,
                color = resultColor,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun RaidSeasonCard(season: RaidSeason) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val nf = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }

    TavernStoneCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Image(painterResource(R.drawable.game_capital_gold), contentDescription = null, modifier = Modifier.size(26.dp))
                ClashOutlinedText(
                    text = stringResource(R.string.clan_capital_title),
                    color = TavernGold,
                    fontSize = 16.sp,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconStatBadge(
                    iconRes = R.drawable.game_capital_gold,
                    text = nf.format(season.capitalTotalLoot),
                    modifier = Modifier.weight(1f),
                )
                IconStatBadge(
                    iconRes = R.drawable.game_raid_attack,
                    text = "${season.totalAttacks} atk · ${season.enemyDistrictsDestroyed} dist.",
                    modifier = Modifier.weight(1f),
                )
            }
            val medals = season.offensiveReward + season.defensiveReward
            if (medals > 0) {
                IconStatBadge(
                    iconRes = R.drawable.game_raid_medal,
                    text = stringResource(R.string.clan_capital_medals, season.offensiveReward, season.defensiveReward),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val topRaiders = remember(season.members) {
                season.members.sortedByDescending { it.capitalResourcesLooted }.take(5)
            }
            if (topRaiders.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.clan_capital_top_raiders),
                    style = MaterialTheme.typography.titleSmall,
                    color = onSurface,
                )
                topRaiders.forEach { m ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${m.name} (${m.attacks}/${m.attackLimit + m.bonusAttackLimit})",
                            style = MaterialTheme.typography.bodySmall,
                            color = onMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = nf.format(m.capitalResourcesLooted),
                            style = MaterialTheme.typography.labelMedium,
                            color = TavernGold,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IconStatBadge(
    iconRes: Int,
    text: String,
    modifier: Modifier = Modifier,
) {
    val p = LocalChiefPalette.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(p.cardMid.copy(alpha = 0.55f))
            .border(1.dp, p.cardBorder.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Image(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(16.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun sortLabel(sort: RosterSort): String = when (sort) {
    RosterSort.CLAN_RANK -> stringResource(R.string.clan_sort_rank)
    RosterSort.TROPHIES -> stringResource(R.string.clan_sort_trophies)
    RosterSort.TOWN_HALL -> stringResource(R.string.clan_sort_th)
    RosterSort.DONATIONS -> stringResource(R.string.clan_sort_donations)
    RosterSort.RECEIVED -> stringResource(R.string.clan_sort_received)
    RosterSort.BUILDER_TROPHIES -> stringResource(R.string.clan_sort_bb)
    RosterSort.EXP_LEVEL -> stringResource(R.string.clan_sort_xp)
    RosterSort.ROLE -> stringResource(R.string.clan_sort_role)
}

@Composable
private fun roleLabel(role: String): String = when (role) {
    "leader" -> stringResource(R.string.clan_role_leader)
    "coLeader" -> stringResource(R.string.clan_role_coleader)
    "admin" -> stringResource(R.string.clan_role_elder)
    else -> stringResource(R.string.clan_role_member)
}
