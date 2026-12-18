package com.snkb.chieftimer.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.snkb.chieftimer.core.HideOnScroll
import kotlin.math.abs

/** True when the phone's "remove animations" setting is on (animator duration scale 0); follows changes while the app runs. */
@Composable
internal fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    fun read(): Boolean = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
    var reduced by remember { mutableStateOf(read()) }
    DisposableEffect(context) {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { reduced = read() }
        }
        runCatching {
            resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        }
        onDispose { runCatching { resolver.unregisterContentObserver(observer) } }
    }
    return reduced
}

/** True when Android Battery Saver mode is enabled; updates immediately when toggled. */
@Composable
internal fun rememberPowerSaveMode(): Boolean {
    val context = LocalContext.current
    val pm = remember(context) { context.getSystemService(PowerManager::class.java) }
    var powerSave by remember(pm) { mutableStateOf(pm?.isPowerSaveMode == true) }
    DisposableEffect(context, pm) {
        if (pm == null) return@DisposableEffect onDispose {}
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                powerSave = pm.isPowerSaveMode
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return powerSave
}

/** Shared reduced-motion flag provided at root so child composables don't register per-instance ContentObservers. */
internal val LocalReducedMotion = staticCompositionLocalOf { false }

/** Room the floating/hiding 3D bottom bar takes at the bottom of a page; 0 where the side rail is shown (wide screens). */
internal val LocalBarInset = compositionLocalOf { 0.dp }

/** Room the overlaying top sub-tab strip takes above a page when at rest; 0 on pages without sub-tabs. */
internal val LocalTopBarInset = compositionLocalOf { 0.dp }

/** Padding for a page's scrolling list: base around, plus room at top/bottom for the overlaying 3D bars. */
@Composable
internal fun listPadding(base: Dp = 14.dp): PaddingValues = PaddingValues(
    start = base,
    top = base + LocalTopBarInset.current,
    end = base,
    bottom = base + LocalBarInset.current,
)

/** Smoothly fades horizontal scroll edges into any background when more content can be scrolled. */
internal fun Modifier.horizontalFadingEdge(
    scrollState: ScrollState,
    edgeWidth: Dp = 28.dp,
): Modifier = this
    .graphicsLayer {
        compositingStrategy = if (scrollState.canScrollBackward || scrollState.canScrollForward) {
            CompositingStrategy.Offscreen
        } else {
            CompositingStrategy.Auto
        }
    }
    .drawWithCache {
        val px = edgeWidth.toPx().coerceAtMost(size.width / 2f)
        val leftBrush = if (px > 0f) {
            Brush.horizontalGradient(
                colors = listOf(Color.Transparent, Color.Black),
                startX = 0f,
                endX = px,
            )
        } else null
        val rightBrush = if (px > 0f) {
            Brush.horizontalGradient(
                colors = listOf(Color.Black, Color.Transparent),
                startX = size.width - px,
                endX = size.width,
            )
        } else null
        onDrawWithContent {
            drawContent()
            if (px <= 0f) return@onDrawWithContent
            if (scrollState.canScrollBackward && leftBrush != null) {
                drawRect(
                    brush = leftBrush,
                    topLeft = Offset.Zero,
                    size = Size(px, size.height),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (scrollState.canScrollForward && rightBrush != null) {
                drawRect(
                    brush = rightBrush,
                    topLeft = Offset(size.width - px, 0f),
                    size = Size(px, size.height),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
    }

/**
 * A subtle scale while a page is moving: 0.96 when a page is a whole page away, 1.0 when it is in place, so the page
 * coming in grows into place as the one going out settles back. Transform only; read in the draw phase.
 */
internal fun Modifier.pageScale(pager: PagerState, page: Int, enabled: Boolean): Modifier =
    if (!enabled) this else graphicsLayer {
        val distance = abs((page - pager.currentPage) - pager.currentPageOffsetFraction).coerceIn(0f, 1f)
        val scale = 0.97f + 0.03f * (1f - distance)
        scaleX = scale
        scaleY = scale
        alpha = 0.88f + 0.12f * (1f - distance)
    }

/**
 * Shows [content] for [index] and, when [index] changes, slides the new one in from the side the tabs moved towards while
 * the old one slides out the other way, both fading, in one short spring. Only translation and opacity change: the
 * layout is not touched while it runs. With [reduced] the content switches at once.
 */
@Composable
internal fun SlideSwitcher(
    index: Int,
    reduced: Boolean,
    modifier: Modifier = Modifier,
    distance: Dp = 36.dp,
    content: @Composable (Int) -> Unit,
) {
    var shown by remember { mutableIntStateOf(index) }
    var leaving by remember { mutableStateOf<Int?>(null) }
    var direction by remember { mutableIntStateOf(1) }
    val progress = remember { Animatable(1f) }
    val distancePx = with(LocalDensity.current) { distance.toPx() }

    LaunchedEffect(index, reduced) {
        if (index == shown) return@LaunchedEffect
        if (reduced) {
            leaving = null
            shown = index
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        direction = if (index > shown) 1 else -1
        leaving = shown
        shown = index
        progress.snapTo(0f)
        progress.animateTo(1f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 560f))
        leaving = null
    }

    Box(modifier) {
        Box(
            Modifier.graphicsLayer {
                translationX = direction * (1f - progress.value) * distancePx
                alpha = progress.value
            },
        ) { content(shown) }
        leaving?.let { old ->
            // Does not take part in the size: the new content decides it, the old one just slides off.
            Box(
                Modifier.matchParentSize().wrapContentSize(Alignment.CenterStart, unbounded = true).graphicsLayer {
                    translationX = -direction * progress.value * distancePx
                    alpha = 1f - progress.value
                },
            ) { content(old) }
        }
    }
}

/**
 * Coordinates hiding/revealing the 3D bottom bar and Plan/Settings sub-tabs when scrolling lists.
 * Uses [HideOnScroll] hysteresis and resets immediately when changing pages.
 */
@Stable
internal class TavernBarScrollState(
    private val pager: PagerState,
    hideAfterPx: Float,
    showAfterPx: Float,
    nearTopPx: Float,
) {
    private val tracker = HideOnScroll(hideAfterPx, showAfterPx, nearTopPx)
    private val fromTop = HashMap<Int, Float>()

    var visible by mutableStateOf(true)
        private set

    var subVisible by mutableStateOf(true)
        private set

    fun show() {
        tracker.show()
        visible = true
        subVisible = true
    }

    val connection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            val dy = -consumed.y // positive: list scrolled down toward its end
            if (dy == 0f) return Offset.Zero
            val page = pager.currentPage
            val distance = ((fromTop[page] ?: 0f) + dy).coerceAtLeast(0f)
            fromTop[page] = distance
            if (pager.isScrollInProgress) {
                show()
                return Offset.Zero
            }
            visible = tracker.onScroll(dy, distance)
            subVisible = visible
            return Offset.Zero
        }
    }
}

@Composable
internal fun rememberTavernBarScrollState(pager: PagerState): TavernBarScrollState {
    val density = LocalDensity.current
    val state = remember(pager, density) {
        with(density) { TavernBarScrollState(pager, 12.dp.toPx(), 20.dp.toPx(), 24.dp.toPx()) }
    }
    LaunchedEffect(state, pager) {
        snapshotFlow { pager.isScrollInProgress }.collect { moving -> if (moving) state.show() }
    }
    return state
}
