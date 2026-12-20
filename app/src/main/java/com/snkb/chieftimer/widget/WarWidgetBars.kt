package com.snkb.chieftimer.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF

/** Small horizontal bar pictures drawn once per redraw for the scrollable clan war widget. */
object WarWidgetBars {
    /** A rounded bar with two colours meeting at [fraction] (0..1), with a thin dark divider between them. */
    fun split(widthPx: Int, heightPx: Int, fraction: Float, left: Int, right: Int, divider: Int): Bitmap {
        val w = widthPx.coerceAtLeast(8)
        val h = heightPx.coerceAtLeast(4)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = h / 2f
        paint.color = right
        c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, paint)
        val splitX = (w * fraction.coerceIn(0f, 1f)).coerceIn(0f, w.toFloat())
        if (splitX > 0f) {
            paint.color = left
            c.drawRoundRect(RectF(0f, 0f, maxOf(h.toFloat(), splitX), h.toFloat()), r, r, paint)
        }
        if (splitX > 2f && splitX < w - 2f) {
            paint.color = divider
            val d = maxOf(2f, h * 0.25f)
            c.drawRect(splitX - d / 2f, 0f, splitX + d / 2f, h.toFloat(), paint)
        }
        return bmp
    }

    /** A rounded track filled to [fraction] (0..1). */
    fun fill(widthPx: Int, heightPx: Int, fraction: Float, fill: Int, track: Int): Bitmap {
        val w = widthPx.coerceAtLeast(8)
        val h = heightPx.coerceAtLeast(4)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = h / 2f
        paint.color = track
        c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, paint)
        val f = fraction.coerceIn(0f, 1f)
        if (f > 0f) {
            paint.color = fill
            c.drawRoundRect(RectF(0f, 0f, maxOf(h.toFloat(), w * f), h.toFloat()), r, r, paint)
        }
        return bmp
    }
}
