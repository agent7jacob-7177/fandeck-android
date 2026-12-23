package com.code7.fandeck.data.athlete

import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.content.athletes
import com.code7.fandeck.data.content.packAthlete
import com.code7.fandeck.data.decomposeCanonical
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.user.AthleteCacheDao
import com.code7.fandeck.data.user.CachedAthlete
import com.code7.fandeck.data.wikidata.AthleteMapper
import com.code7.fandeck.data.wikidata.CommonsApi
import com.code7.fandeck.data.wikidata.SearchHit
import com.code7.fandeck.data.wikidata.WikidataApi
import com.code7.fandeck.data.wikidata.WikipediaApi
import com.code7.fandeck.domain.table.CardKey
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
        val MARKS = Regex("\\p{M}+")
    }

    /** The athlete named by [key], a [CardKey]: a bare QID, or `<sport>/<qid>` for a sport pack's card. */
    suspend fun athlete(key: String): Result<Athlete> =
        withContext(io) {
            val id = CardKey.idOf(key)
            // Featured packs, then extra packs (offline too); an extra-pack athlete keeps reviewed = false.
            content.packAthlete(key)?.let { return@withContext Result.success(it) }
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

    /** Featured matches first, then the live hits; fails when the live search does (see [searchFeatured]). */
    suspend fun search(term: String): Result<List<SearchHit>> =
        withContext(io) {
            val trimmed = term.trim()
            if (trimmed.isEmpty()) return@withContext Result.success(emptyList())
            val featured = searchFeatured(trimmed)
            val sports =
                content.index.value
                    ?.sports
                    .orEmpty()
            attempt { wikidata.search(trimmed, sports = sports).getOrThrow() }.map { hits ->
                mergeHits(featured, hits)
            }
        }

    /**
     * The pack athletes, featured and extra, whose name contains [term], ignoring case and accents.
     * No network. Reviewed athletes come first, so the featured cards lead the results.
     */
    fun searchFeatured(term: String): List<SearchHit> {
        val wanted = fold(term.trim())
        if (wanted.isEmpty()) return emptyList()
        return content
            .athletes()
            .filter { fold(it.name).contains(wanted) }
            .sortedByDescending { it.reviewed }
            .map { SearchHit(it.id, it.name, it.description, it.sport, pack = true) }
    }

    /** "Pelé" and "pele" compare equal. */
    private fun fold(text: String): String = decomposeCanonical(text).replace(MARKS, "").lowercase()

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
            AthleteMapper.applyDataRules(json.decodeFromString(Athlete.serializer(), entry.json))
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

/**
 * The pack hits, then the live hits. A live hit is dropped when a pack card of the same QID and sport is
 * listed; one QID in two sports stays two results. A live hit of an unknown sport cannot be told apart, so a
 * pack card of its QID drops it too.
 */
internal fun mergeHits(
    featured: List<SearchHit>,
    live: List<SearchHit>,
): List<SearchHit> {
    val known = featured.mapTo(mutableSetOf()) { it.id to it.sport }
    val knownIds = known.mapTo(mutableSetOf()) { it.first }
    return featured + live.filterNot { if (it.sport == null) it.id in knownIds else (it.id to it.sport) in known }
}
