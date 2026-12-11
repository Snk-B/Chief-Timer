package com.snkb.chieftimer.ui

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.snkb.chieftimer.R
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.random.Random

/**
 * When the pull-down hint is shown. Only a fresh install ever sees it (an app that was updated never does), two or
 * three times in all, on separate openings of the app and never on the first one. A real pull by the person ends it.
 */
object RefreshHintStore {
    private const val FILE = "refresh_hint"
    private const val MAX_OPENS = 12
    private const val MIN_GAP_MS = 4 * 60 * 60 * 1000L

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun eligible(c: Context): Boolean {
        val p = prefs(c)
        if (!p.contains("eligible")) {
            val fresh = runCatching {
                val i = c.packageManager.getPackageInfo(c.packageName, 0)
                abs(i.lastUpdateTime - i.firstInstallTime) < 5_000L
            }.getOrDefault(false)
            p.edit().putBoolean("eligible", fresh).putInt("target", if (Random.nextBoolean()) 2 else 3).apply()
        }
        return p.getBoolean("eligible", false)
    }

    /** Called once per opening of the app. */
    fun shouldShow(c: Context, now: Long = System.currentTimeMillis()): Boolean {
        if (!eligible(c)) return false
        val p = prefs(c)
        if (p.getInt("shown", 0) >= p.getInt("target", 2)) return false
        val opens = p.getInt("opens", 0) + 1
        p.edit().putInt("opens", opens).apply()
        if (opens < 2 || opens > MAX_OPENS) return false
        if (now - p.getLong("last", 0L) < MIN_GAP_MS) return false
        return Random.nextInt(100) < 50
    }

    fun shown(c: Context, now: Long = System.currentTimeMillis()) {
        val p = prefs(c)
        p.edit().putInt("shown", p.getInt("shown", 0) + 1).putLong("last", now).apply()
    }

    /** The person pulled down on their own: they know how, so the hint is done. */
    fun learned(c: Context) {
        val p = prefs(c)
        if (p.getBoolean("eligible", false)) p.edit().putInt("shown", p.getInt("target", 2)).apply()
    }
}

/**
 * A see-through guide drawn over the page: a soft fingertip slides down while the real refresh indicator follows it, then
 * a real refresh runs. Any touch ends it at once.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RefreshHint(state: PullToRefreshState, topInset: Dp, onRefresh: () -> Unit, onDone: () -> Unit) {
    val fade = remember { Animatable(0f) }
    val pull = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        var started = false
        try {
            fade.animateTo(1f, tween(250))
            delay(250)
            coroutineScope {
                launch { state.animateToThreshold() }
                pull.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
            }
            delay(150)
            started = true
            onRefresh()
            fade.animateTo(0f, tween(350))
        } finally {
            if (!started) withContext(NonCancellable) { runCatching { state.animateToHidden() } }
        }
        onDone()
    }
    val primary = MaterialTheme.colorScheme.primary
    val start = topInset + 96.dp
    val travel = 150.dp
    Box(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        onDone()
                    }
                }
            }
            .graphicsLayer { alpha = fade.value },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val x = size.width / 2f
            val top = start.toPx()
            val y = top + travel.toPx() * pull.value
            drawLine(primary.copy(alpha = 0.18f), Offset(x, top), Offset(x, y), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(primary.copy(alpha = 0.30f), radius = 26.dp.toPx(), center = Offset(x, y))
            drawCircle(primary.copy(alpha = 0.75f), radius = 26.dp.toPx(), center = Offset(x, y), style = Stroke(2.dp.toPx()))
        }
        Surface(
            modifier = Modifier.align(Alignment.TopCenter).padding(top = start + travel + 44.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
        ) {
            Text(
                stringResource(R.string.refresh_hint),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}
