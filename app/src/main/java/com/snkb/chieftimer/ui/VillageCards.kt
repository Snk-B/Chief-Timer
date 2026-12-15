package com.snkb.chieftimer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.MaxData
import com.snkb.chieftimer.core.RoadToMaxCalc
import com.snkb.chieftimer.core.RowKind
import com.snkb.chieftimer.core.VillageExport
import com.snkb.chieftimer.core.WidgetModel
import com.snkb.chieftimer.online.ClanDetail
import com.snkb.chieftimer.online.PlayerProfile
import com.snkb.chieftimer.online.RaidSeason
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGold
import com.snkb.chieftimer.ui.theme.TavernGreenLight
import com.snkb.chieftimer.widget.WidgetIcons
import java.text.NumberFormat
import java.util.Locale

@Composable
internal fun BuilderBaseCommandCard(
    model: WidgetModel,
    export: VillageExport,
    builderHall: Int,
    maxData: MaxData,
    profile: PlayerProfile?,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val pal = LocalChiefPalette.current
    val icons = remember(context) { WidgetIcons.get(context) }
    val px = remember(density) { with(density) { 64.dp.roundToPx() }.coerceAtLeast(128) }
    val bhBmp = remember(builderHall, px) { icons.bitmapForLevel(1000034, builderHall, px)?.asImageBitmap() }
    val bmLvl = remember(export) { export.ownedLevels[28000003]?.maxOrNull() }
    val bcLvl = remember(export) { export.ownedLevels[28000005]?.maxOrNull() }
    val bmBmp = remember(bmLvl, px) { bmLvl?.let { icons.bitmapForLevel(28000003, it, 96)?.asImageBitmap() } }
    val bcBmp = remember(bcLvl, px) { bcLvl?.let { icons.bitmapForLevel(28000005, it, 96)?.asImageBitmap() } }
    val bbRoad = remember(export, maxData) { RoadToMaxCalc.computeBuilderBase(maxData, export) }
    val bbBusy = remember(model) { model.bbRows.count { it.kind == RowKind.RUNNING } }
    val bbTotal = if (export.ownedLevels[1000039]?.isNotEmpty() == true) 2 else 1
    val starLabStatus = when (model.starLabRow?.kind) {
        RowKind.RUNNING -> model.starLabRow.name
        RowKind.IDLE -> stringResource(R.string.stat_free_now)
        else -> "—"
    }

    TavernWoodBanner {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (bhBmp != null) {
                Image(
                    bitmap = bhBmp,
                    contentDescription = null,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier.size(62.dp).clip(RoundedCornerShape(10.dp)),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                ClashOutlinedText(
                    text = "${model.playerName} · ${stringResource(R.string.widget_bh_tag, builderHall)}",
                    fontSize = 18.sp,
                    color = Color.White,
                    strokeWidth = 5f,
                    maxLines = 1,
                )
                Text(
                    text = stringResource(R.string.bb_card_summary, bbBusy, bbTotal, starLabStatus),
                    style = MaterialTheme.typography.labelMedium,
                    color = pal.bannerSubText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (bmLvl != null) {
                BbMiniTile(
                    label = stringResource(R.string.bb_hero_machine_short),
                    value = "Lv.$bmLvl",
                    bmp = bmBmp,
                    modifier = Modifier.weight(1f),
                )
            }
            if (bcLvl != null) {
                BbMiniTile(
                    label = stringResource(R.string.bb_hero_copter_short),
                    value = "Lv.$bcLvl",
                    bmp = bcBmp,
                    modifier = Modifier.weight(1f),
                )
            }
            bbRoad?.overallDone?.let { pct ->
                BbMiniTile(
                    label = stringResource(R.string.road_widget_title),
                    value = String.format(Locale.US, "%.1f%%", pct * 100.0),
                    bmp = null,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (profile != null && (profile.builderBaseTrophies > 0 || profile.bestBuilderBaseTrophies > 0)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Image(painterResource(R.drawable.game_builder_trophy), contentDescription = null, modifier = Modifier.size(15.dp))
                    Text("${profile.builderBaseTrophies}", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.Bold)
                }
                if (profile.bestBuilderBaseTrophies > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Image(painterResource(R.drawable.game_trophy_best), contentDescription = null, modifier = Modifier.size(15.dp))
                        Text("${profile.bestBuilderBaseTrophies}", style = MaterialTheme.typography.labelMedium, color = TavernGold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun CapitalCommandCard(
    clan: ClanDetail,
    latestRaid: RaidSeason?,
) {
    val pal = LocalChiefPalette.current
    val badge = rememberRemoteImage(clan.badgeUrls?.medium, clan.badgeUrls?.small)
    val nf = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    val chLevel = clan.clanCapital?.capitalHallLevel ?: 0
    val districtCount = clan.clanCapital?.districts?.size ?: 0

    TavernWoodBanner {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (badge != null) {
                Image(bitmap = badge, contentDescription = null, modifier = Modifier.size(56.dp))
            } else {
                Image(painterResource(R.drawable.game_clan_castle), contentDescription = null, modifier = Modifier.size(56.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                ClashOutlinedText(
                    text = stringResource(R.string.capital_card_title),
                    fontSize = 18.sp,
                    color = Color.White,
                    strokeWidth = 5f,
                    maxLines = 1,
                )
                val sub = listOfNotNull(
                    clan.name.takeIf { it.isNotBlank() },
                    clan.capitalLeague?.name?.takeIf { it.isNotBlank() },
                    chLevel.takeIf { it > 0 }?.let { stringResource(R.string.capital_hall_level, it) },
                ).joinToString(" · ")
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelMedium,
                    color = pal.bannerSubText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (clan.clanCapitalPoints > 0) {
                CapitalStatChip(
                    iconRes = R.drawable.game_capital_trophy,
                    label = stringResource(R.string.capital_card_points),
                    value = nf.format(clan.clanCapitalPoints),
                    modifier = Modifier.weight(1f),
                )
            }
            if (districtCount > 0) {
                CapitalStatChip(
                    iconRes = R.drawable.game_clan_castle,
                    label = stringResource(R.string.capital_card_districts),
                    value = "$districtCount",
                    modifier = Modifier.weight(1f),
                )
            }
            if (latestRaid != null) {
                val medals = latestRaid.offensiveReward + latestRaid.defensiveReward
                CapitalStatChip(
                    iconRes = R.drawable.game_raid_medal,
                    label = stringResource(R.string.capital_card_medals),
                    value = nf.format(medals),
                    highlight = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BbMiniTile(
    label: String,
    value: String,
    bmp: androidx.compose.ui.graphics.ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val pal = LocalChiefPalette.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(pal.cardMid.copy(alpha = 0.55f))
            .border(1.dp, pal.cardBorder.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (bmp != null) {
            Image(bitmap = bmp, contentDescription = null, filterQuality = FilterQuality.High, modifier = Modifier.size(24.dp))
        }
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = pal.bannerSubText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.labelLarge, color = TavernGold, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun CapitalStatChip(
    iconRes: Int,
    label: String,
    value: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val pal = LocalChiefPalette.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(pal.cardMid.copy(alpha = 0.55f))
            .border(1.dp, (if (highlight) TavernGold else pal.cardBorder).copy(alpha = 0.5f), RoundedCornerShape(9.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Image(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(18.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = pal.bannerSubText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                value,
                style = MaterialTheme.typography.labelLarge,
                color = if (highlight) TavernGreenLight else TavernGold,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}
