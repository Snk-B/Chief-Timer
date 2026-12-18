package com.snkb.chieftimer.online

import com.snkb.chieftimer.update.readBounded

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Downloads and caches Ranked league tier icons from Supercell's official asset host
 * (`api-assets.clashofclans.com`) inside `files/tier_icons/<id>.png`, backed by an in-memory [LruCache].
 */
object TierIcons {
    private const val DIR = "tier_icons"
    private const val HOST = "api-assets.clashofclans.com"
    private const val MAX_BYTES = 512 * 1024
    private val cache = LruCache<Int, Bitmap>(16)

    fun file(context: Context, tierId: Int): File = File(File(context.filesDir, DIR), "$tierId.png")

    fun cachedBitmap(tierId: Int): Bitmap? = if (tierId > 0) cache.get(tierId) else null

    fun trim() {
        cache.evictAll()
    }

    fun bitmap(context: Context, tierId: Int): Bitmap? {
        if (tierId <= 0) return null
        cache.get(tierId)?.let { return it }
        val decoded = file(context, tierId).takeIf { it.isFile }?.let {
            runCatching { BitmapFactory.decodeFile(it.path) }.getOrNull()
        }
        if (decoded != null) cache.put(tierId, decoded)
        return decoded
    }

    suspend fun ensure(context: Context, tierId: Int, url: String?): Boolean = withContext(Dispatchers.IO) {
        val target = file(context, tierId)
        if (target.isFile) return@withContext true
        if (tierId <= 0 || url == null || !url.startsWith("https://$HOST/")) return@withContext false
        runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = 15_000
            }
            try {
                if (conn.responseCode != 200 || conn.contentLengthLong > MAX_BYTES) return@runCatching false
                val bytes = conn.inputStream.use { it.readBounded(MAX_BYTES) } ?: return@runCatching false
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching false
                target.parentFile?.mkdirs()
                val tmp = File(target.path + ".tmp")
                tmp.writeBytes(bytes)
                tmp.renameTo(target).also { ok -> if (ok) cache.put(tierId, bmp) }
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }
}
