package com.code7.fandeck.data.wikidata

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** The User-Agent every request to Wikimedia carries, the API's and the photos' (DATA_FORMAT.md section 8). */
fun fanDeckUserAgent(versionName: String): String =
    "FanDeck/$versionName (https://github.com/agent7jacob-7177/fandeck-android)"

/** The answer to a [WikimediaClient.getIfChanged]: the body and headers of a 200, or a 304 without a body. */
data class ConditionalResponse(
    /** Null for a 304: the copy the `ETag` named is still the one. */
    val body: String?,
    /** As the server sent it, weak ones too. */
    val etag: String?,
    val cacheControl: String?,
)

/**
 * HTTP GET wrapper for Wikimedia services (see docs/DATA_FORMAT.md section 8).
 *
 * The app's one client, so `stats.json` on the app's own website goes through it too.
 *
 * Every request carries the FanDeck User-Agent, at most [MAX_IN_FLIGHT] requests run at once,
 * and a 429 or 503 answer is retried once after the `Retry-After` wait.
 * [get] never throws except for cancellation; every other failure is a [Result.failure].
 *
 * @param engine Ktor HTTP engine (e.g. OkHttp for production, MockEngine for tests).
 * @param versionName Application version name, used in the User-Agent header.
 * @param io Coroutine dispatcher for IO-bound operations.
 * @param delayFn Suspended delay in milliseconds (injectable for testing).
 */
class WikimediaClient(
    engine: HttpClientEngine,
    private val versionName: String,
    private val io: CoroutineDispatcher,
    private val delayFn: suspend (Long) -> Unit = { delay(it) },
) {
    private companion object {
        const val MAX_IN_FLIGHT = 3
        const val STATUS_OK = 200
        const val STATUS_NOT_MODIFIED = 304
        const val STATUS_TOO_MANY_REQUESTS = 429
        const val STATUS_SERVICE_UNAVAILABLE = 503
        const val DEFAULT_RETRY_AFTER_SECONDS = 5L
        const val MAX_RETRY_AFTER_SECONDS = 30L
        const val MILLIS_PER_SECOND = 1000L
    }

    private val httpClient = HttpClient(engine) { expectSuccess = false }
    private val permits = Semaphore(MAX_IN_FLIGHT)

    /**
     * GET [url] with optional query [params].
     *
     * @return success with the body on HTTP 200; failure for any other outcome, including a
     *   second 429 or 503 after the single retry and any engine exception.
     */
    suspend fun get(
        url: String,
        params: Map<String, String> = emptyMap(),
    ): Result<String> =
        request {
            val response = fetchWithRetry(url, params)
            if (response.status.value == STATUS_OK) {
                Result.success(response.bodyAsText())
            } else {
                unexpectedStatus(response.status.value)
            }
        }

    /**
     * GET [url] with `If-None-Match: [etag]` (none when [etag] is null).
     *
     * @return success on HTTP 200 and 304; failure for any other outcome, as [get].
     */
    suspend fun getIfChanged(
        url: String,
        etag: String?,
    ): Result<ConditionalResponse> =
        request {
            val response = fetchWithRetry(url, emptyMap(), etag)
            val cacheControl = response.headers.getAll(HttpHeaders.CacheControl)?.joinToString(",")
            when (response.status.value) {
                STATUS_OK -> {
                    val received = response.headers[HttpHeaders.ETag]
                    Result.success(ConditionalResponse(response.bodyAsText(), received, cacheControl))
                }

                STATUS_NOT_MODIFIED -> {
                    Result.success(ConditionalResponse(null, etag, cacheControl))
                }

                else -> {
                    unexpectedStatus(response.status.value)
                }
            }
        }

    @Suppress("TooGenericExceptionCaught") // the engine may throw any type; the contract is "never throws"
    private suspend fun <T> request(block: suspend () -> Result<T>): Result<T> =
        try {
            permits.withPermit {
                withContext(io) { block() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    private suspend fun fetchWithRetry(
        url: String,
        params: Map<String, String>,
        etag: String? = null,
    ): HttpResponse {
        val first = execute(url, params, etag)
        return if (first.status.value == STATUS_TOO_MANY_REQUESTS || first.status.value == STATUS_SERVICE_UNAVAILABLE) {
            delayFn(retryAfterSeconds(first) * MILLIS_PER_SECOND)
            execute(url, params, etag)
        } else {
            first
        }
    }

    private suspend fun execute(
        url: String,
        params: Map<String, String>,
        etag: String?,
    ): HttpResponse =
        httpClient.get(url) {
            params.forEach { (key, value) -> parameter(key, value) }
            header(HttpHeaders.UserAgent, fanDeckUserAgent(versionName))
            etag?.let { header(HttpHeaders.IfNoneMatch, it) }
        }

    /** Reads `Retry-After` as seconds: 5 when absent or not a number, capped at 30 and never negative. */
    private fun retryAfterSeconds(response: HttpResponse): Long =
        (response.headers[HttpHeaders.RetryAfter]?.trim()?.toLongOrNull() ?: DEFAULT_RETRY_AFTER_SECONDS)
            .coerceIn(0L, MAX_RETRY_AFTER_SECONDS)

    private fun <T> unexpectedStatus(status: Int): Result<T> =
        Result.failure(IllegalStateException("Wikimedia request failed with HTTP $status"))

    /** Closes the underlying HTTP client. */
    fun close() {
        httpClient.close()
    }
}
