package com.code7.fandeck.data.wikidata

import com.code7.fandeck.data.model.SportConfig
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Paths

class WikidataApiTest {
    private val testDispatcher = StandardTestDispatcher()
    private val json = Json { ignoreUnknownKeys = true }

    private fun api(engine: MockEngine): WikidataApi = WikidataApi(WikimediaClient(engine, "1.0", testDispatcher), json)

    private fun readFixture(name: String): String =
        Files.readString(Paths.get(javaClass.getResource("/fixtures/wikidata/$name").toURI()))

    // ── search ──

    @Test
    fun `search kohli returns hits in step-A order`() =
        runTest(testDispatcher) {
            var stepBCalled = false
            val engine =
                MockEngine { request ->
                    val url = request.url.toString()
                    if (url.contains("list=search")) {
                        respond(readFixture("search_kohli.json"))
                    } else {
                        stepBCalled = true
                        respond(
                            """
                            {
                              "entities": {
                                "Q213854": {"labels":{"en":{"value":"Virat Kohli"}},"descriptions":{"en":{"value":"Indian cricketer"}}},
                                "Q46251": {"labels":{"en":{"value":"Corina Siegenthaler"}},"descriptions":{"en":{"value":"Swiss snowboarder"}}},
                                "Q6893596": {"labels":{"en":{"value":"Bhawina PateL"}}}
                              }
                            }
                            """.trimIndent(),
                        )
                    }
                }
            val api = api(engine)
            val result = api.search("kohli", 20)
            assertTrue(result.isSuccess)
            val hits = result.getOrNull()!!
            assertEquals(3, hits.size)
            assertEquals("Q213854", hits[0].id)
            assertEquals("Virat Kohli", hits[0].label)
            assertEquals("Indian cricketer", hits[0].description)
            assertEquals("Q46251", hits[1].id)
            assertEquals("Corina Siegenthaler", hits[1].label)
            assertEquals("Swiss snowboarder", hits[1].description)
            assertEquals("Q6893596", hits[2].id)
            assertEquals("Bhawina PateL", hits[2].label)
            assertNull(hits[2].description)
            assertTrue(stepBCalled)
        }

    @Test
    fun `search step-A request has correct srsearch`() =
        runTest(testDispatcher) {
            var capturedUrl: String? = null
            val engine =
                MockEngine { request ->
                    val url = request.url.toString()
                    if (url.contains("list=search")) {
                        capturedUrl = url
                        respond(readFixture("search_kohli.json"))
                    } else {
                        respond("""{"entities":{}}""")
                    }
                }
            val api = api(engine)
            api.search("kohli")
            System.err.println("URL: " + capturedUrl)
            val decoded = java.net.URLDecoder.decode(capturedUrl!!, "UTF-8")
            assertTrue(decoded.contains("srsearch=kohli"))
            assertTrue(decoded.contains("haswbstatement:P31=Q5"))
            assertTrue(decoded.contains("haswbstatement:P641"))
        }

    @Test
    fun `search blank term returns empty list with no requests`() =
        runTest(testDispatcher) {
            var requestCount = 0
            val engine =
                MockEngine {
                    requestCount++
                    respond("{}")
                }
            val api = api(engine)
            val result = api.search("")
            assertTrue(result.isSuccess)
            assertTrue(result.getOrNull()!!.isEmpty())
            assertEquals(0, requestCount)
        }

    @Test
    fun `search with no results returns empty list with one request`() =
        runTest(testDispatcher) {
            var requestCount = 0
            val engine =
                MockEngine {
                    requestCount++
                    respond("""{"query":{"search":[]}}""")
                }
            val api = api(engine)
            val result = api.search("nonexistent")
            assertTrue(result.isSuccess)
            assertTrue(result.getOrNull()!!.isEmpty())
            assertEquals(1, requestCount)
        }

    @Test
    fun `search id without English label is left out`() =
        runTest(testDispatcher) {
            var stepBCalled = false
            val engine =
                MockEngine { request ->
                    val url = request.url.toString()
                    if (url.contains("list=search")) {
                        respond(readFixture("search_kohli.json"))
                    } else {
                        stepBCalled = true
                        respond(
                            """
                            {
                              "entities": {
                                "Q213854": {"labels":{"en":{"value":"Virat Kohli"}}},
                                "Q46251": {"labels":{"fr":{"value":"Corina"}}}
                              }
                            }
                            """.trimIndent(),
                        )
                    }
                }
            val api = api(engine)
            val result = api.search("kohli", 2)
            assertTrue(result.isSuccess)
            val hits = result.getOrNull()!!
            assertEquals(1, hits.size)
            assertEquals("Q213854", hits[0].id)
            assertTrue(stepBCalled)
        }

    @Test
    fun `search step-B requests en and mul languages and resolves en, mul, both, neither`() =
        runTest(testDispatcher) {
            var capturedStepBUrl: String? = null
            val engine =
                MockEngine { request ->
                    val url = request.url.toString()
                    if (url.contains("list=search")) {
                        respond(
                            """
                            {
                              "query": {
                                "search": [
                                  {"title": "Q1"},
                                  {"title": "Q2"},
                                  {"title": "Q3"},
                                  {"title": "Q4"}
                                ]
                              }
                            }
                            """.trimIndent(),
                        )
                    } else {
                        capturedStepBUrl = url
                        respond(
                            """
                            {
                              "entities": {
                                "Q1": {"labels":{"en":{"value":"En Only"}}},
                                "Q2": {"labels":{"mul":{"value":"Novak Djokovic"}}},
                                "Q3": {"labels":{"en":{"value":"En Wins"},"mul":{"value":"Mul Loses"}}},
                                "Q4": {"labels":{"fr":{"value":"Fr Only"}}}
                              }
                            }
                            """.trimIndent(),
                        )
                    }
                }
            val api = api(engine)
            val result = api.search("djokovic", 20)
            assertTrue(result.isSuccess)
            val decoded = java.net.URLDecoder.decode(capturedStepBUrl!!, "UTF-8")
            assertTrue(decoded.contains("languages=en|mul"))
            val hits = result.getOrNull()!!
            assertEquals(
                listOf(
                    SearchHit("Q1", "En Only", null),
                    SearchHit("Q2", "Novak Djokovic", null),
                    SearchHit("Q3", "En Wins", null),
                ),
                hits,
            )
        }

    @Test
    fun `search fills sport from P641 in a single second request and leaves unknown null`() =
        runTest(testDispatcher) {
            var requestCount = 0
            var stepBProps: String? = null
            val sports =
                listOf(
                    SportConfig("cricket", "Cricket", listOf("Q5375"), "Role"),
                    SportConfig("soccer", "Soccer", listOf("Q2736"), "Position"),
                )
            val engine =
                MockEngine { request ->
                    requestCount++
                    if (request.url.toString().contains("list=search")) {
                        respond(readFixture("search_kohli.json"))
                    } else {
                        stepBProps = request.url.parameters["props"]
                        respond(
                            """
                            {
                              "entities": {
                                "Q213854": ${entityWithSports("Virat Kohli", "Q5375" to "normal")},
                                "Q46251": ${entityWithSports("Corina Siegenthaler", "Q1861" to "normal")},
                                "Q6893596": ${
                                entityWithSports(
                                    "Bhawina PateL",
                                    "Q5375" to "deprecated",
                                    "Q2736" to "preferred",
                                )
                            }
                              }
                            }
                            """.trimIndent(),
                        )
                    }
                }
            val hits = api(engine).search("kohli", sports = sports).getOrThrow()
            assertEquals(2, requestCount)
            assertEquals("labels|descriptions|claims", stepBProps)
            assertEquals(listOf("cricket", null, "soccer"), hits.map { it.sport })
        }

    private fun entityWithSports(
        label: String,
        vararg claims: Pair<String, String>,
    ): String {
        val p641 =
            claims.joinToString(",") { (qid, rank) ->
                """{"rank":"$rank","mainsnak":{"snaktype":"value","datavalue":{"value":{"id":"$qid"}}}}"""
            }
        return """{"labels":{"en":{"value":"$label"}},"claims":{"P641":[$p641]}}"""
    }

    // ── entities ──

    @Test
    fun `entities returns map with claims`() =
        runTest(testDispatcher) {
            val engine = MockEngine { respond(readFixture("entity_Q213854.json")) }
            val api = api(engine)
            val result = api.entities(listOf("Q213854"))
            assertTrue(result.isSuccess)
            val map = result.getOrNull()!!
            assertTrue(map.containsKey("Q213854"))
            assertTrue(map["Q213854"]!!.containsKey("claims"))
        }

    @Test
    fun `entities with 120 ids makes 3 requests of 50 50 20`() =
        runTest(testDispatcher) {
            var requestCount = 0
            val engine =
                MockEngine { request ->
                    requestCount++
                    respond("""{"entities":{}}""")
                }
            val api = api(engine)
            val ids = List(120) { "Q${it + 1}" }
            api.entities(ids)
            assertEquals(3, requestCount)
        }

    @Test
    fun `entities deduplicates input ids`() =
        runTest(testDispatcher) {
            var requestCount = 0
            val engine =
                MockEngine { request ->
                    requestCount++
                    respond("""{"entities":{}}""")
                }
            val api = api(engine)
            api.entities(listOf("Q1", "Q1", "Q2"))
            assertEquals(1, requestCount)
        }

    @Test
    fun `entities empty list returns empty map`() =
        runTest(testDispatcher) {
            var requestCount = 0
            val engine =
                MockEngine {
                    requestCount++
                    respond("{}")
                }
            val api = api(engine)
            val result = api.entities(emptyList())
            assertTrue(result.isSuccess)
            assertTrue(result.getOrNull()!!.isEmpty())
            assertEquals(0, requestCount)
        }

    @Test
    fun `entities missing entry is left out`() =
        runTest(testDispatcher) {
            val engine =
                MockEngine {
                    respond(
                        """{"entities":{"Q0":{"missing":""},"Q1":{"labels":{"en":{"value":"Test"}}}}}""",
                    )
                }
            val api = api(engine)
            val result = api.entities(listOf("Q0", "Q1"))
            assertTrue(result.isSuccess)
            val map = result.getOrNull()!!
            assertFalse(map.containsKey("Q0"))
            assertTrue(map.containsKey("Q1"))
        }

    // ── labels ──

    @Test
    fun `labels returns non-empty map`() =
        runTest(testDispatcher) {
            val engine = MockEngine { respond(readFixture("labels_Q213854.json")) }
            val api = api(engine)
            val result = api.labels(listOf("Q1143793", "Q1156897", "Q1353"))
            assertTrue(result.isSuccess)
            val map = result.getOrNull()!!
            assertTrue(map.isNotEmpty())
            assertEquals("India national cricket team", map["Q1143793"])
        }

    @Test
    fun `labels requests en and mul languages and resolves en, mul, both, neither`() =
        runTest(testDispatcher) {
            var capturedUrl: String? = null
            val engine =
                MockEngine { request ->
                    capturedUrl = request.url.toString()
                    respond(
                        """
                        {
                          "entities": {
                            "Q1": {"labels":{"en":{"value":"En Only"}}},
                            "Q2": {"labels":{"mul":{"value":"Mul Only"}}},
                            "Q3": {"labels":{"en":{"value":"En Wins"},"mul":{"value":"Mul Loses"}}},
                            "Q4": {"labels":{"fr":{"value":"Fr Only"}}}
                          }
                        }
                        """.trimIndent(),
                    )
                }
            val api = api(engine)
            val result = api.labels(listOf("Q1", "Q2", "Q3", "Q4"))
            assertTrue(result.isSuccess)
            val decoded = java.net.URLDecoder.decode(capturedUrl!!, "UTF-8")
            assertTrue(decoded.contains("languages=en|mul"))
            assertEquals(
                mapOf(
                    "Q1" to "En Only",
                    "Q2" to "Mul Only",
                    "Q3" to "En Wins",
                ),
                result.getOrNull(),
            )
        }

    // ── failures ──

    @Test
    fun `search 500 gives failure`() =
        runTest(testDispatcher) {
            val engine =
                MockEngine { respond("server error", HttpStatusCode.InternalServerError) }
            val api = api(engine)
            val result = api.search("test")
            assertTrue(result.isFailure)
        }

    @Test
    fun `search non-JSON body gives failure`() =
        runTest(testDispatcher) {
            val engine = MockEngine { respond("not json") }
            val api = api(engine)
            val result = api.search("test")
            assertTrue(result.isFailure)
        }

    @Test
    fun `entities 500 gives failure`() =
        runTest(testDispatcher) {
            val engine =
                MockEngine { respond("server error", HttpStatusCode.InternalServerError) }
            val api = api(engine)
            val result = api.entities(listOf("Q1"))
            assertTrue(result.isFailure)
        }

    @Test
    fun `entities non-JSON body gives failure`() =
        runTest(testDispatcher) {
            val engine = MockEngine { respond("not json") }
            val api = api(engine)
            val result = api.entities(listOf("Q1"))
            assertTrue(result.isFailure)
        }
}
