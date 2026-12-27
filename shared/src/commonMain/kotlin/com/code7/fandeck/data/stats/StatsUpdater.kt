package com.code7.fandeck.data.stats

import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.wikidata.WikimediaClient
import com.code7.fandeck.ui.about.AboutLinks
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/** What one [StatsUpdater.fetch] brought; [nextCheck] is the time until the next one. */
sealed interface StatsFetch {
    val nextCheck: Duration

    /** A new file is stored and merged into the packs. */
    data class NewFile(
        override val nextCheck: Duration,
    ) : StatsFetch

    /** The stored file is still the current one. */
    data class NotModified(
        override val nextCheck: Duration,
    ) : StatsFetch

    /** No good file came; the last good one and its `ETag` stay. */
    data class Failed(
        override val nextCheck: Duration,
    ) : StatsFetch
}

/** Downloads `stats.json` (docs/STATS_JSON.md sections 3 and 6); [com.code7.fandeck.work.NumbersCheck] decides when. */
class StatsUpdater(
    private val client: WikimediaClient,
    private val content: ContentRepository,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    companion object {
        /** `/fandeck/` on the app's website, which is the host of the privacy policy. */
        val DEFAULT_BASE_URL: String = AboutLinks.PRIVACY.substringBefore("privacy/") + "fandeck/"

        val MIN_INTERVAL: Duration = 2.hours
        val MAX_INTERVAL: Duration = 24.hours

        private const val MAX_AGE = "max-age="

        /** [cacheControl]'s `max-age` kept between [MIN_INTERVAL] and [MAX_INTERVAL]; the minimum without one. */
        fun nextCheck(cacheControl: String?): Duration =
            cacheControl
                ?.split(',')
                ?.map { it.trim().lowercase() }
                ?.firstOrNull { it.startsWith(MAX_AGE) }
                ?.removePrefix(MAX_AGE)
                ?.toLongOrNull()
                ?.seconds
                ?.coerceIn(MIN_INTERVAL, MAX_INTERVAL)
                ?: MIN_INTERVAL
    }

    // One at a time, so an older answer never lands on top of a newer one.
    private val mutex = Mutex()

    /** Asks for the file, sending the stored `ETag`. Never throws except for cancellation. */
    suspend fun fetch(): StatsFetch =
        mutex.withLock {
            val response =
                client.getIfChanged("${baseUrl}stats.json", content.statsEtag).getOrNull()
                    ?: return@withLock StatsFetch.Failed(MIN_INTERVAL)
            val next = nextCheck(response.cacheControl)
            val body = response.body
            when {
                body == null -> StatsFetch.NotModified(next)
                content.installStats(body, response.etag) -> StatsFetch.NewFile(next)
                else -> StatsFetch.Failed(next)
            }
        }
}
