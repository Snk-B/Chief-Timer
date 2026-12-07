package com.snkb.chieftimer.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.widget.ImageView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.RoadToMaxCalc
import com.snkb.chieftimer.core.VillageExport
import com.snkb.chieftimer.data.MaxDataStore
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Tracks which `(accountTag|townHall)` pairs have already seen the celebration sheet. */
object VillageMaxedStore {
    private const val PREFS = "village_maxed"
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun isDone(c: Context, key: String): Boolean =
        runCatching { key in (prefs(c).getStringSet("done", emptySet()) ?: emptySet()) }.getOrDefault(false)

    fun markDone(c: Context, key: String) {
        runCatching {
            val p = prefs(c)
            p.edit().putStringSet("done", (p.getStringSet("done", emptySet()) ?: emptySet()) + key).apply()
        }
    }

    fun reset(c: Context) {
        runCatching { prefs(c).edit().remove("done").apply() }
    }
}

internal fun isMotionReduced(c: Context): Boolean {
    val scale = runCatching {
        Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }.getOrDefault(1f)
    val saver = runCatching {
        (c.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isPowerSaveMode
    }.getOrDefault(false)
    return scale == 0f || saver
}

@Composable
fun VillageMaxedGate(
    export: VillageExport?,
    accountTag: String?,
    playerName: String,
    ecoAnimations: Boolean,
    forceTest: Boolean = false,
    onTestDone: () -> Unit = {},
) {
    val context = LocalContext.current
    val data = remember(MaxDataStore.version) { MaxDataStore.get(context) }
    val maxed by produceState<Boolean?>(null, export, data) {
        value = export?.let { e ->
            withContext(Dispatchers.Default) {
                RoadToMaxCalc.compute(data, e)?.let { r -> r.items.isNotEmpty() && r.items.all { it.maxed } }
            }
        }
    }
    val th = export?.townHallLevel
    val key = "${accountTag.orEmpty()}|$th"
    var seen by remember(key) { mutableStateOf(VillageMaxedStore.isDone(context, key)) }
    if (forceTest) {
        VillageMaxedSheet(
            name = playerName.ifBlank { "Chief" },
            townHall = th ?: 17,
            ecoAnimations = ecoAnimations,
            onDismiss = onTestDone,
        )
    } else if (maxed == true && th != null && !seen) {
        VillageMaxedSheet(
            name = playerName.ifBlank { "Chief" },
            townHall = th,
            ecoAnimations = ecoAnimations,
            onDismiss = {
                VillageMaxedStore.markDone(context, key)
                seen = true
            },
        )
    }
}

private fun assetImage(c: Context, path: String): ImageBitmap? =
    runCatching { c.assets.open(path).use { BitmapFactory.decodeStream(it) }?.asImageBitmap() }.getOrNull()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VillageMaxedSheet(
    name: String,
    townHall: Int,
    ecoAnimations: Boolean = false,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val pal = LocalChiefPalette.current
    val sticker = remember { assetImage(context, "celebration/villager_clapping.webp") }
    val view = LocalView.current
    val reduceMotion = rememberReducedMotion() || ecoAnimations
    LaunchedEffect(Unit) {
        view.performHapticFeedback(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM
            else HapticFeedbackConstants.LONG_PRESS,
        )
        delay(900)
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = pal.cardMid,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(190.dp), contentAlignment = Alignment.Center) {
                if (!reduceMotion) ConfettiPop(Modifier.fillMaxSize())
                AnimatedSticker(
                    path = "celebration/villager_clapping.webp",
                    description = stringResource(R.string.maxed_sticker),
                    fallback = sticker,
                    reduceMotion = reduceMotion,
                    modifier = Modifier.size(150.dp),
                )
            }
            Text(
                stringResource(R.string.maxed_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = pal.accentLight,
            )
            Text(
                stringResource(R.string.maxed_congrats, name),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.maxed_body, townHall),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.maxed_personal, name),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.maxed_glory),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onDismiss, modifier = Modifier.padding(top = 6.dp)) {
                Text(stringResource(R.string.maxed_button))
            }
        }
    }
}

private class ConfettiBit(val angle: Float, val speed: Float, val size: Float, val spin: Float, val color: Int, val delay: Float)

@Composable
private fun ConfettiPop(modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val colors = remember(scheme) { listOf(scheme.primary, scheme.secondary, scheme.tertiary, Color(0xFFFFC83D), Color(0xFFFFFFFF)) }
    val bits = remember {
        List(80) {
            ConfettiBit(
                angle = Random.nextFloat() * 2f * Math.PI.toFloat(),
                speed = 0.7f + Random.nextFloat() * 0.9f,
                size = 4f + Random.nextFloat() * 5f,
                spin = Random.nextFloat() * 720f - 360f,
                color = Random.nextInt(5),
                delay = if (it < 40) 0f else 0.2f,
            )
        }
    }
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(4500, easing = LinearEasing)) }
    Canvas(modifier) {
        val t0 = t.value
        if (t0 >= 1f) return@Canvas
        val d = density
        val origin = Offset(size.width / 2f, size.height / 2f)
        for (b in bits) {
            val p = ((t0 - b.delay) / (1f - b.delay)).coerceIn(0f, 1f)
            if (p <= 0f || p >= 1f) continue
            val alpha = if (p > 0.7f) ((1f - p) / 0.3f).coerceIn(0f, 1f) else 1f
            val burst = 1f - (1f - p.coerceAtMost(0.35f) / 0.35f).let { it * it }
            val dist = b.speed * burst * 130f * d
            val x = origin.x + cos(b.angle) * dist * 1.5f + sin(p * 9f + b.spin) * 6f * d
            val y = origin.y + sin(b.angle) * dist - 30f * d * burst + 300f * d * p * p
            rotate(b.spin * p * 2f, Offset(x, y)) {
                drawRect(
                    color = colors[b.color].copy(alpha = alpha),
                    topLeft = Offset(x - b.size * d / 2f, y - b.size * d / 3f),
                    size = Size(b.size * d, b.size * d * 0.6f),
                )
            }
        }
    }
}

@Composable
private fun AnimatedSticker(
    path: String,
    description: String,
    fallback: ImageBitmap?,
    reduceMotion: Boolean,
    modifier: Modifier,
) {
    val animate = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && !reduceMotion
    if (!animate) {
        if (fallback != null) Image(fallback, description, modifier)
        return
    }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = description
                runCatching {
                    val d = ImageDecoder.decodeDrawable(ImageDecoder.createSource(ctx.assets, path))
                    setImageDrawable(d)
                    if (d is AnimatedImageDrawable) {
                        d.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        d.start()
                    }
                }.onFailure { fallback?.let { setImageBitmap(it.asAndroidBitmap()) } }
            }
        },
    )
}
