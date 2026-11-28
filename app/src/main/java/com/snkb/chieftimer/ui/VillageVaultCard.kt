package com.snkb.chieftimer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.GameIds
import com.snkb.chieftimer.core.StrategyPlanner
import com.snkb.chieftimer.core.VillageExport
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGoldLight
import com.snkb.chieftimer.ui.theme.TavernGreenLight
import java.util.Locale

/**
 * Displays Village Vault & Gem Factory metrics: Gem Mine + Clock Tower daily/monthly yield,
 * Home Village 45-obstacle spawn cap status, Gem Box spawn indicator, and account collectibles.
 */
@Composable
internal fun VillageVaultCard(
    export: VillageExport,
    modifier: Modifier = Modifier,
) {
    val pal = LocalChiefPalette.current
    val col = export.collection
    val gemReport = remember(export) {
        val ctLvl = export.clockTowerLevel ?: export.ownedLevels[GameIds.CLOCK_TOWER]?.maxOrNull()
        val effectiveExport = if (ctLvl != export.clockTowerLevel) export.copy(clockTowerLevel = ctLvl) else export
        StrategyPlanner.gemEconomyAnalysis(effectiveExport)
    }
    val mineIcon = rememberGameIcon(GameIds.GEM_MINE, gemReport.gemMineLevel ?: 1, 40.dp, minPx = 128)
    var open by rememberSaveable { mutableStateOf(true) }

    TavernStoneCard(
        contentPadding = PaddingValues(0.dp),
        modifier = modifier.wiggleOnTap(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { open = !open }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TavernIconFrame(size = 44.dp) {
                    if (mineIcon != null) {
                        Image(
                            bitmap = mineIcon,
                            contentDescription = null,
                            filterQuality = FilterQuality.High,
                            modifier = Modifier.size(34.dp),
                        )
                    } else {
                        Image(
                            painter = painterResource(R.drawable.road_gold),
                            contentDescription = null,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ClashOutlinedText(
                        text = stringResource(R.string.vault_title),
                        fontSize = 16.sp,
                        color = pal.accentLight,
                        strokeWidth = 4.2f,
                        maxLines = 1,
                    )
                    Text(
                        text = stringResource(R.string.vault_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = if (open) "▴" else "▾",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(open) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val mineLvl = gemReport.gemMineLevel
                    val gemText = if (mineLvl != null && mineLvl > 0) {
                        val dailyStr = String.format(Locale.US, "%.1f", gemReport.gemsPerDayWithClockTower)
                        stringResource(R.string.vault_gem_mine_line, mineLvl, dailyStr, gemReport.gemsPerMonth)
                    } else {
                        stringResource(R.string.vault_gem_mine_none)
                    }
                    Text(
                        text = gemText,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (mineLvl != null && mineLvl > 0) TavernGoldLight else MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    val obsStatus = stringResource(
                        if (col.isObstacleSpawnBlocked) R.string.vault_obstacles_full else R.string.vault_obstacles_ok,
                    )
                    Text(
                        text = stringResource(R.string.vault_obstacles_line, col.homeObstacleCount, obsStatus),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = if (col.isObstacleSpawnBlocked) Color(0xFFFF8A80) else TavernGreenLight,
                    )

                    val badgeShape = RoundedCornerShape(10.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(badgeShape)
                            .background(pal.barTrackBg)
                            .border(
                                width = 1.dp,
                                color = if (col.hasGemBox) pal.accent else pal.barTrackRim,
                                shape = badgeShape,
                            )
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(if (col.hasGemBox) R.string.vault_gem_box_yes else R.string.vault_gem_box_no),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (col.hasGemBox) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (col.hasGemBox) TavernGoldLight else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    HorizontalDivider(color = pal.barTrackRim.copy(alpha = 0.65f))

                    Text(
                        text = stringResource(
                            R.string.vault_collectibles,
                            col.skinCount,
                            col.sceneryCount,
                            col.decoCount,
                            col.distinctObstacleTypes,
                            col.housePartCount,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
