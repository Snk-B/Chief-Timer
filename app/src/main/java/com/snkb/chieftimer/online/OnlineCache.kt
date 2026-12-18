package com.snkb.chieftimer.online

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal val ApiJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
}

@Serializable
data class CachedDoc(val json: String, val at: Long)

@Serializable
data class OnlineCache(
    val docs: Map<String, CachedDoc> = emptyMap(),
    val lastAttemptAt: Long = 0,
    val lastSuccessAt: Long = 0,
    val error: String? = null,
    val warNotified: List<String> = emptyList(),
) {
    fun doc(key: String): String? = docs[key]?.json

    val player: PlayerSummary?
        get() = doc(PLAYER)?.let { runCatching { ApiJson.decodeFromString(PlayerSummary.serializer(), it) }.getOrNull() }

    fun with(key: String, json: String, now: Long) = copy(docs = docs + (key to CachedDoc(json, now)))

    fun isStale(now: Long, maxAgeSec: Long = STALE_SEC): Boolean = now - lastAttemptAt > maxAgeSec

    companion object {
        const val PLAYER = "player"
        const val WAR = "war"
        const val LEAGUE_GROUP = "leaguegroup"
        const val RANKED_GROUP = "ranked_group"
        const val RANKED_LOG = "ranked_log"
        const val RANKED_TIES = "ranked_ties"
        const val WAR_PRIVATE = "war_private"
        const val CWL_INDEX = "cwl_index"
        const val CWL_WAR_PREFIX = "cwl:"
        fun cwlWar(warTag: String) = CWL_WAR_PREFIX + warTag
        const val CLAN = "clan"
        const val WAR_LOG = "war_log"
        const val WAR_LOG_PRIVATE = "war_log_private"
        const val RAID_SEASONS = "raid_seasons"
        const val GOLD_PASS = "gold_pass"
        const val STALE_SEC = 10 * 60L
    }
}

@Serializable
data class OnlineStore(val byTag: Map<String, OnlineCache> = emptyMap()) {
    fun of(tag: String?): OnlineCache = tag?.let(byTag::get) ?: OnlineCache()

    fun encode(): String = ApiJson.encodeToString(serializer(), this)

    companion object {
        fun decode(text: String?): OnlineStore =
            text?.let { runCatching { ApiJson.decodeFromString(serializer(), it) }.getOrNull() } ?: OnlineStore()
    }
}

@Serializable
data class PlayerSummary(
    val tag: String = "",
    val name: String = "",
    val townHallLevel: Int? = null,
    val clan: ClanRef? = null,
)

@Serializable
data class ClanRef(val tag: String = "", val name: String = "", @SerialName("clanLevel") val level: Int? = null)

object OnlineStatus {
    private val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    private val DAY_CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE HH:mm", Locale.ENGLISH)
    private val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

    fun text(cache: OnlineCache, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        if (cache.lastSuccessAt == 0L) return cache.error ?: "not loaded yet"
        val at = "updated " + at(cache.lastSuccessAt, now, zone)
        return cache.error?.let { "$at · $it" } ?: at
    }

    fun at(sec: Long, now: Long, zone: ZoneId): String {
        val t = Instant.ofEpochSecond(sec).atZone(zone)
        val days = ChronoUnit.DAYS.between(t.toLocalDate(), Instant.ofEpochSecond(now).atZone(zone).toLocalDate())
        return when {
            days <= 0 -> CLOCK
            days < 7 -> DAY_CLOCK
            else -> DATE
        }.format(t)
    }

    fun nextEdge(cache: OnlineCache, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        if (cache.lastSuccessAt == 0L) return null
        return Instant.ofEpochSecond(now).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toEpochSecond()
    }
}

/**
 * Keeps the user's optional API key in a dedicated secret SharedPreferences file and caches fetched
 * War / Ranked JSON documents separately so offline timers never depend on network state.
 */
object OnlinePrefsStore {
    private const val SECRET_PREFS = "online_secret"
    private const val DATA_PREFS = "online_data"
    private const val KEY_API = "coc_api_key"
    private const val KEY_STORE = "online_store_json"
    private const val KEY_WAR_REMINDER = "war_reminder"

    val version = mutableIntStateOf(0)

    @Volatile
    private var cachedStore: OnlineStore? = null

    @Volatile
    private var apiKeyLoaded: Boolean = false

    @Volatile
    private var cachedApiKey: String? = null

    private const val KEYSTORE_ALIAS = "chief_timer_api_key_v1"
    private const val ENC_PREFIX = "enc_v1:"
    private val CONTROL_CHARS = Regex("""[\r\n\u0000-\u001F\u007F]""")

    private fun secretPrefs(c: Context) = c.applicationContext.getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE)
    private fun dataPrefs(c: Context) = c.applicationContext.getSharedPreferences(DATA_PREFS, Context.MODE_PRIVATE)

    private fun getOrCreateKey(): javax.crypto.SecretKey? = runCatching {
        val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEYSTORE_ALIAS, null) as? javax.crypto.SecretKey) ?: run {
            val gen = javax.crypto.KeyGenerator.getInstance(android.security.keystore.KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val spec = android.security.keystore.KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or android.security.keystore.KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            gen.init(spec)
            gen.generateKey()
        }
    }.getOrNull()

    private fun encrypt(plain: String): String {
        val key = getOrCreateKey() ?: return plain
        return runCatching {
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + ct.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(ct, 0, combined, 1 + iv.size, ct.size)
            ENC_PREFIX + android.util.Base64.encodeToString(combined, android.util.Base64.NO_WRAP)
        }.getOrElse { plain }
    }

    private fun decrypt(stored: String): String? {
        if (!stored.startsWith(ENC_PREFIX)) return stored
        val key = getOrCreateKey() ?: return null
        return runCatching {
            val combined = android.util.Base64.decode(stored.removePrefix(ENC_PREFIX), android.util.Base64.NO_WRAP)
            if (combined.size < 2) return null
            val ivLen = combined[0].toInt() and 0xFF
            if (combined.size < 1 + ivLen + 16) return null
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val ct = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(javax.crypto.Cipher.DECRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrNull()
    }

    fun apiKey(c: Context): String? {
        if (!apiKeyLoaded) {
            val raw = secretPrefs(c).getString(KEY_API, null)
            val decoded = raw?.let(::decrypt)?.replace(CONTROL_CHARS, "")?.trim()?.takeIf { it.isNotEmpty() }
            if (raw != null && !raw.startsWith(ENC_PREFIX) && decoded != null) {
                val enc = encrypt(decoded)
                if (enc.startsWith(ENC_PREFIX)) {
                    secretPrefs(c).edit().putString(KEY_API, enc).apply()
                }
            }
            cachedApiKey = decoded
            apiKeyLoaded = true
        }
        return cachedApiKey
    }

    fun hasApiKey(c: Context): Boolean = apiKey(c) != null

    fun setApiKey(c: Context, key: String?) {
        val cleaned = key?.replace(CONTROL_CHARS, "")?.trim()?.takeIf { it.isNotEmpty() }
        val ed = secretPrefs(c).edit()
        if (cleaned == null) ed.remove(KEY_API) else ed.putString(KEY_API, encrypt(cleaned))
        ed.apply()
        cachedApiKey = cleaned
        apiKeyLoaded = true
        version.intValue++
    }

    fun load(c: Context): OnlineStore {
        cachedStore?.let { return it }
        return synchronized(this) {
            cachedStore ?: OnlineStore.decode(dataPrefs(c).getString(KEY_STORE, null)).also { cachedStore = it }
        }
    }

    @Synchronized
    fun update(c: Context, transform: (OnlineStore) -> OnlineStore): OnlineStore {
        val next = transform(load(c))
        cachedStore = next
        dataPrefs(c).edit().putString(KEY_STORE, next.encode()).apply()
        version.intValue++
        return next
    }

    fun warReminderEnabled(c: Context): Boolean = dataPrefs(c).getBoolean(KEY_WAR_REMINDER, true)

    fun setWarReminderEnabled(c: Context, on: Boolean) {
        dataPrefs(c).edit().putBoolean(KEY_WAR_REMINDER, on).apply()
        version.intValue++
    }
}
