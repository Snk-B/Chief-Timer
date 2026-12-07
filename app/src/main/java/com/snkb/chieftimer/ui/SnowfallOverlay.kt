package com.snkb.chieftimer.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.snkb.chieftimer.widget.WinterVillageGate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay

/** True during the Winter Village period (re-checked every minute so effects switch off automatically). */
@Composable
fun rememberWinterActive(): Boolean {
    val c = LocalContext.current
    val forced = WinterVillageGate.forcedWinter(c)
    val enabled = WinterVillageGate.seasonalEnabled(c)
    var active by remember(forced, enabled) { mutableStateOf(WinterVillageGate.active(c)) }
    LaunchedEffect(forced, enabled) {
        active = WinterVillageGate.active(c)
        while (true) {
            delay(60_000L)
            active = WinterVillageGate.active(c)
        }
    }
    return active
}

/** Last pointer position from [MainActivity.dispatchTouchEvent] so snowfall reacts without consuming touches. */
object SnowTouch {
    @Volatile var x = 0f
    @Volatile var y = 0f
    @Volatile var down = false
}

private const val FLAKES = 34

/**
 * Gentle falling snowflakes over the app during Winter Village (~30 fps, 34 flakes, paused when
 * backgrounded, and disabled when reduced motion, battery saver, or Eco Animations are active).
 */
@Composable
fun SnowfallOverlay(ecoAnimations: Boolean) {
    if (!rememberWinterActive()) return
    val c = LocalContext.current
    if (ecoAnimations || isMotionReduced(c)) return
    val owner = LocalLifecycleOwner.current
    val x = remember { FloatArray(FLAKES) { it * 0.6180339f % 1f } }
    val y = remember { FloatArray(FLAKES) { (it * 0.37f) % 1f } }
    val phase = remember { FloatArray(FLAKES) { (it * 0.211f) % 1f } }
    val fall = remember { FloatArray(FLAKES) { 0.05f + (it % 7) * 0.012f } }
    val size = remember { FloatArray(FLAKES) { 1.6f + (it % 5) * 0.7f } }
    var tick by remember { mutableLongStateOf(0L) }
    var width by remember { mutableStateOf(1f) }
    var height by remember { mutableStateOf(1f) }
    val density = c.resources.displayMetrics.density

    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var tilt = 0f
            val sm = c.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val listener = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    tilt += ((-e.values[0] / 9.81f).coerceIn(-1f, 1f) - tilt) * 0.15f
                }

                override fun onAccuracyChanged(s: Sensor?, a: Int) {}
            }
            if (sensor != null) runCatching { sm?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI) }
            try {
                var last = 0L
                while (true) {
                    val now = withFrameNanos { it }
                    if (last == 0L) {
                        last = now
                        continue
                    }
                    val dt = (now - last) / 1_000_000_000f
                    if (dt < 0.032f) continue
                    last = now
                    val step = dt.coerceAtMost(0.1f)
                    val w = width.coerceAtLeast(1f)
                    val h = height.coerceAtLeast(1f)
                    val reach = 72f * density
                    val tx = SnowTouch.x
                    val ty = SnowTouch.y
                    val touching = SnowTouch.down
                    for (i in 0 until FLAKES) {
                        y[i] += fall[i] * step
                        phase[i] = (phase[i] + step * 0.25f) % 1f
                        x[i] = (x[i] + tilt * step * 0.18f + sin(phase[i] * 2f * PI.toFloat()) * step * 0.015f + 1f) % 1f
                        if (touching) {
                            val dx = x[i] * w - tx
                            val dy = y[i] * h - ty
                            val d = sqrt(dx * dx + dy * dy)
                            if (d in 1f..reach) {
                                val push = (reach - d) / reach * 1.4f * step
                                x[i] = (x[i] + dx / d * push + 1f) % 1f
                                y[i] += dy / d * push
                            }
                        }
                        if (y[i] > 1.02f) {
                            y[i] = -0.02f
                            x[i] = (x[i] + 0.31f) % 1f
                        }
                    }
                    tick++
                }
            } finally {
                if (sensor != null) runCatching { sm?.unregisterListener(listener) }
            }
        }
    }

    Canvas(
        Modifier
            .fillMaxSize()
            .onSizeChanged {
                width = it.width.toFloat()
                height = it.height.toFloat()
            },
    ) {
        tick
        val wind = c.resources.displayMetrics.density
        for (i in 0 until FLAKES) {
            val drift = sin(phase[i] * 2f * PI.toFloat()) * 4f * wind
            val cx = x[i] * sizeWidthOrZero(this.size.width) + drift
            val cy = y[i] * this.size.height
            val r = size[i] * wind
            val alpha = 0.26f + (i % 4) * 0.08f
            val color = Color.White.copy(alpha = alpha)
            if (i % 3 == 0 && r > 2.2f * wind) {
                for (a in 0..2) {
                    val ang = (a * 60f + phase[i] * 90f) * (PI / 180.0).toFloat()
                    val dx = cos(ang) * r
                    val dy = sin(ang) * r
                    drawLine(color, Offset(cx - dx, cy - dy), Offset(cx + dx, cy + dy), strokeWidth = 1f * wind, cap = StrokeCap.Round)
                }
            } else {
                drawCircle(color, r, Offset(cx, cy))
            }
        }
    }
}

private fun sizeWidthOrZero(w: Float): Float = if (w > 0f) w else 1f
