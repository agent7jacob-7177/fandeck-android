package com.code7.fandeck.data.stats

import com.code7.fandeck.data.model.StatsJson
import com.code7.fandeck.data.stats.StatsJsonFetcher.Result
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.Json

/**
 * Fetches `stats.json` from the app's website with ETag support.
 * The live address may not answer yet: callers must handle errors gracefully.
 */
object StatsJsonFetcher {
    /** Where the file lives on the app's website (the host of the privacy policy). */
    val url = "https://agent7jacob.com/fandeck/stats.json"

    sealed interface Result {
        /** Successfully parsed the file; the ETag to send next time. */
        data class Success(val data: StatsJson, val etag: String) : Result

        /** Server returned 304: nothing changed; keep the old data and the ETag. */
        data class NotModified(val etag: String) : Result

        /** The server refused, timed out, or returned an unexpected status. */
        data class Failed(val status: Int?) : Result
    }

    /**
     * Fetch the file. [existingEtag] is the last ETag received (may be null on first read).
     * Returns a [Result] describing what happened.
     */
    suspend fun fetch(
        client: HttpClient,
        existingEtag: String?,
        json: Json,
    ): Result {
        try {
            val response = if (existingEtag != null) {
                client.get(url) {
                    header("If-None-Match", existingEtag)
                }
            } else {
                client.get(url)
            }
            return when (response.status) {
                HttpStatusCode.NotModified -> {
                    val etag = response.headers["ETag"] ?: existingEtag ?: ""
                    Result.NotModified(etag)
                }
                HttpStatusCode.OK -> {
                    val etag = response.headers["ETag"] ?: ""
                    val body = response.body<String>()
                    val data = try {
                        json.decodeFromString(StatsJson.serializer(), body)
                    } catch (_: Exception) {
                        return Result.Failed(null)
                    }
                    Result.Success(data, etag)
                }
                else -> Result.Failed(response.status.value)
            }
        } catch (_: Exception) {
            return Result.Failed(null)
        }
    }
}
