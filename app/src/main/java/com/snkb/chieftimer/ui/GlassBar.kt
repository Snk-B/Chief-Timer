package com.snkb.chieftimer.ui

import android.content.Context
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Optional iOS-inspired Liquid Glass backdrop for the floating bottom navigation capsule.
 *  - Android 13+ (API 33+): chains a hardware BlurEffect with an AGSL RuntimeShader that performs
 *    rounded-capsule SDF edge refraction, subtle RGB chromatic dispersion, vibrancy lift, and
 *    directional Fresnel rim caustics — redrawing strictly on scroll/interaction (0 FPS at rest).
 *  - Android 12 (API 31–32): graceful hardware frosted blur + crystalline tint + specular rim.
 *  - Off by default for zero GPU overhead unless enabled in Settings > Personalization.
 */
object GlassSetting {
    const val LOW = 0
    const val MEDIUM = 1
    const val HIGH = 2

    private const val PREFS = "glass_look"

    val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    var enabled by mutableStateOf(false)
        private set
    var strength by mutableIntStateOf(MEDIUM)
        private set

    fun init(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled = p.getBoolean("on", false)
        strength = p.getInt("strength", MEDIUM).coerceIn(LOW, HIGH)
    }

    fun setEnabled(context: Context, on: Boolean) {
        enabled = on
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
    }

    fun setStrength(context: Context, value: Int) {
        strength = value.coerceIn(LOW, HIGH)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("strength", strength).apply()
    }

    /** Crystal-clear optical blur radius in dp: crisp enough for refracted cards/text to stay readable. */
    internal fun blurDp(level: Int): Float = floatArrayOf(3f, 6f, 11f)[level.coerceIn(LOW, HIGH)]

    /** Ultra-transparent crystalline tint alpha so content shines vividly through the glass. */
    internal fun tintAlpha(level: Int): Float = floatArrayOf(0.05f, 0.08f, 0.12f)[level.coerceIn(LOW, HIGH)]

    /** Edge lens refraction displacement in dp (API 33+ AGSL shader). */
    internal fun refractDp(level: Int): Float = floatArrayOf(7f, 14f, 22f)[level.coerceIn(LOW, HIGH)]

    /** Saturation vibrancy multiplier for refracted backdrop colors. */
    internal fun vibrancy(level: Int): Float = floatArrayOf(1.10f, 1.18f, 1.26f)[level.coerceIn(LOW, HIGH)]

    /** Prismatic droplet rim refraction in dp when the magnifying lens sits over tabs. */
    internal fun dropletRefractDp(level: Int): Float = floatArrayOf(10f, 15f, 21f)[level.coerceIn(LOW, HIGH)]

    /** RGB chromatic dispersion split along the curved droplet rim. */
    internal fun dropletChroma(level: Int): Float = floatArrayOf(0.22f, 0.34f, 0.46f)[level.coerceIn(LOW, HIGH)]
}

internal val LocalGlassSource = compositionLocalOf<GraphicsLayer?> { null }

/** Records what is drawn into [layer] while still drawing it, so the floating capsule can refract/blur it. */
internal fun Modifier.glassSource(layer: GraphicsLayer, active: Boolean): Modifier =
    if (!active) this else drawWithContent {
        layer.record { this@drawWithContent.drawContent() }
        drawLayer(layer)
    }

/**
 * Renders the Liquid Glass optical backdrop inside a clipped capsule container.
 * Caches the chained [RenderEffect] per `(size, level)` so steady scrolling allocates nothing.
 */
@Composable
internal fun Modifier.liquidGlassBackdrop(
    source: GraphicsLayer,
    level: Int,
    blurLayer: GraphicsLayer,
    tintBase: Color,
    cornerRadius: Dp = 32.dp,
    activePop: Float = 0f,
    originOverride: Offset? = null,
): Modifier {
    val density = LocalDensity.current
    val blurPx = with(density) { GlassSetting.blurDp(level).dp.toPx() }
    val refractPx = with(density) { GlassSetting.refractDp(level).dp.toPx() }
    val radiusPx = with(density) { cornerRadius.toPx() }
    val vibrancy = GlassSetting.vibrancy(level)
    val fallbackBlur = remember(blurPx) { BlurEffect(blurPx, blurPx, TileMode.Clamp) }
    val shaderHolder = remember { LiquidGlassShaderCache() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val tint = tintBase.copy(alpha = GlassSetting.tintAlpha(level))

    return this
        .onGloballyPositioned { origin = it.positionInRoot() }
        .drawBehind {
            val sampleOrigin = originOverride ?: origin
            if (Build.VERSION.SDK_INT >= 33) {
                blurLayer.renderEffect = shaderHolder.getOrCreate(
                    width = size.width,
                    height = size.height,
                    cornerRadius = radiusPx,
                    blurPx = blurPx,
                    refractPx = refractPx,
                    vibrancy = vibrancy,
                )
                blurLayer.record { translate(-sampleOrigin.x, -sampleOrigin.y) { drawLayer(source) } }
                drawLayer(blurLayer)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                blurLayer.renderEffect = fallbackBlur
                blurLayer.record { translate(-sampleOrigin.x, -sampleOrigin.y) { drawLayer(source) } }
                drawLayer(blurLayer)
            }
            // Ultra-light crystalline tint + luminous frosted-glass veil so the outer bar reads cleanly over dark UI.
            drawRect(tint)
            drawRect(Color.White.copy(alpha = 0.075f + 0.055f * activePop))
            // Subtle top specular glint & delicate bottom caustic bounce.
            drawRect(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = 0.12f + 0.05f * activePop),
                        0.28f to Color.Transparent,
                        0.85f to Color.Transparent,
                        1.0f to Color.White.copy(alpha = 0.06f + 0.03f * activePop),
                    ),
                ),
            )
        }
}

/** Crisp hairline diagonal glass rim stroke. */
internal fun liquidGlassRim(activePop: Float = 0f): BorderStroke = BorderStroke(
    width = 1.dp,
    brush = Brush.linearGradient(
        colorStops = arrayOf(
            0.0f to Color.White.copy(alpha = 0.68f + 0.14f * activePop),
            0.32f to Color.White.copy(alpha = 0.14f + 0.06f * activePop),
            0.72f to Color.White.copy(alpha = 0.08f + 0.04f * activePop),
            1.0f to Color.White.copy(alpha = 0.36f + 0.12f * activePop),
        ),
    ),
)

private class LiquidGlassShaderCache {
    private var shader: Any? = null
    private var cachedEffect: RenderEffect? = null
    private var lastW = -1f
    private var lastH = -1f
    private var lastBlur = -1f
    private var lastRefract = -1f
    private var lastVibrancy = -1f

    @RequiresApi(33)
    fun getOrCreate(
        width: Float,
        height: Float,
        cornerRadius: Float,
        blurPx: Float,
        refractPx: Float,
        vibrancy: Float,
    ): RenderEffect {
        val w = width.coerceAtLeast(2f)
        val h = height.coerceAtLeast(2f)
        cachedEffect?.let { existing ->
            if (w == lastW && h == lastH && blurPx == lastBlur && refractPx == lastRefract && vibrancy == lastVibrancy) {
                return existing
            }
        }
        val rt = (shader as? RuntimeShader) ?: RuntimeShader(LIQUID_GLASS_AGSL).also { shader = it }
        rt.setFloatUniform("resolution", w, h)
        rt.setFloatUniform("cornerRadius", cornerRadius)
        rt.setFloatUniform("refractStrength", refractPx)
        rt.setFloatUniform("vibrancy", vibrancy)

        val blur = android.graphics.RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
        val refract = android.graphics.RenderEffect.createRuntimeShaderEffect(rt, "content")
        val chained = android.graphics.RenderEffect.createChainEffect(refract, blur).asComposeRenderEffect()
        lastW = w
        lastH = h
        lastBlur = blurPx
        lastRefract = refractPx
        lastVibrancy = vibrancy
        cachedEffect = chained
        return chained
    }

    companion object {
        private const val LIQUID_GLASS_AGSL = """
            uniform shader content;
            uniform float2 resolution;
            uniform float cornerRadius;
            uniform float refractStrength;
            uniform float vibrancy;

            float sdRoundedBox(float2 p, float2 b, float r) {
                float2 q = abs(p) - b + float2(r);
                return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
            }

            half4 main(float2 fragCoord) {
                float2 halfSize = resolution * 0.5;
                float r = min(cornerRadius, min(halfSize.x, halfSize.y) - 1.0);
                float2 p = fragCoord - halfSize;

                float d = sdRoundedBox(p, halfSize, r);
                float distFromEdge = max(-d, 0.0);

                float bezelWidth = max(refractStrength * 1.45, 18.0);
                float edgeT = clamp(1.0 - distFromEdge / bezelWidth, 0.0, 1.0);
                float lensProfile = edgeT * edgeT * (3.0 - 2.0 * edgeT);

                float eps = 1.5;
                float dx = sdRoundedBox(p + float2(eps, 0.0), halfSize, r) - sdRoundedBox(p - float2(eps, 0.0), halfSize, r);
                float dy = sdRoundedBox(p + float2(0.0, eps), halfSize, r) - sdRoundedBox(p - float2(0.0, eps), halfSize, r);
                float2 grad = float2(dx, dy);
                float gLen = length(grad);
                float2 normal = gLen > 0.0001 ? (grad / gLen) : float2(0.0, -1.0);

                float2 baseOffset = -normal * (lensProfile * lensProfile * refractStrength);
                float2 maxCoord = max(resolution - float2(1.0), float2(1.0));
                float2 uvR = clamp(fragCoord + baseOffset * 1.15, float2(1.0), maxCoord);
                float2 uvG = clamp(fragCoord + baseOffset, float2(1.0), maxCoord);
                float2 uvB = clamp(fragCoord + baseOffset * 0.85, float2(1.0), maxCoord);

                half rCh = content.eval(uvR).r;
                half gCh = content.eval(uvG).g;
                half bCh = content.eval(uvB).b;
                half3 rgb = half3(rCh, gCh, bCh);

                half luma = dot(rgb, half3(0.2126, 0.7152, 0.0722));
                rgb = mix(half3(luma), rgb, half(vibrancy));

                float topLight = clamp(-normal.y * 0.75 - normal.x * 0.25, 0.0, 1.0);
                float botLight = clamp(normal.y * 0.55 + normal.x * 0.30, 0.0, 1.0);
                float fresnel = pow(edgeT, 3.0);
                float rimGlow = fresnel * (0.24 * topLight + 0.10 * botLight + 0.03);
                rgb = clamp(rgb + half3(rimGlow), half3(0.0), half3(1.0));

                return half4(rgb, 1.0);
            }
        """
    }
}

/**
 * Wallverse / iOS-style Prismatic Magnifying Liquid Droplet Lens drawn OVER the floating tab bar.
 * Refracts, magnifies, and disperses RGB light around the curved lens perimeter over the actual tab icons & cards.
 */
@Composable
internal fun Modifier.liquidDropletLens(
    stageSnapshot: GraphicsLayer,
    dropLeftPx: Float,
    dropTopPx: Float,
    motionEnergy: Float,
    level: Int,
    lensLayer: GraphicsLayer,
    accentColor: Color,
): Modifier {
    val density = LocalDensity.current
    val refractPx = with(density) { GlassSetting.dropletRefractDp(level).dp.toPx() }
    val chroma = GlassSetting.dropletChroma(level)
    val shaderHolder = remember { LiquidDropletShaderCache() }
    return this.drawBehind {
        if (Build.VERSION.SDK_INT >= 33) {
            lensLayer.renderEffect = shaderHolder.getOrCreate(
                width = size.width,
                height = size.height,
                refractPx = refractPx,
                chroma = chroma,
                motionEnergy = motionEnergy,
            )
            lensLayer.record {
                translate(-dropLeftPx, -dropTopPx) { drawLayer(stageSnapshot) }
            }
            drawLayer(lensLayer)
        } else {
            drawRect(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = 0.14f + 0.12f * motionEnergy),
                        0.45f to Color.White.copy(alpha = 0.05f),
                        1.0f to accentColor.copy(alpha = 0.10f + 0.06f * motionEnergy),
                    ),
                ),
            )
        }
    }
}

internal fun dropletRim(motionEnergy: Float): BorderStroke = BorderStroke(
    width = (1.15f + 0.35f * motionEnergy).dp,
    brush = Brush.linearGradient(
        colorStops = arrayOf(
            0.0f to Color.White.copy(alpha = (0.82f + 0.16f * motionEnergy).coerceAtMost(0.98f)),
            0.32f to Color.White.copy(alpha = 0.18f),
            0.68f to Color.White.copy(alpha = 0.14f),
            1.0f to Color.White.copy(alpha = (0.58f + 0.24f * motionEnergy).coerceAtMost(0.84f)),
        ),
    ),
)

private class LiquidDropletShaderCache {
    private var shader: Any? = null
    private var cachedEffect: RenderEffect? = null
    private var lastW = -1f
    private var lastH = -1f
    private var lastRefract = -1f
    private var lastChroma = -1f
    private var lastMotion = -1f

    @RequiresApi(33)
    fun getOrCreate(
        width: Float,
        height: Float,
        refractPx: Float,
        chroma: Float,
        motionEnergy: Float,
    ): RenderEffect {
        val w = width.coerceAtLeast(2f)
        val h = height.coerceAtLeast(2f)
        val qMotion = (motionEnergy * 30f).toInt() / 30f
        cachedEffect?.let { existing ->
            if (w == lastW && h == lastH && refractPx == lastRefract && chroma == lastChroma && qMotion == lastMotion) {
                return existing
            }
        }
        val rt = (shader as? RuntimeShader) ?: RuntimeShader(LIQUID_DROPLET_AGSL).also { shader = it }
        rt.setFloatUniform("resolution", w, h)
        rt.setFloatUniform("refractStrength", refractPx)
        rt.setFloatUniform("chroma", chroma)
        rt.setFloatUniform("motion", qMotion)

        val effect = android.graphics.RenderEffect.createRuntimeShaderEffect(rt, "content").asComposeRenderEffect()
        lastW = w
        lastH = h
        lastRefract = refractPx
        lastChroma = chroma
        lastMotion = qMotion
        cachedEffect = effect
        return effect
    }

    companion object {
        private const val LIQUID_DROPLET_AGSL = """
            uniform shader content;
            uniform float2 resolution;
            uniform float refractStrength;
            uniform float chroma;
            uniform float motion;

            float sdStadium(float2 p, float2 halfSize) {
                float r = min(halfSize.x, halfSize.y) - 0.5;
                float2 q = abs(p) - halfSize + float2(r);
                return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
            }

            half4 main(float2 fragCoord) {
                float2 halfSize = resolution * 0.5;
                float2 p = fragCoord - halfSize;

                float d = sdStadium(p, halfSize);
                float distFromEdge = max(-d, 0.0);

                float minHalf = min(halfSize.x, halfSize.y);
                float bevelWidth = clamp(minHalf * 0.28, 18.0, 44.0);
                float edgeT = clamp(1.0 - distFromEdge / bevelWidth, 0.0, 1.0);
                float rimCurve = pow(edgeT, 1.8);

                float eps = 1.5;
                float dx = sdStadium(p + float2(eps, 0.0), halfSize) - sdStadium(p - float2(eps, 0.0), halfSize);
                float dy = sdStadium(p + float2(0.0, eps), halfSize) - sdStadium(p - float2(0.0, eps), halfSize);
                float2 grad = float2(dx, dy);
                float gLen = length(grad);
                float2 normal = gLen > 0.0001 ? (grad / gLen) : float2(0.0, -1.0);

                // Calm, crystal-clear center (~1.045x) + strictly monotonic rim meniscus (never folds over or duplicates icons/text).
                float zoom = 1.0 + 0.045 * motion;
                float2 zoomedCoord = halfSize + p / zoom;
                float maxPush = min(refractStrength * 0.36, bevelWidth * 0.50);
                float2 lensPush = -normal * (rimCurve * maxPush * motion);
                float2 baseCoord = zoomedCoord + lensPush;

                // Delicate 1.5-3.5px prismatic RGB dispersion strictly on the outermost curved rim (0 in center).
                float chromaMask = pow(edgeT, 3.0);
                float chromaPx = min(refractStrength * chroma * 0.22, 3.5);
                float2 chromaVec = normal * (chromaMask * chromaPx * motion);
                float2 maxCoord = max(resolution - float2(1.0), float2(1.0));
                float2 uvR = clamp(baseCoord - chromaVec, float2(1.0), maxCoord);
                float2 uvG = clamp(baseCoord, float2(1.0), maxCoord);
                float2 uvB = clamp(baseCoord + chromaVec, float2(1.0), maxCoord);

                half rCh = content.eval(uvR).r;
                half gCh = content.eval(uvG).g;
                half bCh = content.eval(uvB).b;
                half3 rgb = half3(rCh, gCh, bCh);

                half luma = dot(rgb, half3(0.2126, 0.7152, 0.0722));
                rgb = mix(half3(luma), rgb, half(1.05 + 0.08 * motion));

                // 3D convex pearlescent white Fresnel rim (top-left & bottom-right) + soft inner bevel glow + subtle clear-glass lift.
                float topLeftArc = clamp(-normal.y * 0.78 - normal.x * 0.42, 0.0, 1.0);
                float botRightArc = clamp(normal.y * 0.72 + normal.x * 0.38, 0.0, 1.0);
                float directional = topLeftArc + botRightArc * 0.72;
                float innerBevelGlow = pow(edgeT, 2.8) * (0.14 + 0.14 * directional);
                float rimSpecular = pow(edgeT, 6.5) * (0.18 + 0.38 * directional);
                float glassSheen = 0.045 + 0.03 * clamp(-p.y / max(halfSize.y, 1.0), 0.0, 1.0);
                rgb = clamp(rgb + half3((innerBevelGlow + rimSpecular + glassSheen) * motion), half3(0.0), half3(1.0));

                return half4(rgb, 1.0);
            }
        """
    }
}
