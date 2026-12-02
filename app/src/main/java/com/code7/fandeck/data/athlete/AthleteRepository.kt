package com.code7.fandeck.data.athlete

import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.user.AthleteCacheDao
import com.code7.fandeck.data.user.CachedAthlete
import com.code7.fandeck.data.wikidata.AthleteMapper
import com.code7.fandeck.data.wikidata.CommonsApi
import com.code7.fandeck.data.wikidata.SearchHit
import com.code7.fandeck.data.wikidata.WikidataApi
import com.code7.fandeck.data.wikidata.WikipediaApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Wikidata has no item with this [id]. */
class AthleteNotFound(
    val id: String,
) : Exception("No athlete found for $id")

/**
 * Finds athletes: bundled featured pack first, then the local cache, then Wikidata, Wikipedia and Commons.
 * Nothing here throws except [CancellationException].
 */
@Suppress("LongParameterList")
class AthleteRepository(
    private val content: ContentRepository,
    private val wikidata: WikidataApi,
    private val wikipedia: WikipediaApi,
    private val commons: CommonsApi,
    private val cache: AthleteCacheDao,
    private val json: Json,
    private val now: () -> Long,
    private val io: CoroutineDispatcher,
) {
    private companion object {
        const val FRESH_MS = 7L * 24 * 60 * 60 * 1000
    }

    suspend fun athlete(id: String): Result<Athlete> =
        withContext(io) {
            content.featured(id)?.let { return@withContext Result.success(it) }
            val cached = attempt { cache.get(id) }.getOrNull()
            val cachedAthlete = cached?.let { decode(it) }
            if (cached != null && cachedAthlete != null && now() - cached.fetchedAt < FRESH_MS) {
                return@withContext Result.success(cachedAthlete)
            }
            val live = attempt { fetchLive(id) }
            live.onSuccess { athlete ->
                attempt { cache.put(CachedAthlete(id, json.encodeToString(Athlete.serializer(), athlete), now())) }
            }
            if (live.isSuccess) return@withContext live
            if (cachedAthlete != null) Result.success(cachedAthlete) else live
        }

    suspend fun search(term: String): Result<List<SearchHit>> =
        withContext(io) {
            val trimmed = term.trim()
            if (trimmed.isEmpty()) return@withContext Result.success(emptyList())
            val featured =
                content.packs.value.values
                    .flatMap { it.athletes }
                    .filter { it.name.contains(trimmed, ignoreCase = true) }
                    .map { SearchHit(it.id, it.name, it.description) }
            val live = attempt { wikidata.search(trimmed).getOrThrow() }
            live.fold(
                onSuccess = { hits ->
                    val known = featured.map { it.id }.toSet()
                    Result.success(featured + hits.filter { it.id !in known })
                },
                onFailure = { if (featured.isNotEmpty()) Result.success(featured) else Result.failure(it) },
            )
        }

    private suspend fun fetchLive(id: String): Athlete {
        val entity = wikidata.entities(listOf(id)).getOrThrow()[id] ?: throw AthleteNotFound(id)
        val referenced = AthleteMapper.referencedIds(entity)
        val labels = if (referenced.isEmpty()) emptyMap() else wikidata.labels(referenced).getOrThrow()
        val intro = AthleteMapper.wikipediaTitle(entity)?.let { attempt { wikipedia.summary(it) }.getOrNull() }
        val photo = AthleteMapper.photoFileName(entity)?.let { attempt { commons.photo(it) }.getOrNull() }
        return AthleteMapper.map(
            entity,
            labels,
            content.index.value
                ?.sports
                .orEmpty(),
            intro,
            photo,
        )
    }

    private fun decode(entry: CachedAthlete): Athlete? =
        attempt {
            json.decodeFromString(Athlete.serializer(), entry.json)
        }.getOrNull()

    @Suppress("TooGenericExceptionCaught")
    private inline fun <T> attempt(block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
}
