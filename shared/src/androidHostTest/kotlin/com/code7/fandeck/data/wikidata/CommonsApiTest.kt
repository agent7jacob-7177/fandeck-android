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

class CommonsApiTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val testDispatcher = StandardTestDispatcher()

    private fun text(path: String): String = checkNotNull(javaClass.getResource("/fixtures/$path")).readText()

    private fun client(engine: MockEngine): CommonsApi =
        CommonsApi(WikimediaClient(engine, "1.0", testDispatcher), json)

    @Test
    fun `photo returns Photo with correct fields`() =
        runTest(testDispatcher) {
            var capturedUrl: String? = null
            val engine =
                MockEngine { request ->
                    capturedUrl = request.url.toString()
                    respond(text("commons/imageinfo_Q615.json"))
                }
            val api = client(engine)
            val result = api.photo("x.jpg")
            assertTrue("request should have been made", capturedUrl != null)
            assertTrue(result != null)
            val photo = result!!
            assertTrue(photo.credit.isNotEmpty())
            assertTrue(photo.licence.isNotEmpty())
            assertTrue(photo.pageUrl.startsWith("https://commons.wikimedia.org/wiki/File:"))
            val url = capturedUrl!!
            assertTrue(url.contains("titles=File%3Ax.jpg"))
            assertTrue(url.contains("iiurlwidth=640"))
        }

    @Test
    fun `disallowed licence returns null`() =
        runTest(testDispatcher) {
            val engine = MockEngine { respond(text("commons/imageinfo_Q213854.json")) }
            val api = client(engine)
            assertNull(api.photo("some_file.jpg"))
        }

    @Test
    fun `missing page returns null`() =
        runTest(testDispatcher) {
            val engine = MockEngine { respond("""{"query":{"pages":{"-1":{"missing":""}}}}""") }
            val api = client(engine)
            assertNull(api.photo("missing.jpg"))
        }

    @Test
    fun `500 returns null`() =
        runTest(testDispatcher) {
            val engine = MockEngine { respond("", HttpStatusCode.InternalServerError) }
            val api = client(engine)
            assertNull(api.photo("error.jpg"))
        }

    @Test
    fun `blank file name returns null with zero requests`() =
        runTest(testDispatcher) {
            val calls = AtomicInteger(0)
            val engine =
                MockEngine {
                    calls.incrementAndGet()
                    respond("")
                }
            val api = client(engine)
            assertNull(api.photo(""))
            assertEquals(0, calls.get())
        }

    @Test
    fun `blank file name returns null with zero requests for whitespace`() =
        runTest(testDispatcher) {
            val calls = AtomicInteger(0)
            val engine =
                MockEngine {
                    calls.incrementAndGet()
                    respond("")
                }
            val api = client(engine)
            assertNull(api.photo("  "))
            assertEquals(0, calls.get())
        }

    @Test
    fun `a body that is not a JSON object returns null without throwing`() =
        runTest(testDispatcher) {
            assertNull(client(MockEngine { respond("<html>not json</html>") }).photo("x.jpg"))
            assertNull(client(MockEngine { respond("[]") }).photo("x.jpg"))
        }
}
