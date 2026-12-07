package com.snkb.chieftimer.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.time.LocalDate

/** Loads bundled yearly Clashmas Tree assets (`assets/clashmas/<year>.webp`) for Winter Village visuals. */
object ClashmasTree {
    fun pickYear(available: Collection<Int>, year: Int): Int? = available.filter { it <= year }.maxOrNull()

    private fun yearOf(name: String): Int? =
        Regex("^(\\d{4})\\.webp$").matchEntire(name)?.groupValues?.get(1)?.toIntOrNull()

    private fun bundled(c: Context): Set<Int> =
        (runCatching { c.assets.list("clashmas") }.getOrNull() ?: emptyArray()).mapNotNull { yearOf(it) }.toSet()

    fun bitmap(c: Context, heightPx: Int, year: Int = LocalDate.now().year): Bitmap? = runCatching {
        val y = pickYear(bundled(c), year) ?: return null
        val src = c.assets.open("clashmas/$y.webp").use { BitmapFactory.decodeStream(it) } ?: return null
        if (src.height <= 0) return null
        val w = (src.width * heightPx.toFloat() / src.height).toInt().coerceAtLeast(1)
        Bitmap.createScaledBitmap(src, w, heightPx, true)
    }.getOrNull()
}
