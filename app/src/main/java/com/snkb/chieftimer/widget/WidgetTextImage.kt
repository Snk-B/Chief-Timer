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
                if (shadow) setShadowLayer(1.2f * density, 0f, 0.8f * density, 0xF0000000.toInt())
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
}
