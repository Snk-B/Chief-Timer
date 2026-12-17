package com.snkb.chieftimer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.snkb.chieftimer.R
import com.snkb.chieftimer.sync.AppIcon
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGold

/** Horizontal launcher-icon picker card for Settings → Personalization. */
@Composable
internal fun AppIconCard() {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val pal = LocalChiefPalette.current
    val px = remember(density) { with(density) { 58.dp.roundToPx() }.coerceAtLeast(116) }
    val choices = remember { AppIcon.choices(context) }
    var active by remember { mutableStateOf(AppIcon.current(context)) }

    SectionCard(stringResource(R.string.icon_card_title)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            choices.forEach { choice ->
                val selected = choice.component == active
                val bmp = remember(choice.iconRes, px) {
                    runCatching {
                        ContextCompat.getDrawable(context, choice.iconRes)?.toBitmap(px, px)?.asImageBitmap()
                    }.getOrNull()
                }
                Column(
                    modifier = Modifier
                        .width(74.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) TavernGold.copy(alpha = 0.16f) else pal.cardMid.copy(alpha = 0.45f))
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) TavernGold else pal.cardBorder.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(12.dp),
                        )
                        .clickable {
                            if (!selected) {
                                Haptics.tap(view)
                                runCatching {
                                    AppIcon.set(context, choice.component)
                                    active = choice.component
                                }
                            }
                        }
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = stringResource(choice.labelRes),
                                contentScale = ContentScale.Crop,
                                filterQuality = FilterQuality.High,
                                modifier = Modifier.size(54.dp),
                            )
                        }
                    }
                    Text(
                        text = stringResource(choice.labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) TavernGold else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.icon_card_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
