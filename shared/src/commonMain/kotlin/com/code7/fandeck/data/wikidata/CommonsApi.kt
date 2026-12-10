package com.code7.fandeck.data.wikidata

import com.code7.fandeck.data.model.Photo
import io.ktor.client.request.get
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Wikimedia Commons imageinfo API wrapper (see docs/DATA_FORMAT.md section 7).
 *
 * All HTTP goes through [WikimediaClient]. Never throws except for [CancellationException].
 */
class CommonsApi(
    private val client: WikimediaClient,
    private val json: Json,
) {
    companion object {
        private const val COMMONS_API = "https://commons.wikimedia.org/w/api.php"
    }

    /**
     * Fetch metadata for [fileName] and map it to [Photo], or null.
     *
     * A blank file name, a failed request, a missing page or imageinfo, or a body that is not
     * a JSON object returns null.
     */
    suspend fun photo(fileName: String): Photo? {
        fileName.takeIf { it.isNotBlank() } ?: return null
        val params =
            mapOf(
                "action" to "query",
                "titles" to "File:$fileName",
                "prop" to "imageinfo",
                "iiprop" to "url|extmetadata",
                "iiurlwidth" to "640",
                "iiextmetadatafilter" to "Artist|LicenseShortName|LicenseUrl",
                "format" to "json",
            )
        val result = client.get(COMMONS_API, params)
        return result
            .getOrNull()
            ?.let { parseObject(it) }
            ?.let { it["query"] as? JsonObject }
            ?.let { it["pages"] as? JsonObject }
            ?.run {
                val pageId = keys.firstOrNull() ?: return@run null
                this[pageId] as? JsonObject
            }?.let { it["imageinfo"] as? JsonArray }
            ?.let { it.firstOrNull() as? JsonObject }
            ?.let { AthleteMapper.photoFromImageInfo(it) }
    }

    private fun parseObject(body: String): JsonObject? =
        try {
            json.parseToJsonElement(body) as? JsonObject
        } catch (_: SerializationException) {
            null
        }
}
