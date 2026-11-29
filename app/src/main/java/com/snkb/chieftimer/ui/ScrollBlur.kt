package com.snkb.chieftimer.ui

import android.content.Context
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlin.math.abs

/**
 * Optional speed-based directional motion blur while scrolling or swiping between pages (Android 13+, off by default
 * for maximum battery efficiency; Settings > Personalization lets the user switch between Off, Low, and High).
 */
object ScrollBlurSetting {
    const val OFF = 0
    const val LOW = 1
    const val HIGH = 2

    private const val PREFS = "scroll_blur"
    private const val KEY = "level"

    val supported: Boolean get() = Build.VERSION.SDK_INT >= 33

    var level by mutableIntStateOf(OFF)
        private set

    fun init(context: Context) {
        level = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY, OFF).coerceIn(OFF, HIGH)
        ScrollBlurAdvice.init(context)
    }

    fun set(context: Context, value: Int) {
        level = value.coerceIn(OFF, HIGH)
        ScrollBlurAdvice.reset()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY, level).apply()
    }

    internal fun scaleFor(level: Int): Float = when (level) {
        LOW -> 0.5f
        HIGH -> 1f
        else -> 0f
    }
}

internal object ScrollBlurMath {
    const val MAX_SPEED = 3f
    private const val PIXELS_PER_SPEED = 22f
    private const val MAX_BLUR_PX = 60f

    fun nextSpeed(previous: Float, delta: Float, dtMs: Float, moving: Boolean): Float {
        if (dtMs < 1f || dtMs > 100f) return 0f
        return if (moving && abs(delta) > 0.1f) {
            val target = (delta / dtMs).coerceIn(-MAX_SPEED, MAX_SPEED)
            previous * 0.35f + target * 0.65f
        } else {
            val faded = previous * 0.72f
            if (abs(faded) < 0.05f) 0f else faded
        }
    }

    fun blurPx(speed: Float, scale: Float): Float =
        (speed * PIXELS_PER_SPEED * scale).coerceIn(-MAX_BLUR_PX, MAX_BLUR_PX)
}

class ScrollBlur(internal val horizontal: Boolean) {
    internal var speed by mutableFloatStateOf(0f)
    internal var shader: Any? = null
}

@Composable
private fun rememberScrollBlur(
    horizontal: Boolean,
    position: () -> Float,
    moving: () -> Boolean,
): ScrollBlur {
    val blur = remember(horizontal) { ScrollBlur(horizontal) }
    val view = LocalView.current
    val refreshMs = remember(view) { 1000f / (view.display?.refreshRate?.takeIf { it > 0f } ?: 60f) }
    val enabled = ScrollBlurSetting.supported && ScrollBlurSetting.level != ScrollBlurSetting.OFF
    LaunchedEffect(blur, enabled) {
        if (!enabled) {
            blur.speed = 0f
            return@LaunchedEffect
        }
        @OptIn(ExperimentalCoroutinesApi::class)
        snapshotFlow { moving() }.collectLatest { isMoving ->
            if (!isMoving) ScrollBlurAdvice.onScrollEnd()
            var previousPosition = position()
            var previousTime = 0L
            while (isActive) {
                val finished = withFrameNanos { time ->
                    val now = position()
                    if (previousTime != 0L) {
                        val dtMs = (time - previousTime) / 1_000_000f
                        blur.speed = ScrollBlurMath.nextSpeed(blur.speed, now - previousPosition, dtMs, isMoving)
                        if (isMoving) ScrollBlurAdvice.onFrame(dtMs, refreshMs)
                    }
                    previousPosition = now
                    previousTime = time
                    !isMoving && blur.speed == 0f
                }
                if (finished) break
            }
        }
    }
    return blur
}

@Composable
fun rememberScrollBlur(state: LazyGridState): ScrollBlur = rememberScrollBlur(
    horizontal = false,
    position = { state.firstVisibleItemIndex * 80f + state.firstVisibleItemScrollOffset },
    moving = { state.isScrollInProgress },
)

@Composable
fun rememberScrollBlur(state: LazyListState): ScrollBlur = rememberScrollBlur(
    horizontal = false,
    position = { state.firstVisibleItemIndex * 80f + state.firstVisibleItemScrollOffset },
    moving = { state.isScrollInProgress },
)

@Composable
fun rememberScrollBlur(state: ScrollState): ScrollBlur = rememberScrollBlur(
    horizontal = false,
    position = { state.value.toFloat() },
    moving = { state.isScrollInProgress },
)

@Composable
fun rememberScrollBlur(state: PagerState): ScrollBlur = rememberScrollBlur(
    horizontal = true,
    position = { (state.currentPage + state.currentPageOffsetFraction) * 400f },
    moving = { state.isScrollInProgress },
)

/** Applies directional motion blur while scrolling; no-op when Off or below Android 13. */
fun Modifier.scrollBlur(blur: ScrollBlur): Modifier =
    if (!ScrollBlurSetting.supported || ScrollBlurSetting.level == ScrollBlurSetting.OFF) this
    else this.graphicsLayer {
        val speed = blur.speed
        renderEffect = if (abs(speed) > 0.05f) {
            BlurShader.effect(blur, size.width, size.height, ScrollBlurSetting.scaleFor(ScrollBlurSetting.level))
        } else {
            null
        }
    }

@RequiresApi(33)
private object BlurShader {
    private const val SOURCE = """
        uniform shader composable;
        uniform float2 resolution;
        uniform float scrollVelocity;
        uniform float isHorizontal;
        uniform float blurScale;

        half4 main(float2 fragCoord) {
            const int SAMPLES = 10;
            half4 color = half4(0.0);
            float totalWeight = 0.0;
            float blurMagnitude = clamp(scrollVelocity * 22.0 * blurScale, -60.0, 60.0);
            for (int i = 0; i < SAMPLES; i++) {
                float offset = (float(i) / float(SAMPLES - 1) - 0.5) * blurMagnitude;
                float2 sampleCoord;
                if (isHorizontal > 0.5) {
                    sampleCoord = float2(clamp(fragCoord.x + offset, 0.0, resolution.x), fragCoord.y);
                } else {
                    sampleCoord = float2(fragCoord.x, clamp(fragCoord.y + offset, 0.0, resolution.y));
                }
                float weight = 1.0 - abs(offset / (abs(blurMagnitude) + 0.001)) * 0.5;
                color += composable.eval(sampleCoord) * half(weight);
                totalWeight += weight;
            }
            return color / half(totalWeight);
        }
    """

    fun effect(blur: ScrollBlur, width: Float, height: Float, scale: Float): androidx.compose.ui.graphics.RenderEffect {
        val shader = (blur.shader as? RuntimeShader) ?: RuntimeShader(SOURCE).also { blur.shader = it }
        shader.setFloatUniform("resolution", width, height)
        shader.setFloatUniform("scrollVelocity", blur.speed)
        shader.setFloatUniform("isHorizontal", if (blur.horizontal) 1f else 0f)
        shader.setFloatUniform("blurScale", scale)
        return android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "composable").asComposeRenderEffect()
    }
}
