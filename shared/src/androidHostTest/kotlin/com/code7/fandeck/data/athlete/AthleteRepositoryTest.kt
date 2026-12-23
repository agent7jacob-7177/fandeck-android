package com.code7.fandeck.data.athlete

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.content.ContentSource
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.user.CachedAthlete
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.wikidata.CommonsApi
import com.code7.fandeck.data.wikidata.SearchHit
import com.code7.fandeck.data.wikidata.WikidataApi
import com.code7.fandeck.data.wikidata.WikimediaClient
import com.code7.fandeck.data.wikidata.WikipediaApi
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AthleteRepositoryTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val dispatcher = StandardTestDispatcher()
    private val day = 24L * 60 * 60 * 1000
    private val requests = AtomicInteger()
    private var clock = 1_000_000_000L
    private var networkDown = false
    private var summaryDown = false
    private var commonsDown = false
    private var searchDown = false
    private var searchTitles = listOf("Q615", "Q999")
    private lateinit var db: FanDeckDatabase
    private lateinit var content: ContentRepository
    private lateinit var repo: AthleteRepository

    private fun text(path: String): String = checkNotNull(javaClass.getResource("/fixtures/$path")).readText()

    private fun entitiesBody(request: HttpRequestData): String {
        val ids =
            request.url.parameters["ids"]
                .orEmpty()
                .split("|")
        val props = request.url.parameters["props"]
        return when {
            props == "labels|descriptions|claims" -> {
                val body =
                    ids.joinToString(",") { id ->
                        when (id) {
                            "Q213854" -> {
                                val entity =
                                    json
                                        .parseToJsonElement(text("wikidata/entity_Q213854.json"))
                                        .jsonObject["entities"]!!
                                        .jsonObject["Q213854"] as JsonObject
                                """"$id":$entity"""
                            }

                            else -> {
                                """"$id":{"id":"$id","labels":{"en":{"value":"Messi $id"}}}"""
                            }
                        }
                    }
                """{"entities":{$body}}"""
            }

            props == "labels" -> {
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

    private fun searchAnswer(): String? =
        if (searchDown) {
            null
        } else {
            val items = searchTitles.joinToString(",") { """{"title":"$it"}""" }
            """{"query":{"search":[$items]}}"""
        }

    private fun summaryAnswer(request: HttpRequestData): String? {
        val qid =
            mapOf(
                "LeBron_James" to "Q36159",
                "Virat_Kohli" to "Q213854",
            ).getValue(request.url.encodedPath.substringAfterLast('/'))
        return if (summaryDown) null else text("wikipedia/summary_$qid.json")
    }

    private fun commonsAnswer(request: HttpRequestData): String? {
        val qid = if ("LeBron" in request.url.parameters["titles"].orEmpty()) "Q36159" else "Q213854"
        return if (commonsDown) null else text("commons/imageinfo_$qid.json")
    }

    private fun answer(request: HttpRequestData): String? =
        when (request.url.host) {
            "www.wikidata.org" -> {
                if (request.url.parameters["list"] ==
                    "search"
                ) {
                    searchAnswer()
                } else {
                    entitiesBody(request)
                }
            }

            "en.wikipedia.org" -> {
                summaryAnswer(request)
            }

            "commons.wikimedia.org" -> {
                commonsAnswer(request)
            }

            else -> {
                null
            }
        }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, FanDeckDatabase::class.java).allowMainThreadQueries().build()
        val engine =
            MockEngine { request ->
                requests.incrementAndGet()
                val body = if (networkDown) null else answer(request)
                if (body == null) respond("", HttpStatusCode.InternalServerError) else respond(body)
            }
        val client = WikimediaClient(engine, "1.0", dispatcher)
        content =
            ContentRepository(
                ContentSource { path -> text(path) },
                Path(File(context.cacheDir, "repo-test-${System.nanoTime()}").path),
                json,
                dispatcher,
            )
        repo =
            AthleteRepository(
                content,
                WikidataApi(client, json),
                WikipediaApi(client, json),
                CommonsApi(client, json),
                db.athleteCacheDao(),
                json,
                { clock },
                dispatcher,
            )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun test(block: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            content.load()
            block()
        }

    private fun expected(id: String): Athlete = json.decodeFromString(text("expected/athlete_$id.json"))

    @Test
    fun `featured id comes from the pack without requests`() =
        test {
            val athlete = repo.athlete("Q615").getOrThrow()
            assertTrue(athlete.reviewed)
            assertEquals(0, requests.get())
        }

    @Test
    fun `live id maps to the expected athlete and is cached`() =
        test {
            assertEquals(expected("Q213854"), repo.athlete("Q213854").getOrThrow())
            assertNotNull(db.athleteCacheDao().get("Q213854"))
            assertEquals(clock, db.athleteCacheDao().get("Q213854")?.fetchedAt)
        }

    @Test
    fun `live athlete with photo and intro matches the expected one`() =
        test {
            val athlete = repo.athlete("Q36159").getOrThrow()
            assertEquals(expected("Q36159"), athlete)
            assertNotNull(athlete.photo)
        }

    @Test
    fun `second call within seven days makes no request`() =
        test {
            repo.athlete("Q213854").getOrThrow()
            val after = requests.get()
            clock += 6 * day
            assertEquals(expected("Q213854"), repo.athlete("Q213854").getOrThrow())
            assertEquals(after, requests.get())
        }

    @Test
    fun `after eight days it fetches again`() =
        test {
            repo.athlete("Q213854").getOrThrow()
            val after = requests.get()
            clock += 8 * day
            repo.athlete("Q213854").getOrThrow()
            assertTrue(requests.get() > after)
            assertEquals(clock, db.athleteCacheDao().get("Q213854")?.fetchedAt)
        }

    @Test
    fun `stale cache is returned when the network fails`() =
        test {
            val first = repo.athlete("Q213854").getOrThrow()
            clock += 8 * day
            networkDown = true
            assertEquals(first, repo.athlete("Q213854").getOrThrow())
        }

    @Test
    fun `nothing cached and network down is a failure`() =
        test {
            networkDown = true
            assertTrue(repo.athlete("Q213854").isFailure)
        }

    @Test
    fun `undecodable cache entry is ignored`() =
        test {
            db.athleteCacheDao().put(CachedAthlete("Q213854", "not json", clock))
            assertEquals(expected("Q213854"), repo.athlete("Q213854").getOrThrow())
            networkDown = true
            clock += 8 * day
            db.athleteCacheDao().put(CachedAthlete("Q213854", "not json", clock - 8 * day))
            assertTrue(repo.athlete("Q213854").isFailure)
        }

    @Test
    fun `unknown id fails with AthleteNotFound`() =
        test {
            val failure = repo.athlete("Q0").exceptionOrNull()
            assertTrue(failure is AthleteNotFound)
            assertEquals("Q0", (failure as AthleteNotFound).id)
        }

    @Test
    fun `failing summary and commons still give the athlete without intro and photo`() =
        test {
            summaryDown = true
            commonsDown = true
            val athlete = repo.athlete("Q36159").getOrThrow()
            assertNull(athlete.intro)
            assertNull(athlete.photo)
            assertEquals("LeBron James", athlete.name)
        }

    @Test
    fun `search puts featured first and does not repeat it`() =
        test {
            val hits = repo.search(" messi ").getOrThrow()
            assertEquals(listOf("Q615", "Q999"), hits.map { it.id })
            assertEquals("Lionel Messi", hits.first().label)
            assertEquals("soccer", hits.first().sport)
            assertNull(hits[1].sport)
        }

    @Test
    fun `a live hit of the same QID and sport as a pack card is dropped, one of another sport stays`() {
        val soccer = SearchHit("Q7", "Pack Soccer", null, "soccer", pack = true)
        val tennis = SearchHit("Q7", "Pack Tennis", null, "tennis", pack = true)
        val live = listOf(SearchHit("Q7", "Live", null, "soccer"), SearchHit("Q7", "Live", null, "cricket"))
        val merged = mergeHits(listOf(soccer, tennis), live)
        assertEquals(listOf("Q7", "tennis/Q7", "Q7"), merged.map { it.key })
        assertEquals(listOf(true, true, false), merged.map { it.pack })
        assertEquals("cricket", merged.last().sport)
    }

    @Test
    fun `search maps live hit sport from P641 via index`() =
        test {
            searchTitles = listOf("Q213854", "Q999")
            val hits = repo.search("kohli").getOrThrow()
            val kohli = hits.single { it.id == "Q213854" }
            assertEquals("cricket", kohli.sport)
            assertNull(hits.single { it.id == "Q999" }.sport)
        }

    @Test
    fun `blank search makes no request`() =
        test {
            assertEquals(emptyList<Any>(), repo.search("   ").getOrThrow())
            assertEquals(0, requests.get())
        }

    @Test
    fun `failing search fails, and the featured match is found without the network`() =
        test {
            searchDown = true
            assertTrue(repo.search("messi").isFailure)
            val before = requests.get()
            assertEquals(listOf("Q615"), repo.searchFeatured(" Messí ").map { it.id })
            assertEquals(emptyList<Any>(), repo.searchFeatured("  "))
            assertEquals(before, requests.get())
        }

    @Test
    fun `failing search without a featured match fails`() =
        test {
            searchDown = true
            assertTrue(repo.search("zzzz").isFailure)
        }
}
