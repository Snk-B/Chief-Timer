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
enum class GlassTint(
    val key: String,
    val accent: Color,
    val accentLight: Color,
    val accentDark: Color,
) {
    GOLD("gold", Color(0xFFF5C451), Color(0xFFFFE89E), Color(0xFF9E7014)),
    ICE("ice", Color(0xFFE5E7EB), Color(0xFFFFFFFF), Color(0xFF6B7280)),
    BLUE("blue", Color(0xFF38BDF8), Color(0xFFBAE6FD), Color(0xFF0369A1)),
    EMERALD("emerald", Color(0xFF34D399), Color(0xFFA7F3D0), Color(0xFF047857)),
    AMETHYST("amethyst", Color(0xFFC084FC), Color(0xFFE9D5FF), Color(0xFF7E22CE)),
    CORAL("coral", Color(0xFFFB7185), Color(0xFFFECDD3), Color(0xFFBE123C)),
    ;

    companion object {
        fun fromKey(key: String?): GlassTint = entries.firstOrNull { it.key == key } ?: GOLD
    }
}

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
    var tint by mutableStateOf(GlassTint.GOLD)
        private set

    fun init(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled = p.getBoolean("on", false)
        strength = p.getInt("strength", MEDIUM).coerceIn(LOW, HIGH)
        tint = GlassTint.fromKey(p.getString("tint", null))
    }

    fun setEnabled(context: Context, on: Boolean) {
        enabled = on
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
    }

    fun setStrength(context: Context, value: Int) {
        strength = value.coerceIn(LOW, HIGH)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("strength", strength).apply()
    }

    fun setTint(context: Context, value: GlassTint) {
        tint = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("tint", value.key).apply()
    }

    /** Crystal-clear optical blur radius in dp: crisp enough for refracted cards/text to stay readable like iOS 26. */
    internal fun blurDp(level: Int): Float = floatArrayOf(1.2f, 2.2f, 3.8f)[level.coerceIn(LOW, HIGH)]

    /** Ultra-transparent crystalline tint alpha so content shines vividly through the glass. */
    internal fun tintAlpha(level: Int): Float = floatArrayOf(0.02f, 0.03f, 0.045f)[level.coerceIn(LOW, HIGH)]

    /** Edge lens refraction displacement in dp (API 33+ AGSL shader). */
    internal fun refractDp(level: Int): Float = floatArrayOf(10f, 18f, 28f)[level.coerceIn(LOW, HIGH)]

    /** Saturation vibrancy multiplier for refracted backdrop colors. */
    internal fun vibrancy(level: Int): Float = floatArrayOf(1.12f, 1.22f, 1.32f)[level.coerceIn(LOW, HIGH)]

    /** Prismatic droplet rim refraction in dp when the magnifying lens sits over tabs. */
    internal fun dropletRefractDp(level: Int): Float = floatArrayOf(12f, 20f, 28f)[level.coerceIn(LOW, HIGH)]

    /** RGB chromatic dispersion split along the curved droplet rim. */
    internal fun dropletChroma(level: Int): Float = floatArrayOf(0.25f, 0.40f, 0.56f)[level.coerceIn(LOW, HIGH)]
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
    accentColor: Color = Color(0xFFFFD863),
    sheen: Float = 0f,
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
                    accentColor = accentColor,
                    sheen = sheen,
                )
                blurLayer.record { translate(-sampleOrigin.x, -sampleOrigin.y) { drawLayer(source) } }
                drawLayer(blurLayer)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                blurLayer.renderEffect = fallbackBlur
                blurLayer.record { translate(-sampleOrigin.x, -sampleOrigin.y) { drawLayer(source) } }
                drawLayer(blurLayer)
            }
            // Ultra-light crystalline tint + razor-thin specular top/bottom edge glint (keeps center crystal-clear like iOS 26).
            drawRect(tint)
            drawRect(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = 0.06f + 0.04f * activePop),
                        0.18f to Color.Transparent,
                        0.88f to Color.Transparent,
                        1.0f to Color.White.copy(alpha = 0.03f + 0.02f * activePop),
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
    private var lastAccent = 0UL
    private var lastSheen = -1f

    @RequiresApi(33)
    fun getOrCreate(
        width: Float,
        height: Float,
        cornerRadius: Float,
        blurPx: Float,
        refractPx: Float,
        vibrancy: Float,
        accentColor: Color,
        sheen: Float,
    ): RenderEffect {
        val w = width.coerceAtLeast(2f)
        val h = height.coerceAtLeast(2f)
        val qSheen = (sheen * 30f).toInt() / 30f
        val accentBits = accentColor.value
        cachedEffect?.let { existing ->
            if (w == lastW && h == lastH && blurPx == lastBlur && refractPx == lastRefract &&
                vibrancy == lastVibrancy && accentBits == lastAccent && qSheen == lastSheen
            ) {
                return existing
            }
        }
        val rt = (shader as? RuntimeShader) ?: RuntimeShader(LIQUID_GLASS_AGSL).also { shader = it }
        rt.setFloatUniform("resolution", w, h)
        rt.setFloatUniform("cornerRadius", cornerRadius)
        rt.setFloatUniform("refractStrength", refractPx)
        rt.setFloatUniform("vibrancy", vibrancy)
        rt.setFloatUniform("accentRgb", accentColor.red, accentColor.green, accentColor.blue)
        rt.setFloatUniform("sheen", qSheen)

        val blur = android.graphics.RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
        val refract = android.graphics.RenderEffect.createRuntimeShaderEffect(rt, "content")
        val chained = android.graphics.RenderEffect.createChainEffect(refract, blur).asComposeRenderEffect()
        lastW = w
        lastH = h
        lastBlur = blurPx
        lastRefract = refractPx
        lastVibrancy = vibrancy
        lastAccent = accentBits
        lastSheen = qSheen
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
            uniform float3 accentRgb;
            uniform float sheen;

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

                // Analytical rounded-capsule normal (zero extra SDF lookups).
                float2 inner = max(halfSize - float2(r), float2(0.0));
                float2 q = p - clamp(p, -inner, inner);
                float qLen = length(q);
                float2 grad = qLen > 0.0001 ? (q / qLen) : float2(0.0, -1.0);

                float bezelW = max(r * 0.72, refractStrength * 1.45);
                float edgeT = clamp(1.0 - distFromEdge / bezelW, 0.0, 1.0);
                float rimProfile = pow(edgeT, 2.05);

                // Deep convex rim refraction + gentle interior magnification + Snell RGB dispersion (1.12 / 1.00 / 0.88).
                float2 rimRefract = -grad * (rimProfile * refractStrength);
                float2 coreMag = -p * 0.045;
                float2 baseDisp = rimRefract + coreMag;

                float2 maxCoord = max(resolution - float2(1.0), float2(1.0));
                float2 uvR = clamp(fragCoord + baseDisp * 1.12, float2(1.0), maxCoord);
                float2 uvG = clamp(fragCoord + baseDisp, float2(1.0), maxCoord);
                float2 uvB = clamp(fragCoord + baseDisp * 0.88, float2(1.0), maxCoord);

                half rCh = content.eval(uvR).r;
                half gCh = content.eval(uvG).g;
                half bCh = content.eval(uvB).b;
                half3 rgb = half3(rCh, gCh, bCh);

                half luma = dot(rgb, half3(0.2126, 0.7152, 0.0722));
                rgb = mix(half3(luma), rgb, half(vibrancy));

                // Lower-rim internal caustic in the active theme accent (Android Y+ is down).
                float lowerRim = pow(edgeT, 2.4) * max(0.0, grad.y);
                rgb += half3(accentRgb) * half(lowerRim * 0.14);

                // Top-left diagonal crystal sheen (subtle so the glass center stays crystal-clear).
                float2 normP = p / max(halfSize, float2(1.0));
                float topSheen = smoothstep(0.82, -0.55, normP.x * 0.45 + normP.y * 0.95) * (1.0 - edgeT * 0.42);
                rgb = mix(rgb, half3(1.0), half(topSheen * 0.045));

                // Dual-direction Fresnel specular rim highlights.
                float rimBand = pow(edgeT, 3.3);
                float2 dirA = normalize(float2(-0.62, -0.78));
                float2 dirB = normalize(float2( 0.62,  0.78));
                float fresnelA = pow(max(0.0, dot(grad, dirA)), 1.5) * rimBand;
                float fresnelB = pow(max(0.0, dot(grad, dirB)), 1.9) * rimBand;
                rgb = mix(rgb, half3(0.99, 0.995, 1.0), half(clamp(fresnelA * 0.62, 0.0, 1.0)));
                rgb += half3(accentRgb) * half(fresnelB * 0.28);

                // Crisp optical contour modulated by top-left light bias.
                float strokeBand = smoothstep(0.90, 0.99, edgeT);
                float lightBias = clamp(dot(grad, dirA) * 0.5 + 0.5, 0.0, 1.0);
                rgb = mix(rgb, half3(0.96, 0.98, 1.0), half(strokeBand * (0.16 + 0.22 * lightBias)));

                // Sweeping specular sheen on tab transition (0 at rest).
                if (sheen > 0.001) {
                    float sweepPos = mix(-1.4, 1.4, sheen);
                    float sweepBand = exp(-pow((normP.x - normP.y * 0.35 - sweepPos) * 3.2, 2.0)) * sin(sheen * 3.14159);
                    rgb = mix(rgb, half3(1.0), half(clamp(sweepBand * 0.28, 0.0, 0.32)));
                }

                return half4(clamp(rgb, half3(0.0), half3(1.0)), 1.0);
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
    sheen: Float = 0f,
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
                accentColor = accentColor,
                sheen = sheen,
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
    private var lastAccent = 0UL
    private var lastSheen = -1f

    @RequiresApi(33)
    fun getOrCreate(
        width: Float,
        height: Float,
        refractPx: Float,
        chroma: Float,
        motionEnergy: Float,
        accentColor: Color,
        sheen: Float,
    ): RenderEffect {
        val w = width.coerceAtLeast(2f)
        val h = height.coerceAtLeast(2f)
        val qMotion = (motionEnergy * 30f).toInt() / 30f
        val qSheen = (sheen * 30f).toInt() / 30f
        val accentBits = accentColor.value
        cachedEffect?.let { existing ->
            if (w == lastW && h == lastH && refractPx == lastRefract && chroma == lastChroma &&
                qMotion == lastMotion && accentBits == lastAccent && qSheen == lastSheen
            ) {
                return existing
            }
        }
        val rt = (shader as? RuntimeShader) ?: RuntimeShader(LIQUID_DROPLET_AGSL).also { shader = it }
        rt.setFloatUniform("resolution", w, h)
        rt.setFloatUniform("refractStrength", refractPx)
        rt.setFloatUniform("chroma", chroma)
        rt.setFloatUniform("motion", qMotion)
        rt.setFloatUniform("accentRgb", accentColor.red, accentColor.green, accentColor.blue)
        rt.setFloatUniform("sheen", qSheen)

        val effect = android.graphics.RenderEffect.createRuntimeShaderEffect(rt, "content").asComposeRenderEffect()
        lastW = w
        lastH = h
        lastRefract = refractPx
        lastChroma = chroma
        lastMotion = qMotion
        lastAccent = accentBits
        lastSheen = qSheen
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
            uniform float3 accentRgb;
            uniform float sheen;

            float sdStadium(float2 p, float2 halfSize) {
                float r = min(halfSize.x, halfSize.y) - 0.5;
                float2 q = abs(p) - halfSize + float2(r);
                return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
            }

            half4 main(float2 fragCoord) {
                float2 halfSize = resolution * 0.5;
                float2 p = fragCoord - halfSize;

                float r = min(halfSize.x, halfSize.y);
                float d = sdStadium(p, halfSize);
                float distFromEdge = max(-d, 0.0);

                // Analytical stadium normal.
                float halfLen = max(0.0, halfSize.x - r);
                float2 q = float2(p.x - clamp(p.x, -halfLen, halfLen), p.y);
                float qLen = length(q);
                float2 grad = qLen > 0.0001 ? (q / qLen) : float2(0.0, -1.0);

                float bezelW = max(r * 0.74, 18.0);
                float edgeT = clamp(1.0 - distFromEdge / bezelW, 0.0, 1.0);
                float rimCurve = pow(edgeT, 2.05);

                // Convex rim refraction + calm interior magnification + Snell RGB dispersion.
                float maxPush = min(refractStrength * 0.72, bezelW * 0.62);
                float2 rimRefract = -grad * (rimCurve * maxPush * motion);
                float2 coreMag = -p * (0.085 * motion);
                float2 baseDisp = rimRefract + coreMag;

                float dispSpread = (0.08 + 0.10 * chroma) * motion;
                float2 maxCoord = max(resolution - float2(1.0), float2(1.0));
                float2 uvR = clamp(fragCoord + baseDisp * (1.0 + dispSpread), float2(1.0), maxCoord);
                float2 uvG = clamp(fragCoord + baseDisp, float2(1.0), maxCoord);
                float2 uvB = clamp(fragCoord + baseDisp * (1.0 - dispSpread), float2(1.0), maxCoord);

                half rCh = content.eval(uvR).r;
                half gCh = content.eval(uvG).g;
                half bCh = content.eval(uvB).b;
                half3 rgb = half3(rCh, gCh, bCh);

                half luma = dot(rgb, half3(0.2126, 0.7152, 0.0722));
                rgb = mix(half3(luma), rgb, half(1.06 + 0.10 * motion));

                // Lower internal caustic + diagonal crystal sheen.
                float lowerRim = pow(edgeT, 2.4) * max(0.0, grad.y);
                rgb += half3(accentRgb) * half(lowerRim * 0.18 * motion);

                float2 normP = p / max(halfSize, float2(1.0));
                float topSheen = smoothstep(0.82, -0.55, normP.x * 0.45 + normP.y * 0.95) * (1.0 - edgeT * 0.42);
                rgb = mix(rgb, half3(1.0), half(topSheen * 0.16 * motion));

                // Dual-direction Fresnel specular rim highlights + optical contour.
                float rimBand = pow(edgeT, 3.3);
                float2 dirA = normalize(float2(-0.62, -0.78));
                float2 dirB = normalize(float2( 0.62,  0.78));
                float fresnelA = pow(max(0.0, dot(grad, dirA)), 1.5) * rimBand;
                float fresnelB = pow(max(0.0, dot(grad, dirB)), 1.9) * rimBand;
                rgb = mix(rgb, half3(0.99, 0.995, 1.0), half(clamp(fresnelA * 0.78 * motion, 0.0, 1.0)));
                rgb += half3(accentRgb) * half(fresnelB * 0.42 * motion);

                float strokeBand = smoothstep(0.90, 0.99, edgeT);
                float lightBias = clamp(dot(grad, dirA) * 0.5 + 0.5, 0.0, 1.0);
                rgb = mix(rgb, half3(0.96, 0.98, 1.0), half(strokeBand * (0.20 + 0.30 * lightBias) * motion));

                if (sheen > 0.001) {
                    float sweepPos = mix(-1.4, 1.4, sheen);
                    float sweepBand = exp(-pow((normP.x - normP.y * 0.35 - sweepPos) * 3.2, 2.0)) * sin(sheen * 3.14159);
                    rgb = mix(rgb, half3(1.0), half(clamp(sweepBand * 0.35 * motion, 0.0, 0.38)));
                }

                return half4(clamp(rgb, half3(0.0), half3(1.0)), 1.0);
            }
        """
    }
}
