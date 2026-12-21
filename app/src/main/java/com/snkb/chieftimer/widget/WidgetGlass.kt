package com.snkb.chieftimer.widget

import android.Manifest
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Environment
import android.util.LruCache
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.snkb.chieftimer.R
import java.util.Objects
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

const val GLASS_FROST = "frost"
const val GLASS_LIQUID = "liquid_glass"

/**
 * Glue between the two glass widget themes (Frosted glass & Liquid glass), the wallpaper and widget layouts.
 */
object WidgetGlass {
    private const val PREFS = "widget_glass"
    private const val BUDGET_PX = 150_000 // ~600 KB, well under RemoteViews Binder limit

    private val cache = object : LruCache<String, Bitmap>(6) {}
    @Volatile private var wallpaper: Pair<Int, Bitmap>? = null

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isFrost(theme: String?): Boolean = theme == GLASS_FROST
    fun isLiquid(theme: String?): Boolean = theme == GLASS_LIQUID || theme == "liquid"
    fun isGlass(theme: String?): Boolean = isFrost(theme) || isLiquid(theme)

    fun styleOf(panelRes: Int): String? = when (panelRes) {
        R.drawable.widget_panel_frost -> GLASS_FROST
        R.drawable.widget_panel_liquid -> GLASS_LIQUID
        else -> null
    }

    /** Wallpaper access: "All files access" on Android 13+, "Photos and media" on Android 10 to 12. */
    fun hasAccess(c: Context): Boolean = when {
        Build.VERSION.SDK_INT >= 33 -> runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
        Build.VERSION.SDK_INT >= 29 ->
            c.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        else -> false
    }

    fun skipped(c: Context): Boolean = prefs(c).getBoolean("skipped", false)
    fun setSkipped(c: Context, v: Boolean) = prefs(c).edit().putBoolean("skipped", v).apply()

    /** True while at least one widget shows a glass theme. */
    fun inUse(c: Context): Boolean = prefs(c).getStringSet("active", emptySet()).orEmpty().isNotEmpty()

    private fun mark(c: Context, id: Int, on: Boolean) {
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val p = prefs(c)
        val set = p.getStringSet("active", emptySet()).orEmpty().toMutableSet()
        if (if (on) set.add(id.toString()) else set.remove(id.toString())) {
            p.edit().putStringSet("active", set).apply()
        }
    }

    fun forget(c: Context, id: Int) {
        mark(c, id, false)
        prefs(c).edit().remove("x_$id").remove("y_$id").apply()
    }

    fun isLive(c: Context): Boolean = runCatching { WallpaperManager.getInstance(c).wallpaperInfo != null }.getOrDefault(false)

    private fun revision(c: Context): Int = runCatching {
        WallpaperManager.getInstance(c).getWallpaperId(WallpaperManager.FLAG_SYSTEM)
    }.getOrDefault(0)

    @Synchronized
    fun wallpaper(c: Context): Bitmap? {
        if (!hasAccess(c) || isLive(c)) return null
        val rev = revision(c)
        wallpaper?.let { if (it.first == rev && !it.second.isRecycled) return it.second }
        val wm = WallpaperManager.getInstance(c)
        val decoded = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            wm.getWallpaperFile(WallpaperManager.FLAG_SYSTEM)?.use {
                BitmapFactory.decodeFileDescriptor(it.fileDescriptor, null, bounds)
            }
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > 1800) sample *= 2
            wm.getWallpaperFile(WallpaperManager.FLAG_SYSTEM)?.use {
                BitmapFactory.decodeFileDescriptor(
                    it.fileDescriptor,
                    null,
                    BitmapFactory.Options().apply { inSampleSize = sample },
                )
            }
        }.getOrNull() ?: runCatching {
            (wm.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
        }.getOrNull()
        if (decoded != null) wallpaper = rev to decoded
        return decoded
    }

    fun dropWallpaper() {
        wallpaper = null
        cache.evictAll()
    }

    fun place(c: Context, id: Int): Pair<Float, Float>? {
        val p = prefs(c)
        return if (p.contains("x_$id")) p.getFloat("x_$id", 0f) to p.getFloat("y_$id", 0f) else null
    }

    fun setPlace(c: Context, id: Int, x: Float, y: Float) {
        prefs(c).edit().putFloat("x_$id", x.coerceIn(0f, 1f)).putFloat("y_$id", y.coerceIn(0f, 1f)).apply()
        cache.evictAll()
    }

    fun sizeDp(c: Context, id: Int): Pair<Int, Int> {
        val o = AppWidgetManager.getInstance(c).getAppWidgetOptions(id)
        val land = c.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val w = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val h = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        return (if (w > 0) w else 250) to (if (h > 0) h else 110)
    }

    private fun night(c: Context) =
        (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    fun stamp(c: Context, id: Int, theme: String): Int =
        if (isGlass(theme)) Objects.hash(revision(c), hasAccess(c), place(c, id), sizeDp(c, id), night(c)) else 0

    /**
     * Replaces `rv.setInt(R.id.panel, "setBackgroundResource", panelRes)` in widgets with a `glass_bg` ImageView.
     */
    fun panel(c: Context, rv: RemoteViews, appWidgetId: Int, panelRes: Int, wrapsContent: Boolean = false, panelId: Int = R.id.panel) {
        rv.setInt(panelId, "setBackgroundResource", panelRes)
        val style = styleOf(panelRes)
        mark(c, appWidgetId, style != null)
        if (style == null) {
            rv.setViewVisibility(R.id.glass_bg, View.GONE)
            return
        }
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID || (wrapsContent && Build.VERSION.SDK_INT < 31)) {
            rv.setViewVisibility(R.id.glass_bg, View.GONE)
            return
        }
        val (wDp, hDp) = sizeDp(c, appWidgetId)
        val result = bitmap(c, appWidgetId, style, wDp, hDp)
        if (result == null) {
            rv.setViewVisibility(R.id.glass_bg, View.GONE)
            return
        }
        rv.setViewVisibility(R.id.glass_bg, View.VISIBLE)
        rv.setImageViewBitmap(R.id.glass_bg, result.first)
        if (result.second) rv.setInt(panelId, "setBackgroundResource", R.drawable.widget_panel_glass_clear)
        if (wrapsContent && Build.VERSION.SDK_INT >= 31) {
            rv.setViewLayoutHeight(panelId, hDp.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
        }
    }

    @Synchronized
    private fun bitmap(c: Context, id: Int, style: String, wDp: Int, hDp: Int): Pair<Bitmap, Boolean>? {
        val density = c.resources.displayMetrics.density
        val night = night(c)
        val wp = wallpaper(c)
        val at = place(c, id)
        val key = "v2|$id|$wDp|$hDp|$style|$night|${wp != null}|${revision(c)}|${at?.first}|${at?.second}"
        cache.get(key)?.let { return it to (wp != null) }
        val wPx = (wDp * density).toInt().coerceAtLeast(8)
        val hPx = (hDp * density).toInt().coerceAtLeast(8)
        val k = min(1f, sqrt(BUDGET_PX.toFloat() / (wPx * hPx)))
        val spec = WidgetGlassBitmapRenderer.Spec(wPx, hPx, k, density, night, style == GLASS_LIQUID)
        val out = runCatching {
            if (wp != null) {
                WidgetGlassBitmapRenderer.render(crop(c, wp, spec, at), spec)
            } else {
                val colors = if (Build.VERSION.SDK_INT >= 27) {
                    runCatching { WallpaperManager.getInstance(c).getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull()
                } else null
                if (colors == null) return null
                WidgetGlassBitmapRenderer.tint(spec, colors.primaryColor.toArgb(), colors.secondaryColor?.toArgb())
            }
        }.getOrNull() ?: return null
        cache.put(key, out)
        return out to (wp != null)
    }

    private fun crop(c: Context, wp: Bitmap, spec: WidgetGlassBitmapRenderer.Spec, at: Pair<Float, Float>?): Bitmap {
        val dm = c.resources.displayMetrics
        val sW = dm.widthPixels.toFloat()
        val sH = dm.heightPixels.toFloat()
        val s = max(sW / wp.width, sH / wp.height)
        val offX = (wp.width * s - sW) / 2f
        val offY = (wp.height * s - sH) / 2f
        val left = (at?.first ?: ((1f - spec.widthPx / sW) / 2f)) * sW
        val top = (at?.second ?: ((1f - spec.heightPx / sH) / 2f)) * sH
        val src = RectF((left + offX) / s, (top + offY) / s, (left + spec.widthPx + offX) / s, (top + spec.heightPx + offY) / s)
        val r = Rect(
            src.left.toInt().coerceIn(0, wp.width - 2),
            src.top.toInt().coerceIn(0, wp.height - 2),
            src.right.toInt().coerceIn(2, wp.width),
            src.bottom.toInt().coerceIn(2, wp.height),
        )
        val out = Bitmap.createBitmap(spec.outW, spec.outH, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(wp, r, Rect(0, 0, spec.outW, spec.outH), Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }
}
