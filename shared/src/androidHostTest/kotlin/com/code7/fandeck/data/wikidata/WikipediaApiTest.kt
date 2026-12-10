package com.code7.fandeck.data.wikidata

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class WikipediaApiTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val testDispatcher = StandardTestDispatcher()

    private fun text(path: String): String = checkNotNull(javaClass.getResource("/fixtures/$path")).readText()

    private fun client(engine: MockEngine): WikipediaApi =
        WikipediaApi(WikimediaClient(engine, "1.0", testDispatcher), json)

    @Test
    fun `summary returns Text with correct fields`() =
        runTest(testDispatcher) {
            var capturedPath: String? = null
            val engine =
                MockEngine { request ->
                    capturedPath = request.url.encodedPath
                    respond(text("wikipedia/summary_Q615.json"))
                }
            val api = client(engine)
            val result = api.summary("Lionel Messi")
            assertTrue(result != null)
            val info = result!!
            assertTrue(info.sourceUrl!!.startsWith("https://en.wikipedia.org/wiki/"))
            assertEquals("CC BY-SA 4.0", info.licence)
            assertTrue(capturedPath != null)
            assertTrue(capturedPath!!.endsWith("/page/summary/Lionel_Messi"))
        }

    @Test
    fun `AC slash DC title is percent encoded`() =
        runTest(testDispatcher) {
            var capturedPath: String? = null
            val engine =
                MockEngine { request ->
                    capturedPath = request.url.encodedPath
                    respond(text("wikipedia/summary_Q615.json"))
                }
            val api = client(engine)
            val result = api.summary("AC/DC")
            assertTrue(result != null)
            assertTrue(capturedPath!!.contains("AC%2FDC"))
        }

    @Test
    fun `blank title returns null with zero requests`() =
        runTest(testDispatcher) {
            val calls = AtomicInteger(0)
            val engine =
                MockEngine {
                    calls.incrementAndGet()
                    respond("")
                }
            val api = client(engine)
            assertNull(api.summary(""))
            assertEquals(0, calls.get())
        }

    @Test
    fun `blank title returns null with zero requests for whitespace`() =
        runTest(testDispatcher) {
            val calls = AtomicInteger(0)
            val engine =
                MockEngine {
                    calls.incrementAndGet()
                    respond("")
                }
            val api = client(engine)
            assertNull(api.summary("  "))
            assertEquals(0, calls.get())
        }

    @Test
    fun `404 returns null`() =
        runTest(testDispatcher) {
            val engine = MockEngine { respond("", HttpStatusCode.NotFound) }
            val api = client(engine)
            assertNull(api.summary("NonExistentPage"))
        }

    @Test
    fun `array body returns null`() =
        runTest(testDispatcher) {
            val engine = MockEngine { respond("[]") }
            val api = client(engine)
            assertNull(api.summary("SomePage"))
        }
}
