package com.code7.fandeck.data.wikidata

import com.code7.fandeck.data.model.Text
import io.ktor.client.request.get
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * English Wikipedia REST API wrapper (see docs/DATA_FORMAT.md section 7).
 *
 * All HTTP goes through [WikimediaClient]. Never throws except for [CancellationException].
 */
@Suppress("SwallowedException", "TooGenericExceptionCaught")
class WikipediaApi(
    private val client: WikimediaClient,
    private val json: Json,
) {
    companion object {
        private const val WIKIPEDIA_REST_BASE = "https://en.wikipedia.org/api/rest_v1/page/summary/"
    }

    /**
     * Fetch the REST summary for [title] and map it to [Text], or null.
     *
     * A blank title, a failed request, or a body that is not a JSON object returns null.
     */
    suspend fun summary(title: String): Text? {
        title.takeIf { it.isNotBlank() } ?: return null
        val encoded = title.replace(' ', '_').encodeURLParameter(true)
        val result = client.get(WIKIPEDIA_REST_BASE + encoded)
        return result.getOrNull()?.let { body ->
            val obj =
                try {
                    json.parseToJsonElement(body).jsonObject
                } catch (e: Exception) {
                    null
                }
            AthleteMapper.introFromSummary(obj)
        }
    }
}
