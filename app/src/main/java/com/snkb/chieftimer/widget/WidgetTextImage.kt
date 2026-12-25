package com.snkb.chieftimer.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.res.ResourcesCompat
import com.snkb.chieftimer.R
import com.snkb.chieftimer.ui.theme.AppFont
import com.snkb.chieftimer.ui.theme.AppFontStore
import kotlin.math.ceil

/**
 * Draws widget display labels into a crisp bitmap using the chosen [AppFont] when launchers ignore
 * `android:fontFamily` inside `RemoteViews`, falling back to the plain `TextView` for [AppFont.SYSTEM].
 */
object WidgetTextImage {
    private fun typeface(ctx: Context, font: AppFont): Typeface? = when (font) {
        AppFont.SUPERCELL -> runCatching { ResourcesCompat.getFont(ctx, R.font.clash_regular) }.getOrNull()
        AppFont.CLASH -> runCatching { ResourcesCompat.getFont(ctx, R.font.lilita_one) }.getOrNull()
        AppFont.SYSTEM -> null
    }

    private fun isLight(color: Int): Boolean {
        val l = 0.299f * android.graphics.Color.red(color) +
            0.587f * android.graphics.Color.green(color) +
            0.114f * android.graphics.Color.blue(color)
        return l > 140f
    }

    class Part(val text: String, val sizeDp: Float, val color: Int)

    fun apply(
        ctx: Context,
        rv: RemoteViews,
        textId: Int,
        imgId: Int,
        parts: List<Part>,
        maxWidthDp: Float,
        heightDp: Float,
        shadow: Boolean = true,
    ): Boolean {
        val font = AppFontStore.get(ctx)
        val tf = if (AppFontStore.widgetUsesAppFont(ctx)) typeface(ctx, font) else null
        val density = ctx.resources.displayMetrics.density
        if (tf == null || parts.isEmpty() || parts.all { it.text.isEmpty() }) {
            rv.setViewVisibility(imgId, View.GONE)
            rv.setViewVisibility(textId, if (parts.isEmpty()) View.GONE else View.VISIBLE)
            return false
        }
        val scale = AppFontStore.scale(font)
        val padX = 1.5f * density
        var remaining = (maxWidthDp * density - 2f * padX).coerceAtLeast(16f * density)
        val paints = parts.map { p ->
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = tf
                textSize = p.sizeDp * scale * density
                color = p.color
                if (shadow && isLight(p.color)) setShadowLayer(1.2f * density, 0f, 0.8f * density, 0xF0000000.toInt())
            }
        }
        val shown = ArrayList<CharSequence>(parts.size)
        parts.forEachIndexed { i, p ->
            val t = TextUtils.ellipsize(p.text, paints[i], remaining.coerceAtLeast(0f), TextUtils.TruncateAt.END)
            shown += t
            remaining -= paints[i].measureText(t, 0, t.length)
        }
        val widths = shown.mapIndexed { i, t -> paints[i].measureText(t, 0, t.length) }
        val big = paints.maxByOrNull { it.textSize }!!
        val fm = big.fontMetrics
        val w = ceil(widths.sum() + 2f * padX).toInt().coerceAtLeast(1)
        val textH = fm.descent - fm.ascent
        val h = maxOf(ceil(heightDp * density).toInt(), ceil(textH + 2f * density).toInt()).coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val baseline = (h - textH) / 2f - fm.ascent
        var x = padX
        shown.forEachIndexed { i, t ->
            c.drawText(t, 0, t.length, x, baseline, paints[i])
            x += widths[i]
        }
        rv.setImageViewBitmap(imgId, bmp)
        rv.setViewVisibility(imgId, View.VISIBLE)
        rv.setViewVisibility(textId, View.GONE)
        return true
    }

    /** Multi-line display label renderer for widget footers when the chosen [AppFont] is synced to widgets. */
    fun applyLines(
        ctx: Context,
        rv: RemoteViews,
        textId: Int,
        imgId: Int,
        lines: List<List<Part>>,
        maxWidthDp: Float,
        shadow: Boolean = false,
    ): Boolean {
        val font = AppFontStore.get(ctx)
        val tf = if (AppFontStore.widgetUsesAppFont(ctx)) typeface(ctx, font) else null
        val rows = lines.filter { l -> l.any { it.text.isNotEmpty() } }
        if (tf == null || rows.isEmpty()) {
            rv.setViewVisibility(imgId, View.GONE)
            rv.setViewVisibility(textId, if (rows.isEmpty()) View.GONE else View.VISIBLE)
            return false
        }
        val density = ctx.resources.displayMetrics.density
        val scale = AppFontStore.scale(font)
        val pad = 2f * density
        class Run(val text: CharSequence, val paint: TextPaint, val width: Float)
        val built = rows.map { line ->
            var remaining = (maxWidthDp * density - 2f * pad).coerceAtLeast(16f * density)
            line.map { p ->
                val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = tf
                    textSize = p.sizeDp * scale * density
                    color = p.color
                    if (shadow && isLight(p.color)) setShadowLayer(1.2f * density, 0f, 0.8f * density, 0xF0000000.toInt())
                }
                val t = TextUtils.ellipsize(p.text, paint, remaining.coerceAtLeast(0f), TextUtils.TruncateAt.END)
                val w = paint.measureText(t, 0, t.length)
                remaining -= w
                Run(t, paint, w)
            }
        }
        val lineH = built.map { l -> l.maxOf { it.paint.fontMetrics.descent - it.paint.fontMetrics.ascent } }
        val w = ceil(built.maxOf { l -> l.sumOf { it.width.toDouble() }.toFloat() } + 2f * pad).toInt().coerceAtLeast(1)
        val h = ceil(lineH.sum() + 2f * pad).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        var y = pad
        built.forEachIndexed { i, l ->
            val ascent = l.maxOf { -it.paint.fontMetrics.ascent }
            var x = pad
            l.forEach { r ->
                c.drawText(r.text, 0, r.text.length, x, y + ascent, r.paint)
                x += r.width
            }
            y += lineH[i]
        }
        rv.setImageViewBitmap(imgId, bmp)
        rv.setViewVisibility(imgId, View.VISIBLE)
        rv.setViewVisibility(textId, View.GONE)
        return true
    }
}
