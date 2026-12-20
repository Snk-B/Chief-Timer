package com.snkb.chieftimer.update

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat
import com.snkb.chieftimer.R
import com.snkb.chieftimer.locale.LanguageManager
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * "What's new" after an update: fetches the GitHub release notes from `Snk-B/Chief-Timer` once per version code.
 * Release builds try `tags/v<version>` first, falling back to `latest`. Never shown on a fresh install.
 */
object WhatsNew {
    private const val API = "https://api.github.com/repos/Snk-B/Chief-Timer/releases"
    private const val PREFS = "whats_new"
    private const val MAX_BYTES = 200_000

    data class Notes(val tag: String, val version: String, val date: String, val body: String)

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun code(c: Context): Long = runCatching {
        val info = c.packageManager.getPackageInfo(c.packageName, 0)
        PackageInfoCompat.getLongVersionCode(info)
    }.getOrDefault(0L)

    /** True once after an update; never on a fresh install. */
    fun due(c: Context): Boolean {
        val now = code(c)
        val seen = prefs(c).getLong("seen_code_long", -1L)
        if (seen >= 0L) return now > seen
        val info = runCatching { c.packageManager.getPackageInfo(c.packageName, 0) }.getOrNull() ?: return false
        if (info.lastUpdateTime - info.firstInstallTime < 5_000L) {
            markSeen(c)
            return false
        }
        return true
    }

    fun markSeen(c: Context) {
        prefs(c).edit().putLong("seen_code_long", code(c)).apply()
    }

    private val DETAILS_LANG_REGEX = Regex(
        """<details>.*?</details>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    private fun normalizeLang(tag: String): String =
        tag.lowercase(Locale.ROOT).substringBefore('-').substringBefore('_')

    private fun extractLangSection(body: String, lang: String): String? {
        val pattern = Regex(
            """<!--\s*lang:${Regex.escape(lang)}\s*-->(.*?)<!--\s*/lang:${Regex.escape(lang)}\s*-->""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        return pattern.find(body)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    /** Picks the matching `<!-- lang:xx -->` block from GitHub release notes, stripping `<details>` wrappers cleanly. */
    fun localizeBody(body: String, langTag: String): String {
        val lang = normalizeLang(langTag)
        extractLangSection(body, lang)?.let { return it }
        extractLangSection(body, "en")?.let { return it }
        if (body.contains("<!-- lang:", ignoreCase = true)) {
            return DETAILS_LANG_REGEX.replace(body) { m ->
                if (m.value.contains("<!-- lang:", ignoreCase = true)) "" else m.value
            }.trim()
        }
        return body.trim()
    }

    /** The notes localized to the active app language, falling back to bundled release notes when offline or untranslated. */
    suspend fun fetch(c: Context): Notes? = withContext(Dispatchers.IO) {
        val installed = runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull().orEmpty()
        val lang = normalizeLang(LanguageManager.targetLocale(c).language)
        val lctx = LanguageManager.wrap(c)
        val localBody = runCatching { lctx.getString(R.string.whats_new_local_body).trim() }.getOrDefault("")
        val paths = if (installed.isBlank()) listOf("latest") else listOf("tags/v$installed", "latest")
        for (path in paths) {
            val notes = runCatching { parse(get("$API/$path")) }.getOrNull()
            if (notes != null) {
                val hasExactLang = extractLangSection(notes.body, lang) != null
                val chosenBody = when {
                    hasExactLang -> extractLangSection(notes.body, lang)!!
                    lang != "en" && notes.version == installed && localBody.isNotBlank() -> localBody
                    else -> localizeBody(notes.body, lang)
                }
                return@withContext notes.copy(body = chosenBody)
            }
        }
        if (localBody.isNotBlank()) Notes(tag = "v$installed", version = installed, date = "", body = localBody) else null
    }

    internal fun parse(json: String): Notes? {
        val root = Json.parseToJsonElement(json).jsonObject
        if ((root["draft"] as? JsonPrimitive)?.contentOrNull == "true") return null
        val tag = root["tag_name"]?.jsonPrimitive?.contentOrNull ?: return null
        return Notes(
            tag = tag,
            version = tag.removePrefix("v").removePrefix("CT"),
            date = root["published_at"]?.jsonPrimitive?.contentOrNull.orEmpty().take(10),
            body = root["body"]?.jsonPrimitive?.contentOrNull.orEmpty().trim(),
        )
    }

    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "ChiefTimer-whats-new")
            if (conn.responseCode != 200) throw IOException("GitHub answered ${conn.responseCode}")
            if (conn.contentLengthLong > MAX_BYTES) throw IOException("The release is too large")
            val bytes = conn.inputStream.use { it.readBounded(MAX_BYTES) }
                ?: throw IOException("The release is too large")
            return bytes.toString(Charsets.UTF_8)
        } finally {
            conn.disconnect()
        }
    }

    private fun InputStream.readBounded(maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val n = read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
