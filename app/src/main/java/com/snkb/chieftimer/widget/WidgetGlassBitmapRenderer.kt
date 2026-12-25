package com.snkb.chieftimer.widget

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.HardwareRenderer
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.os.Build
import androidx.annotation.RequiresApi
import kotlin.math.max
import kotlin.random.Random

/**
 * Paints the background image of the two glass widget themes from a crop of the wallpaper.
 *
 * Frosted: GPU blur (RenderEffect on a RenderNode drawn by a HardwareRenderer, API 31+; a box blur below), saturation boost,
 * milky scrim, a little grain and a hairline border. Liquid (API 33+): the wallpaper crop is pre-blurred and run through an
 * AGSL lens shader that bends and splits colour along the edge, then lit with two specular lobes. Below API 33 Liquid gets the
 * pre-blurred crop with a painted rim instead. Everything is drawn once at a capped size ([Spec.k]) and stretched by the widget.
 */
object WidgetGlassBitmapRenderer {

    class Spec(
        val widthPx: Int,
        val heightPx: Int,
        /** Scale of the output against real pixels, so the picture stays under the Binder limit. */
        val k: Float,
        val density: Float,
        val night: Boolean,
        val liquid: Boolean,
    ) {
        val outW get() = max(8, (widthPx * k).toInt())
        val outH get() = max(8, (heightPx * k).toInt())
        fun dp(v: Float) = v * density * k
    }

    private const val AGSL = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float bevel;
uniform float dispersion;
uniform float lum;
uniform float night;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

float2 clampc(float2 c) { return clamp(c, float2(0.5), size - 0.5); }

half4 main(float2 fc) {
    float2 half_ = size * 0.5;
    float2 p = fc - half_;
    float d = sdRoundedBox(p, half_, radius);
    float cover = clamp(0.5 - d, 0.0, 1.0);
    if (cover <= 0.0) { return half4(0.0); }
    float inside = max(-d, 0.0);
    float e = 1.0;
    float2 n = float2(
        sdRoundedBox(p + float2(e, 0.0), half_, radius) - sdRoundedBox(p - float2(e, 0.0), half_, radius),
        sdRoundedBox(p + float2(0.0, e), half_, radius) - sdRoundedBox(p - float2(0.0, e), half_, radius));
    n = normalize(n + float2(0.00001));
    // Inverse power falloff: strongest at the rim, gone a few bevel widths inside. Content is pulled in from outside the edge.
    float k = bevel * 0.35;
    float strength = pow(1.0 + inside / k, -2.0);
    float amount = bevel * 0.9 * strength;
    half3 col;
    col.r = content.eval(clampc(fc + n * amount * (1.0 + dispersion))).r;
    col.g = content.eval(clampc(fc + n * amount)).g;
    col.b = content.eval(clampc(fc + n * amount * (1.0 - dispersion))).b;
    // Adaptive scrim: light mode keeps a light veil behind dark text; night mode deepens the dark veil on bright wallpapers.
    float dark = clamp((lum - 0.35) / 0.4, 0.0, 1.0);
    half3 veil = mix(half3(1.0), half3(0.05, 0.06, 0.08), night);
    float veilA = mix(mix(0.16, 0.30, dark), mix(0.32, 0.56, dark), night);
    col = mix(col, veil, veilA);
    // Two lobes: strong from the top left, a weaker bounce from the bottom right, both hugging the rim.
    float rim = exp(-inside / (bevel * 0.14));
    float l1 = pow(max(dot(n, normalize(float2(-0.7, -0.7))), 0.0), 2.5);
    float l2 = pow(max(dot(n, normalize(float2(0.7, 0.7))), 0.0), 2.5) * 0.45;
    float spec = rim * (l1 + l2);
    col += half3(spec * 0.85);
    // Faint even rim so the edge reads all the way round.
    col += half3(rim * 0.08);
    return half4(col * cover, cover);
}
"""

    /** The finished picture for [crop], a wallpaper region already drawn at [Spec.outW] x [Spec.outH]. */
    fun render(crop: Bitmap, spec: Spec): Bitmap {
        val blurPx = (if (spec.liquid) 14f else 45f) * spec.k
        val blurred = blur(crop, blurPx.coerceAtLeast(1f))
        val lum = meanLuminance(blurred)
        val base = if (spec.liquid && Build.VERSION.SDK_INT >= 33) {
            lens(blurred, spec, lum) ?: blurred
        } else blurred
        val out = Bitmap.createBitmap(spec.outW, spec.outH, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val shape = Path().apply { addRoundRect(RectF(0f, 0f, spec.outW.toFloat(), spec.outH.toFloat()), spec.dp(22f), spec.dp(22f), Path.Direction.CW) }
        val lensed = base !== blurred
        c.save()
        c.clipPath(shape)
        if (!lensed) {
            val sat = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.35f) }) }
            c.drawBitmap(blurred, 0f, 0f, sat)
            veil(c, spec, lum)
        } else {
            c.drawBitmap(base, 0f, 0f, null)
        }
        if (!spec.liquid) grain(c, spec)
        c.restore()
        if (spec.liquid && !lensed) paintedRim(c, spec)
        if (!spec.liquid) sheen(c, spec)
        border(c, spec)
        if (base !== blurred) base.recycle()
        if (blurred !== crop) blurred.recycle()
        return out
    }

    /** Low-resolution tint from the wallpaper's own colours, used when the wallpaper itself cannot be read. */
    fun tint(spec: Spec, primary: Int, secondary: Int?): Bitmap {
        val out = Bitmap.createBitmap(spec.outW, spec.outH, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val a = if (spec.night) 0x66 else 0x59
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, spec.outW.toFloat(), spec.outH.toFloat(),
                withAlpha(primary, a), withAlpha(secondary ?: primary, (a * 0.7f).toInt()), Shader.TileMode.CLAMP,
            )
        }
        c.drawRoundRect(RectF(0f, 0f, spec.outW.toFloat(), spec.outH.toFloat()), spec.dp(22f), spec.dp(22f), p)
        return out
    }

    // ---- blur ----

    private fun blur(src: Bitmap, radius: Float): Bitmap {
        if (Build.VERSION.SDK_INT >= 31) {
            hardware(src, RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))?.let { return it }
        }
        return boxBlur(src, radius)
    }

    @RequiresApi(33)
    private fun lens(blurred: Bitmap, spec: Spec, lum: Float): Bitmap? = runCatching {
        val shader = RuntimeShader(AGSL)
        shader.setFloatUniform("size", spec.outW.toFloat(), spec.outH.toFloat())
        shader.setFloatUniform("radius", spec.dp(22f))
        shader.setFloatUniform("bevel", (42f * spec.k).coerceAtLeast(6f))
        shader.setFloatUniform("dispersion", 0.12f)
        shader.setFloatUniform("lum", lum)
        shader.setFloatUniform("night", if (spec.night) 1f else 0f)
        hardware(blurred, RenderEffect.createRuntimeShaderEffect(shader, "content"))
    }.getOrNull()

    /** Draws [src] through [effect] on the GPU and reads the result back. Null when the GPU path is unavailable. */
    @RequiresApi(31)
    private fun hardware(src: Bitmap, effect: RenderEffect): Bitmap? = runCatching {
        val w = src.width
        val h = src.height
        val reader = ImageReader.newInstance(
            w, h, PixelFormat.RGBA_8888, 1,
            HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT,
        )
        val node = RenderNode("glass")
        val renderer = HardwareRenderer()
        try {
            node.setPosition(0, 0, w, h)
            node.setRenderEffect(effect)
            val rc = node.beginRecording()
            rc.drawBitmap(src, 0f, 0f, null)
            node.endRecording()
            renderer.setContentRoot(node)
            renderer.setSurface(reader.surface)
            val request = renderer.createRenderRequest()
            if (Build.VERSION.SDK_INT >= 34) request.setWaitForPresent(true)
            request.syncAndDraw()
            var result: Bitmap? = null
            var tries = 0
            while (result == null && tries < 60) {
                val image = reader.acquireLatestImage()
                if (image != null) {
                    val buffer = image.hardwareBuffer
                    result = buffer?.let { Bitmap.wrapHardwareBuffer(it, null)?.copy(Bitmap.Config.ARGB_8888, false) }
                    buffer?.close()
                    image.close()
                } else {
                    Thread.sleep(10)
                    tries++
                }
            }
            result
        } finally {
            renderer.destroy()
            node.discardDisplayList()
            reader.close()
        }
    }.getOrNull()

    /** Software fallback: shrink, three box passes, grow. */
    private fun boxBlur(src: Bitmap, radius: Float): Bitmap {
        val f = (radius / 3f).coerceAtLeast(1f)
        val sw = (src.width / f).toInt().coerceAtLeast(2)
        val sh = (src.height / f).toInt().coerceAtLeast(2)
        val small = Bitmap.createScaledBitmap(src, sw, sh, true).copy(Bitmap.Config.ARGB_8888, true)
        val px = IntArray(sw * sh)
        small.getPixels(px, 0, sw, 0, 0, sw, sh)
        val r = max(1, (radius / f).toInt())
        repeat(3) {
            box(px, sw, sh, r, true)
            box(px, sw, sh, r, false)
        }
        small.setPixels(px, 0, sw, 0, 0, sw, sh)
        val out = Bitmap.createScaledBitmap(small, src.width, src.height, true)
        small.recycle()
        return out
    }

    private fun box(px: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val len = if (horizontal) w else h
        val lines = if (horizontal) h else w
        val line = IntArray(len)
        val d = 2 * r + 1
        for (l in 0 until lines) {
            for (i in 0 until len) line[i] = if (horizontal) px[l * w + i] else px[i * w + l]
            var ra = 0; var ga = 0; var ba = 0
            for (i in -r..r) {
                val c = line[i.coerceIn(0, len - 1)]
                ra += Color.red(c); ga += Color.green(c); ba += Color.blue(c)
            }
            for (i in 0 until len) {
                val v = Color.rgb(ra / d, ga / d, ba / d) or (0xFF shl 24)
                if (horizontal) px[l * w + i] = v else px[i * w + l] = v
                val add = line[(i + r + 1).coerceAtMost(len - 1)]
                val sub = line[(i - r).coerceAtLeast(0)]
                ra += Color.red(add) - Color.red(sub)
                ga += Color.green(add) - Color.green(sub)
                ba += Color.blue(add) - Color.blue(sub)
            }
        }
    }

    private fun meanLuminance(b: Bitmap): Float {
        val one = Bitmap.createScaledBitmap(b, 1, 1, true)
        val c = one.getPixel(0, 0)
        one.recycle()
        return (0.2126f * Color.red(c) + 0.7152f * Color.green(c) + 0.0722f * Color.blue(c)) / 255f
    }

    // ---- painted layers ----

    private fun veil(c: Canvas, spec: Spec, lum: Float) {
        val h = spec.outH.toFloat()
        val p = Paint().apply {
            shader = if (spec.night) {
                val k = ((lum - 0.35f) / 0.4f).coerceIn(0f, 1f)
                val top = (0x59 + (0x8C - 0x59) * k).toInt()
                val bot = (0x66 + (0x99 - 0x66) * k).toInt()
                LinearGradient(0f, 0f, 0f, h, (top shl 24) or 0x101418, (bot shl 24) or 0x080B0E, Shader.TileMode.CLAMP)
            } else {
                // Milky white; a bright wallpaper gets a touch more so dark text stays readable.
                val top = if (lum > 0.6f) 0x66FFFFFF else 0x4DFFFFFF
                LinearGradient(0f, 0f, 0f, h, top, 0x2EFFFFFF, Shader.TileMode.CLAMP)
            }
        }
        c.drawRect(0f, 0f, spec.outW.toFloat(), h, p)
    }

    private fun grain(c: Canvas, spec: Spec) {
        val n = 64
        val tile = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val rnd = Random(7)
        for (y in 0 until n) for (x in 0 until n) {
            val v = rnd.nextInt(256)
            tile.setPixel(x, y, Color.argb(0x0A, v, v, v)) // about 4 percent
        }
        val p = Paint().apply { shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) }
        c.drawRect(0f, 0f, spec.outW.toFloat(), spec.outH.toFloat(), p)
        tile.recycle()
    }

    /** One pixel of light just inside the top edge of the frosted pane. */
    private fun sheen(c: Canvas, spec: Spec) {
        val inset = spec.dp(1f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(1f, spec.dp(1f))
            shader = LinearGradient(0f, 0f, 0f, spec.dp(26f), 0x40FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        }
        val r = spec.dp(22f) - inset
        c.drawRoundRect(RectF(inset * 2, inset * 2, spec.outW - inset * 2, spec.outH - inset * 2), r, r, p)
    }

    /** Liquid below API 33: no lens, so a bevel is painted instead. */
    private fun paintedRim(c: Canvas, spec: Spec) {
        val w = spec.outW.toFloat()
        val h = spec.outH.toFloat()
        val veil = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h, if (spec.night) 0x40101418 else 0x33FFFFFF, if (spec.night) 0x59080B0E else 0x14FFFFFF, Shader.TileMode.CLAMP)
        }
        val shape = Path().apply { addRoundRect(RectF(0f, 0f, w, h), spec.dp(22f), spec.dp(22f), Path.Direction.CW) }
        c.save(); c.clipPath(shape); c.drawRect(0f, 0f, w, h, veil); c.restore()
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(2f, spec.dp(2.5f))
            shader = LinearGradient(0f, 0f, w, h, intArrayOf(0xB3FFFFFF.toInt(), 0x33FFFFFF, 0x80FFFFFF.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        }
        val i = rim.strokeWidth / 2f
        c.drawRoundRect(RectF(i, i, w - i, h - i), spec.dp(22f) - i, spec.dp(22f) - i, rim)
    }

    /** 1dp border lit from the top left (315 degrees). */
    private fun border(c: Canvas, spec: Spec) {
        val w = spec.outW.toFloat()
        val h = spec.outH.toFloat()
        val s = max(1f, spec.dp(1f))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = s
            shader = LinearGradient(0f, 0f, w, h, 0x59FFFFFF, 0x1AFFFFFF, Shader.TileMode.CLAMP)
        }
        val i = s / 2f
        c.drawRoundRect(RectF(i, i, w - i, h - i), spec.dp(22f) - i, spec.dp(22f) - i, p)
    }

    private fun withAlpha(color: Int, a: Int) = (color and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)
}


