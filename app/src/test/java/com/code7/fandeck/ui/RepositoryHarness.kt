package com.code7.fandeck.ui

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.athlete.AthleteRepository
import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.content.ContentSource
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.wikidata.CommonsApi
import com.code7.fandeck.data.wikidata.WikidataApi
import com.code7.fandeck.data.wikidata.WikimediaClient
import com.code7.fandeck.data.wikidata.WikipediaApi
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.io.files.Path
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * A real [AthleteRepository] over a [MockEngine] that serves the recorded fixtures, as in
 * `AthleteRepositoryTest`. Nothing here uses the network.
 */
class RepositoryHarness(
    val dispatcher: kotlinx.coroutines.test.TestDispatcher = kotlinx.coroutines.test.StandardTestDispatcher(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    val requests = AtomicInteger()

    /** Every request answers 500 while true. */
    @Volatile var down = false

    /** Live search answers an empty hit list while true. */
    @Volatile var emptySearch = false

    /** Runs before each live search answer; a test can suspend here to make a search slow. */
    @Volatile var searchHook: suspend (term: String) -> Unit = {}

    /** Controls whether the SearchViewModel's ready gate is open. */
    val readyFlow = MutableStateFlow(true)

    fun setReady(value: Boolean) {
        readyFlow.value = value
    }

    private val db: FanDeckDatabase
    val content: ContentRepository
    val repository: AthleteRepository

    private fun text(path: String): String = checkNotNull(javaClass.getResource("/fixtures/$path")).readText()

    init {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room
            .inMemoryDatabaseBuilder(context, FanDeckDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val engine =
            MockEngine { request ->
                requests.incrementAndGet()
                if (request.url.parameters["list"] == "search") {
                    searchHook(request.url.parameters["srsearch"].orEmpty())
                }
                val body = if (down) null else answer(request)
                if (body == null) respond("", HttpStatusCode.InternalServerError) else respond(body)
            }
        val client = WikimediaClient(engine, "1.0", dispatcher)
        content =
            ContentRepository(
                ContentSource { path -> text(path) },
                Path(File(context.cacheDir, "ui-test-${System.nanoTime()}").path),
                json,
                dispatcher,
            )
        repository =
            AthleteRepository(
                content,
                WikidataApi(client, json),
                WikipediaApi(client, json),
                CommonsApi(client, json),
                db.athleteCacheDao(),
                json,
                { CLOCK },
                dispatcher,
            )
    }

    fun close() = db.close()

    private fun answer(request: HttpRequestData): String? =
        when (request.url.host) {
            "www.wikidata.org" -> wikidata(request)
            "en.wikipedia.org" -> text("wikipedia/summary_Q213854.json")
            else -> null
        }

    private fun wikidata(request: HttpRequestData): String {
        val ids =
            request.url.parameters["ids"]
                .orEmpty()
                .split("|")
        return when {
            request.url.parameters["list"] == "search" -> {
                val titles = if (emptySearch) "" else """{"title":"Q615"},{"title":"Q999"}"""
                """{"query":{"search":[$titles]}}"""
            }

            request.url.parameters["props"] == "labels|descriptions" -> {
                val body = ids.joinToString(",") { """"$it":{"id":"$it","labels":{"en":{"value":"Hit $it"}}}""" }
                """{"entities":{$body}}"""
            }

            request.url.parameters["props"] == "labels" -> {
                listOf("Q615", "Q213854", "Q36159", "Q260725", "Q561004")
                    .map { text("wikidata/labels_$it.json") }
                    .first { raw -> ids.all { """"$it"""" in raw } }
            }

            ids == listOf("Q0") -> {
                """{"entities":{"Q0":{"id":"Q0","missing":""}}}"""
            }

            else -> {
                text("wikidata/entity_${ids.single()}.json")
            }
        }
    }

    companion object {
        private const val CLOCK = 1_000_000_000L
    }
}

/**
 * Runs the scheduler until [condition] holds.
 *
 * Advances virtual time (not real time) so the test remains deterministic.
 * Uses [advanceTimeBy(Long.MAX_VALUE)] rather than [advanceUntilIdle] because
 * [StandardTestDispatcher] creates its own [TestCoroutineScheduler] that
 * [advanceUntilIdle] does not process; the large advance covers any delay
 * and forces all pending coroutines to complete.  [runCurrent] flushes any
 * newly ready continuations that [advanceTimeBy] exposed.
 */
fun TestScope.until(condition: () -> Boolean) {
    repeat(500) {
        advanceTimeBy(Long.MAX_VALUE)
        runCurrent()
        if (condition()) return
        advanceTimeBy(1)
    }
    check(condition()) { "condition not reached" }
}
