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
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.util.LruCache
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.snkb.chieftimer.R
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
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

    /** Opt-in: bake a blurred crop of the static wallpaper into glass widgets (moves with the widget when swiping). */
    fun useWallpaperBlur(c: Context): Boolean = prefs(c).getBoolean("wallpaper_blur", false)
    fun setUseWallpaperBlur(c: Context, enabled: Boolean) {
        prefs(c).edit().putBoolean("wallpaper_blur", enabled).apply()
        cache.evictAll()
    }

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
        prefs(c).edit().remove("x_$id").remove("y_$id").remove("wx_$id").remove("wy_$id").apply()
    }

    internal fun isSystemImageWrapper(packageName: String?, serviceName: String?): Boolean {
        val pkg = packageName.orEmpty().lowercase(Locale.ROOT)
        val svc = serviceName.orEmpty().lowercase(Locale.ROOT)
        return pkg == "android" ||
            pkg.contains("systemui") ||
            pkg.startsWith("com.samsung.android.wallpaper") ||
            pkg.startsWith("com.samsung.android.app.dressroom") ||
            pkg.startsWith("com.miui.") ||
            svc.contains("imagewallpaper")
    }

    private fun customFile(c: Context) = File(c.applicationContext.filesDir, "glass_wallpaper.jpg")

    fun hasCustomWallpaper(c: Context): Boolean = customFile(c).let { it.isFile && it.length() > 0L }

    fun clearCustomWallpaper(c: Context) {
        runCatching { customFile(c).delete() }
        dropWallpaper()
    }

    fun saveCustomWallpaper(c: Context, uri: Uri): Boolean = runCatching {
        val resolver = c.applicationContext.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching false
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > 1800) sample *= 2
        val raw = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return@runCatching false
        val orientation = runCatching {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        val matrix = Matrix().apply {
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(270f); postScale(-1f, 1f) }
            }
        }
        val finalBmp = if (!matrix.isIdentity) {
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
                if (it !== raw) raw.recycle()
            }
        } else raw
        val dst = customFile(c)
        val tmp = File(dst.parentFile, "${dst.name}.tmp")
        try {
            FileOutputStream(tmp).use { out ->
                if (!finalBmp.compress(Bitmap.CompressFormat.JPEG, 92, out)) return@runCatching false
            }
            if (!tmp.renameTo(dst)) {
                tmp.copyTo(dst, overwrite = true)
                tmp.delete()
            }
        } finally {
            finalBmp.recycle()
        }
        dropWallpaper()
        true
    }.getOrDefault(false)

    private fun readSystemWallpaper(c: Context): Bitmap? {
        val wm = WallpaperManager.getInstance(c)
        return runCatching {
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
    }

    fun isLive(c: Context): Boolean {
        if (hasCustomWallpaper(c)) return false
        val info = runCatching { WallpaperManager.getInstance(c).wallpaperInfo }.getOrNull() ?: return false
        if (isSystemImageWrapper(info.packageName, info.serviceName)) return wallpaper(c) == null
        return true
    }

    private fun revision(c: Context): Int {
        if (hasCustomWallpaper(c)) {
            val f = customFile(c)
            return Objects.hash("custom", f.lastModified(), f.length())
        }
        return runCatching {
            WallpaperManager.getInstance(c).getWallpaperId(WallpaperManager.FLAG_SYSTEM)
        }.getOrDefault(0)
    }

    @Synchronized
    fun wallpaper(c: Context): Bitmap? {
        val rev = revision(c)
        wallpaper?.let { if (it.first == rev && !it.second.isRecycled) return it.second }
        val decoded = if (hasCustomWallpaper(c)) {
            runCatching {
                val f = customFile(c)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.absolutePath, bounds)
                var sample = 1
                while (max(bounds.outWidth, bounds.outHeight) / sample > 1800) sample *= 2
                BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
        } else {
            if (!hasAccess(c)) return null
            val info = runCatching { WallpaperManager.getInstance(c).wallpaperInfo }.getOrNull()
            if (info != null && !isSystemImageWrapper(info.packageName, info.serviceName)) return null
            readSystemWallpaper(c)
        }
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
        prefs(c).edit().putFloat("x_$id", x.coerceIn(0f, 1f)).putFloat("y_$id", y.coerceIn(0f, 1f)).remove("wx_$id").remove("wy_$id").apply()
        cache.evictAll()
    }

    /**
     * For a wallpaper bigger than the screen (scrolling or square): where the widget's region starts, as fractions of
     * the whole wallpaper picture. Chosen in the picker; wins over the screen-based place.
     */
    fun placeWall(c: Context, id: Int): Pair<Float, Float>? {
        val p = prefs(c)
        return if (p.contains("wx_$id")) p.getFloat("wx_$id", 0f) to p.getFloat("wy_$id", 0f) else null
    }

    fun setPlaceWall(c: Context, id: Int, x: Float, y: Float) {
        prefs(c).edit().putFloat("wx_$id", x.coerceIn(0f, 1f)).putFloat("wy_$id", y.coerceIn(0f, 1f)).apply()
        cache.evictAll()
    }

    /** True when the wallpaper picture extends past the screen once it covers it. */
    fun isWide(c: Context, w: Int, h: Int): Boolean {
        val dm = c.resources.displayMetrics
        val s = max(dm.widthPixels.toFloat() / w, dm.heightPixels.toFloat() / h)
        return w * s > dm.widthPixels * 1.08f || h * s > dm.heightPixels * 1.08f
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
        if (isGlass(theme)) Objects.hash(revision(c), useWallpaperBlur(c), hasAccess(c), hasCustomWallpaper(c), place(c, id), placeWall(c, id), sizeDp(c, id), night(c)) else 0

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
        val blurOn = useWallpaperBlur(c)
        val wp = if (blurOn) wallpaper(c) else null
        val at = place(c, id)
        val key = "v5|$id|$wDp|$hDp|$style|$night|$blurOn|${wp != null}|${revision(c)}|${at?.first}|${at?.second}|${placeWall(c, id)}"
        cache.get(key)?.let { return it to (wp != null) }
        val wPx = (wDp * density).toInt().coerceAtLeast(8)
        val hPx = (hDp * density).toInt().coerceAtLeast(8)
        val k = min(1f, sqrt(BUDGET_PX.toFloat() / (wPx * hPx)))
        val spec = WidgetGlassBitmapRenderer.Spec(wPx, hPx, k, density, night, style == GLASS_LIQUID)
        val out = runCatching {
            if (wp != null) {
                WidgetGlassBitmapRenderer.render(crop(c, wp, spec, at, id), spec)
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

    private fun crop(c: Context, wp: Bitmap, spec: WidgetGlassBitmapRenderer.Spec, at: Pair<Float, Float>?, id: Int): Bitmap {
        val dm = c.resources.displayMetrics
        val sW = dm.widthPixels.toFloat()
        val sH = dm.heightPixels.toFloat()
        val s = max(sW / wp.width, sH / wp.height)
        val offX = (wp.width * s - sW) / 2f
        val offY = (wp.height * s - sH) / 2f
        val wall = placeWall(c, id)
        if (wall != null) {
            val l = (wall.first * wp.width).toInt().coerceIn(0, wp.width - 2)
            val t = (wall.second * wp.height).toInt().coerceIn(0, wp.height - 2)
            val r2 = Rect(
                l,
                t,
                (l + spec.widthPx / s).toInt().coerceIn(l + 2, wp.width),
                (t + spec.heightPx / s).toInt().coerceIn(t + 2, wp.height),
            )
            val o = Bitmap.createBitmap(spec.outW, spec.outH, Bitmap.Config.ARGB_8888)
            Canvas(o).drawBitmap(wp, r2, Rect(0, 0, spec.outW, spec.outH), Paint(Paint.FILTER_BITMAP_FLAG))
            return o
        }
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
