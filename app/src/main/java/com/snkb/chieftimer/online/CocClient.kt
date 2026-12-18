package com.snkb.chieftimer.online

import com.snkb.chieftimer.update.readBounded

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Official Clash of Clans API via the RoyaleAPI proxy (`45.79.218.79`).
 * Only GET requests; the API key travels in `Authorization: Bearer` and is never logged or put in errors.
 */
interface CocApi {
    suspend fun get(path: String): ApiResponse
}

sealed interface ApiResponse {
    data class Ok(val json: String) : ApiResponse
    data class Error(val reason: ApiError, val httpCode: Int? = null) : ApiResponse
}

enum class ApiError(val short: String) {
    NO_KEY("no API key"),
    KEY_REJECTED("API key rejected"),
    NOT_FOUND("not found"),
    PRIVATE("war log is private"),
    RATE_LIMITED("rate limited"),
    MAINTENANCE("maintenance"),
    SERVER("server error"),
    OFFLINE("no internet"),
    BAD_DATA("bad response"),
}

class CocClient(
    private val key: () -> String?,
    private val baseUrl: String = BASE_URL,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) : CocApi {

    override suspend fun get(path: String): ApiResponse {
        val k = key()?.trim()?.takeIf { it.isNotEmpty() } ?: return ApiResponse.Error(ApiError.NO_KEY)
        var attempt = 0
        while (true) {
            val result = once(path, k)
            val retryable = result is Attempt.Retry && attempt < MAX_RETRIES
            if (!retryable) return result.response
            pause(((result as Attempt.Retry).retryAfterMs ?: (1_000L shl attempt)).coerceAtMost(30_000L))
            attempt++
        }
    }

    private sealed interface Attempt {
        val response: ApiResponse
        data class Done(override val response: ApiResponse) : Attempt
        data class Retry(override val response: ApiResponse, val retryAfterMs: Long?) : Attempt
    }

    private suspend fun once(path: String, key: String): Attempt = withContext(Dispatchers.IO) {
        val url = URL(baseUrl.trimEnd('/') + path)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
        }
        try {
            conn.setRequestProperty("Authorization", "Bearer $key")
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { it.readBounded(8 * 1024 * 1024) }?.toString(Charsets.UTF_8).orEmpty()
            val retryAfter = conn.getHeaderField("Retry-After")?.toLongOrNull()?.times(1000L)
            when {
                code in 200..299 -> Attempt.Done(ApiResponse.Ok(body))
                code == 403 && body.contains("accessDenied.invalidIp") -> Attempt.Done(ApiResponse.Error(ApiError.KEY_REJECTED, 403))
                code == 403 && body.contains("privateWarLog") -> Attempt.Done(ApiResponse.Error(ApiError.PRIVATE, 403))
                code == 401 || code == 403 -> Attempt.Done(ApiResponse.Error(ApiError.KEY_REJECTED, code))
                code == 404 -> Attempt.Done(ApiResponse.Error(ApiError.NOT_FOUND, 404))
                code == 429 -> Attempt.Retry(ApiResponse.Error(ApiError.RATE_LIMITED, 429), retryAfter)
                code == 503 -> Attempt.Retry(ApiResponse.Error(ApiError.MAINTENANCE, 503), retryAfter)
                code >= 500 -> Attempt.Retry(ApiResponse.Error(ApiError.SERVER, code), retryAfter)
                else -> Attempt.Done(ApiResponse.Error(ApiError.SERVER, code))
            }
        } catch (_: IllegalArgumentException) {
            Attempt.Done(ApiResponse.Error(ApiError.KEY_REJECTED, 400))
        } catch (_: IOException) {
            Attempt.Retry(ApiResponse.Error(ApiError.OFFLINE), null)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val BASE_URL = "https://cocproxy.royaleapi.dev/v1"
        const val PROXY_IP = "45.79.218.79"
        const val MAX_RETRIES = 3

        fun normalizeTag(tag: String): String = "#" + tag.trim().trimStart('#').uppercase().replace('O', '0')

        fun encodeTag(tag: String): String = URLEncoder.encode(normalizeTag(tag), "UTF-8")
    }
}

object CocPaths {
    fun player(tag: String) = "/players/${CocClient.encodeTag(tag)}"
    fun currentWar(clanTag: String) = "/clans/${CocClient.encodeTag(clanTag)}/currentwar"
    fun leagueGroup(clanTag: String) = "/clans/${CocClient.encodeTag(clanTag)}/currentwar/leaguegroup"
    fun cwlWar(warTag: String) = "/clanwarleagues/wars/${CocClient.encodeTag(warTag)}"
    fun rankedGroup(groupTag: String, seasonId: Long, playerTag: String) =
        "/leaguegroup/${CocClient.encodeTag(groupTag)}/$seasonId?playerTag=${CocClient.encodeTag(playerTag)}"
    fun clan(clanTag: String) = "/clans/${CocClient.encodeTag(clanTag)}"
    fun warLog(clanTag: String) = "/clans/${CocClient.encodeTag(clanTag)}/warlog?limit=10"
    fun raidSeasons(clanTag: String) = "/clans/${CocClient.encodeTag(clanTag)}/capitalraidseasons?limit=2"
    fun goldPass() = "/goldpass/seasons/current"
}
