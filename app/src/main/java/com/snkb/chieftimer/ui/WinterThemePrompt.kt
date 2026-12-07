package com.snkb.chieftimer.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.AppSettings
import com.snkb.chieftimer.core.WinterVillage
import com.snkb.chieftimer.data.StateRepository
import com.snkb.chieftimer.sync.SyncRunner
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.widget.ClashmasTree
import com.snkb.chieftimer.widget.RoadWidgetUpdater
import com.snkb.chieftimer.widget.RoadmapWidgetUpdater
import com.snkb.chieftimer.widget.WinterVillageGate
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * One-time seasonal offer while Winter Village is active: switch widgets to the festive theme
 * (reverting automatically when the window ends on Dec 27).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WinterThemePrompt(
    blocked: Boolean,
    test: Boolean,
    settings: AppSettings,
    onSettingsChange: ((AppSettings) -> AppSettings) -> Unit,
    onTestDone: () -> Unit,
) {
    val context = LocalContext.current
    val pal = LocalChiefPalette.current
    val year = LocalDate.now().year
    val prefs = remember { context.applicationContext.getSharedPreferences("winter_village", Context.MODE_PRIVATE) }
    var show by remember { mutableStateOf(false) }
    val active = WinterVillageGate.active(context)
    val due = active && !prefs.getBoolean("asked_$year", false) && !WinterVillage.isWinter(settings.effectiveWidgetTheme)
    LaunchedEffect(due, blocked, test) {
        if (test) {
            show = true
            return@LaunchedEffect
        }
        if (!due || blocked) {
            show = false
            return@LaunchedEffect
        }
        delay(2500L)
        show = true
    }
    if (!show) return

    val view = LocalView.current
    LaunchedEffect(Unit) { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }

    fun close(accept: Boolean) {
        show = false
        if (test) onTestDone() else prefs.edit().putBoolean("asked_$year", true).apply()
        if (accept) {
            WinterVillageGate.rememberPrevious(context, 0, settings.effectiveWidgetTheme)
            onSettingsChange {
                it.copy(
                    appTheme = it.effectiveAppTheme,
                    widgetTheme = WinterVillage.DEFAULT_ID,
                    widgetFollowsAppTheme = false,
                )
            }
            CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                delay(300L)
                runCatching { StateRepository(context).clearWidgetThemes() }
                runCatching { SyncRunner.refreshWidgets(context, "winter") }
                runCatching { RoadWidgetUpdater.updateAll(context, force = true) }
                runCatching { RoadmapWidgetUpdater.updateAll(context, force = true) }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { close(false) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = pal.cardMid,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val candy = ImageBitmap.imageResource(R.drawable.candy_tile)
            val tile = remember(candy) { ImageShader(candy, TileMode.Repeated, TileMode.Repeated) }
            Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(ShaderBrush(tile)))
            val heightPx = { dp: Int -> (dp * context.resources.displayMetrics.density).toInt() }
            val trees = remember {
                val years = (runCatching { context.assets.list("clashmas") }.getOrNull() ?: emptyArray())
                    .mapNotNull { Regex("^(\\d{4})\\.webp$").matchEntire(it)?.groupValues?.get(1) }
                val current = ClashmasTree.pickYear(years.map { it.toInt() }, year)?.toString()
                val side = (years - setOfNotNull(current)).shuffled().take(3)
                listOf(
                    treeAsset(context, side.getOrNull(0) ?: "", heightPx(66)),
                    treeAsset(context, side.getOrNull(1) ?: "", heightPx(74)),
                    ClashmasTree.bitmap(context, heightPx(104)),
                    treeAsset(context, side.getOrNull(2) ?: "", heightPx(74)),
                    treeAsset(context, "snowman", heightPx(48)),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
                trees.forEach { bmp ->
                    if (bmp != null) Image(bmp.asImageBitmap(), contentDescription = null)
                }
            }
            Text(
                stringResource(R.string.winter_offer_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = pal.accentLight,
            )
            Text(
                stringResource(R.string.winter_offer_body),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                for (c in listOf(Color(0xFFF4FAFF), Color(0xFFC62828), Color(0xFF2E7D4F))) {
                    Box(Modifier.size(28.dp).background(c, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                }
            }
            Text(
                stringResource(R.string.winter_offer_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(onClick = { close(true) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.winter_offer_yes))
            }
            TextButton(onClick = { close(false) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.winter_offer_no))
            }
        }
    }
}

private fun treeAsset(c: Context, name: String, heightPx: Int): Bitmap? = runCatching {
    if (name.isEmpty()) return null
    val src = c.assets.open("clashmas/$name.webp").use { BitmapFactory.decodeStream(it) } ?: return null
    Bitmap.createScaledBitmap(src, (src.width * heightPx.toFloat() / src.height).toInt().coerceAtLeast(1), heightPx, true)
}.getOrNull()
