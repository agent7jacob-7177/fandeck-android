package com.code7.fandeck.data.wikidata

import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.domain.table.CardKey
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * A single hit from a Wikidata search.
 */
data class SearchHit(
    val id: String,
    val label: String,
    val description: String?,
    /** The sport id: of a pack athlete always, of a live hit when Wikidata's sport maps to a known one, else null. */
    val sport: String? = null,
    /** True for a pack athlete's hit; a live hit is not. */
    val pack: Boolean = false,
) {
    /** The card this hit stands for: a `CardKey` for a pack athlete, the bare QID for a live hit. */
    val key: String get() = if (pack && sport != null) CardKey.of(sport, id) else id
}

/**
 * API client for Wikidata operations (see docs/DATA_FORMAT.md section 8).
 *
 * Every request sends the FanDeck User-Agent and never throws except for
 * [CancellationException], which is rethrown.
 * Failed requests and non-JSON responses return [Result.failure].
 */
class WikidataApi(
    private val client: WikimediaClient,
    private val json: Json,
) {
    companion object {
        private const val BASE_URL = "https://www.wikidata.org/w/api.php"
        private const val MAX_CHUNK_SIZE = 50
        private const val ENTITY_PROPS_SEARCH = "labels|descriptions|claims"
        private const val ENTITY_PROPS_LABELS = "labels"
        private const val ENTITY_PROPS_DEFAULT = "labels|descriptions|claims|sitelinks"
        private const val ENTITY_LANGUAGES = "en|mul"
    }

    /**
     * Search Wikidata for athletes matching [term].
     *
     * A blank term returns success with an empty list without any request.
     * Otherwise performs a two-step lookup:
     * 1. Search with `haswbstatement:P31=Q5 haswbstatement:P641` filters.
     * 2. Fetch labels, descriptions and `P641` claims for the found IDs in one request, mapping
     *    sport ids through [sports].
     *
     * @param term Search term (blank term returns empty list).
     * @param limit Maximum number of results (default 20).
     * @param sports Sport configs from the content index used to map Wikidata `P641` items.
     * @return Success with the list of hits in step-A order, or failure.
     */
    suspend fun search(
        term: String,
        limit: Int = 20,
        sports: List<SportConfig> = emptyList(),
    ): Result<List<SearchHit>> =
        runCatching {
            if (term.isBlank()) return Result.success(emptyList())

            val searchIds = fetchSearchIds(term, limit)
            if (searchIds.isEmpty()) return Result.success(emptyList())

            val entities = fetchEntities(searchIds, ENTITY_PROPS_SEARCH)
            buildHits(searchIds, entities, sports)
        }.getOrElse {
            if (it is CancellationException) throw it
            Result.failure(it)
        }

    /**
     * Fetch Wikidata entities for the given [ids].
     *
     * IDs are batched in chunks of at most [MAX_CHUNK_SIZE]. Each chunk is a separate GET request.
     * Entries with a `missing` key are left out.
     *
     * @param ids List of entity IDs (e.g., "Q615").
     * @param props Properties to fetch (default "labels|descriptions|claims|sitelinks").
     * @return Map of id to JsonObject, or failure.
     */
    suspend fun entities(
        ids: List<String>,
        props: String = ENTITY_PROPS_DEFAULT,
    ): Result<Map<String, JsonObject>> =
        runCatching {
            if (ids.isEmpty()) return Result.success(emptyMap())

            val distinctIds = ids.distinct()
            val chunks = distinctIds.chunked(MAX_CHUNK_SIZE)
            val result = mutableMapOf<String, JsonObject>()

            for (chunk in chunks) {
                val params =
                    mapOf(
                        "action" to "wbgetentities",
                        "ids" to chunk.joinToString("|"),
                        "props" to props,
                        "languages" to ENTITY_LANGUAGES,
                        "sitefilter" to "enwiki",
                        "format" to "json",
                    )

                val entityResult = client.get(BASE_URL, params)
                val entities =
                    entityResult
                        .mapCatching { body ->
                            val root = json.parseToJsonElement(body).jsonObject
                            (root["entities"]?.jsonObject ?: emptyMap())
                                .mapValues { it.value as JsonObject }
                        }.getOrNull()
                        ?: return Result.failure(
                            entityResult.exceptionOrNull() ?: IllegalStateException("Entities failed"),
                        )

                for ((id, entity) in entities.entries) {
                    if (entity is JsonObject && entity["missing"] != null) continue
                    result[id] = entity
                }
            }

            Result.success(result)
        }.getOrElse {
            if (it is CancellationException) throw it
            Result.failure(it)
        }

    /**
     * Fetch English (or multilingual `mul`) labels for the given [ids].
     *
     * Calls [entities] with props = "labels" and maps each id to its `"en"` or `"mul"` label.
     * IDs without either label are left out.
     *
     * @param ids List of entity IDs.
     * @return Map of id to label string, or failure.
     */
    suspend fun labels(ids: List<String>): Result<Map<String, String>> =
        runCatching {
            val entitiesResult = entities(ids, props = ENTITY_PROPS_LABELS)
            entitiesResult.mapCatching { entities ->
                val labelMap = mutableMapOf<String, String>()
                for ((id, entity) in entities) {
                    val label = AthleteMapper.pickLabel(entity)
                    if (label != null) {
                        labelMap[id] = label
                    }
                }
                labelMap
            }
        }.getOrElse {
            if (it is CancellationException) throw it
            Result.failure(it)
        }

    // ── internal helpers ──

    private suspend fun fetchSearchIds(
        term: String,
        limit: Int,
    ): List<String> {
        val searchParams =
            mapOf(
                "action" to "query",
                "list" to "search",
                "format" to "json",
                "srlimit" to limit.toString(),
                "srsearch" to "$term haswbstatement:P31=Q5 haswbstatement:P641",
            )

        val searchResult = client.get(BASE_URL, searchParams)
        return searchResult
            .mapCatching { body ->
                val root = json.parseToJsonElement(body).jsonObject
                val query = root["query"]?.jsonObject ?: return@mapCatching emptyList<String>()
                val searchArray = query["search"] as? JsonArray ?: return@mapCatching emptyList<String>()
                searchArray.mapNotNull {
                    (it as JsonObject)["title"]?.jsonPrimitive?.contentOrNull
                }
            }.getOrNull() ?: throw searchResult.exceptionOrNull() ?: IllegalStateException("Search failed")
    }

    private suspend fun fetchEntities(
        ids: List<String>,
        props: String,
    ): Map<String, JsonObject> {
        val entityParams =
            mapOf(
                "action" to "wbgetentities",
                "ids" to ids.joinToString("|"),
                "props" to props,
                "languages" to ENTITY_LANGUAGES,
                "format" to "json",
            )

        val entityResult = client.get(BASE_URL, entityParams)
        return entityResult
            .mapCatching { body ->
                val root = json.parseToJsonElement(body).jsonObject
                (root["entities"]?.jsonObject ?: emptyMap())
                    .mapValues { it.value as JsonObject }
            }.getOrNull() ?: throw entityResult.exceptionOrNull() ?: IllegalStateException("Entities failed")
    }

    private fun buildHits(
        searchIds: List<String>,
        entities: Map<String, JsonObject>,
        sports: List<SportConfig>,
    ): Result<List<SearchHit>> {
        val hits = mutableListOf<SearchHit>()
        for (id in searchIds) {
            val hit = buildSingleHit(id, entities, sports)
            if (hit != null) hits.add(hit)
        }
        return Result.success(hits)
    }

    private fun buildSingleHit(
        id: String,
        entities: Map<String, JsonObject>,
        sports: List<SportConfig>,
    ): SearchHit? {
        val entity = entities[id]
        val label = AthleteMapper.pickLabel(entity) ?: return null
        val descObj =
            entity
                ?.get("descriptions")
                ?.jsonObject
                ?.get("en")
                ?.jsonObject
        val description = descObj?.get("value")?.jsonPrimitive?.contentOrNull
        val sport = entity?.let { AthleteMapper.sportFor(it, sports)?.id }
        return SearchHit(id, label, description, sport)
    }
}
