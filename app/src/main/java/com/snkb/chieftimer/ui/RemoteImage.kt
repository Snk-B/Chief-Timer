package com.snkb.chieftimer.ui

import com.snkb.chieftimer.update.readBounded

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Downloads and caches official Clash of Clans badges/icons from allowlisted hosts
 * (`api-assets.clashofclans.com` and `assets.clashk.ing`) in `cacheDir/online_img` + an in-memory [LruCache].
 */
internal object RemoteImage {
    private const val MAX_BYTES = 300_000
    private val HOSTS = setOf("api-assets.clashofclans.com", "assets.clashk.ing")
    private val mem = LruCache<String, Bitmap>(32)

    private fun file(c: Context, url: String) =
        File(File(c.applicationContext.cacheDir, "online_img").apply { mkdirs() }, "${url.hashCode().toUInt()}.png")

    fun cached(url: String?): Bitmap? = url?.takeIf { it.isNotBlank() }?.let { mem.get(it) }

    fun trim() {
        mem.evictAll()
    }

    suspend fun load(c: Context, url: String?): Bitmap? {
        if (url.isNullOrBlank()) return null
        mem.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            val f = file(c, url)
            val fromDisk = runCatching { if (f.exists()) BitmapFactory.decodeFile(f.path) else null }.getOrNull()
            if (fromDisk != null) {
                mem.put(url, fromDisk)
                return@withContext fromDisk
            }
            runCatching {
                val u = URL(url)
                if (u.protocol != "https" || u.host !in HOSTS) return@runCatching null
                val conn = u.openConnection() as HttpURLConnection
                try {
                    conn.instanceFollowRedirects = false
                    conn.connectTimeout = 10_000
                    conn.readTimeout = 15_000
                    if (conn.responseCode != 200 || conn.contentLengthLong > MAX_BYTES) return@runCatching null
                    val bytes = conn.inputStream.use { it.readBounded(MAX_BYTES) } ?: return@runCatching null
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching null
                    val tmp = File(f.path + ".tmp")
                    tmp.writeBytes(bytes)
                    tmp.renameTo(f)
                    mem.put(url, bmp)
                    bmp
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }
    }
}

/** Loads the first non-null [ImageBitmap] from [urls], starting from memory cache to avoid flicker. */
@Composable
internal fun rememberRemoteImage(vararg urls: String?): ImageBitmap? {
    val context = LocalContext.current
    val key = urls.toList()
    val initial = androidx.compose.runtime.remember(key) {
        key.firstNotNullOfOrNull { RemoteImage.cached(it) }?.asImageBitmap()
    }
    val image by produceState(initialValue = initial, key1 = key) {
        if (value != null) return@produceState
        for (u in key) {
            val bmp = RemoteImage.load(context, u)
            if (bmp != null) {
                value = bmp.asImageBitmap()
                break
            }
        }
    }
    return image
}
