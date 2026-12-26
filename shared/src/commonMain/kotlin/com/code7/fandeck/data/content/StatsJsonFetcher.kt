package com.code7.fandeck.data.content

import com.code7.fandeck.data.currentTimeMillis
import com.code7.fandeck.data.model.StatsJson
import com.code7.fandeck.data.model.StatsJsonParser
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/**
 * Result of a stats.json fetch.
 */
sealed interface StatsFetchResult {
    /** A new file was downloaded. */
    data class Downloaded(
        val file: StatsJson,
        val etag: String,
        /** Time until the next check (2–24 hours; 2h when max-age is missing). */
        val nextCheckInMs: Long,
    ) : StatsFetchResult

    /** Nothing changed; the stored file is still valid. */
    data class NotModified(val etag: String) : StatsFetchResult

    /** The fetch failed; the stored file is untouched. */
    data class Failed(val reason: String) : StatsFetchResult
}

/**
 * Fetch stats.json from the remote server with If-None-Match.
 *
 * Uses the app's own HTTP client and base-address pattern (see ContentUpdater).
 * max-age is returned as the time until the next check, kept between 2 and 24 hours,
 * 2 hours when missing.
 */
class StatsJsonFetcher(
    private val httpClient: HttpClient,
    private val baseUrl: String = ContentUpdater.DEFAULT_BASE_URL,
    private val nowMs: () -> Long = { currentTimeMillis() },
) {
    companion object {
        private const val MIN_CHECK_MS = 2 * 3600 * 1000L
        private const val MAX_CHECK_MS = 24 * 3600 * 1000L
        private const val STATS_PATH = "/fandeck/stats.json"
    }

    /**
     * Fetch stats.json.
     *
     * @param storedEtag the last ETag received, or null on first fetch.
     * @return Downloaded, NotModified, or Failed.
     */
    suspend fun fetch(storedEtag: String? = null): StatsFetchResult = withContext(Dispatchers.Main) {
        val url = "$baseUrl${STATS_PATH}"

        try {
            val response = httpClient.get(url) {
                if (storedEtag != null) {
                    header(HttpHeaders.IfNoneMatch, storedEtag)
                }
            }
            val responseEtag = response.headers[HttpHeaders.ETag] ?: ""

            when (response.status) {
                HttpStatusCode.NotModified -> {
                    StatsFetchResult.NotModified(responseEtag)
                }

                HttpStatusCode.OK -> {
                    val body = response.bodyAsText()
                    val maxAge = parseMaxAge(response)
                    val nextCheckInMs = clampMaxAge(maxAge)

                    val file = try {
                        StatsJsonParser.parse(body)
                    } catch (_: IllegalArgumentException) {
                        return@withContext StatsFetchResult.Failed("parse error")
                    }

                    StatsFetchResult.Downloaded(file, responseEtag, nextCheckInMs)
                }

                else -> {
                    StatsFetchResult.Failed("status ${response.status}")
                }
            }
        } catch (e: Exception) {
            StatsFetchResult.Failed(e.message ?: "network error")
        }
    }

    /**
     * Parse the Cache-Control header for max-age.
     */
    private fun parseMaxAge(response: io.ktor.client.statement.HttpResponse): Long? {
        val cacheControl = response.headers[HttpHeaders.CacheControl] ?: return null
        val parts = cacheControl.split(",")
        for (part in parts) {
            val trimmed = part.trim()
            if (trimmed.startsWith("max-age=")) {
                val value = trimmed.substring("max-age=".length).trim()
                return value.toLongOrNull()?.let { it * 1000L }
            }
        }
        return null
    }

    /**
     * Clamp max-age to [MIN_CHECK_MS, MAX_CHECK_MS].
     */
    private fun clampMaxAge(maxAgeMs: Long?): Long =
        when (maxAgeMs) {
            null -> MIN_CHECK_MS
            else -> max(MIN_CHECK_MS, min(MAX_CHECK_MS, maxAgeMs))
        }
}
