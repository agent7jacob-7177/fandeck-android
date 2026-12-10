package com.code7.fandeck.data.wikidata

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class WikimediaClientTest {
    private val testDispatcher = StandardTestDispatcher()

    private fun client(
        engine: MockEngine,
        waits: MutableList<Long> = mutableListOf(),
    ): WikimediaClient = WikimediaClient(engine, "1.2.3", testDispatcher, delayFn = { waits.add(it) })

    @Test
    fun userAgentHeaderIsExact() =
        runTest(testDispatcher) {
            var userAgent: String? = null
            val engine =
                MockEngine { request ->
                    userAgent = request.headers[HttpHeaders.UserAgent]
                    respond("ok")
                }
            val client = client(engine)
            try {
                client.get("https://example.com/test")
                assertEquals(
                    "FanDeck/1.2.3 (https://github.com/agent7jacob-7177/fandeck-android)",
                    userAgent,
                )
            } finally {
                client.close()
            }
        }

    @Test
    fun queryParametersAreSent() =
        runTest(testDispatcher) {
            var param: String? = null
            val engine =
                MockEngine { request ->
                    param = request.url.parameters["srsearch"]
                    respond("ok")
                }
            val client = client(engine)
            try {
                client.get("https://example.com/test", mapOf("srsearch" to "Messi"))
                assertEquals("Messi", param)
            } finally {
                client.close()
            }
        }

    @Test
    fun status200ReturnsBody() =
        runTest(testDispatcher) {
            val engine = MockEngine { respond("response body") }
            val client = client(engine)
            try {
                val result = client.get("https://example.com/test")
                assertTrue(result.isSuccess)
                assertEquals("response body", result.getOrNull())
            } finally {
                client.close()
            }
        }

    @Test
    fun status429WithRetryAfterRetriesOnceAfterTwoSeconds() =
        runTest(testDispatcher) {
            val calls = AtomicInteger(0)
            val waits = mutableListOf<Long>()
            val engine =
                MockEngine {
                    if (calls.incrementAndGet() == 1) {
                        respond("", HttpStatusCode.TooManyRequests, headersOf(HttpHeaders.RetryAfter, "2"))
                    } else {
                        respond("retried ok")
                    }
                }
            val client = client(engine, waits)
            try {
                val result = client.get("https://example.com/test")
                assertEquals("retried ok", result.getOrNull())
                assertEquals(2, calls.get())
                assertEquals(listOf(2000L), waits)
            } finally {
                client.close()
            }
        }

    @Test
    fun status503WithoutRetryAfterWaitsFiveSeconds() =
        runTest(testDispatcher) {
            val calls = AtomicInteger(0)
            val waits = mutableListOf<Long>()
            val engine =
                MockEngine {
                    if (calls.incrementAndGet() == 1) {
                        respond("", HttpStatusCode.ServiceUnavailable)
                    } else {
                        respond("ok after retry")
                    }
                }
            val client = client(engine, waits)
            try {
                val result = client.get("https://example.com/test")
                assertEquals("ok after retry", result.getOrNull())
                assertEquals(2, calls.get())
                assertEquals(listOf(5000L), waits)
            } finally {
                client.close()
            }
        }

    @Test
    fun status429TwiceGivesFailureAfterTwoRequests() =
        runTest(testDispatcher) {
            val calls = AtomicInteger(0)
            val waits = mutableListOf<Long>()
            val engine =
                MockEngine {
                    calls.incrementAndGet()
                    respond("", HttpStatusCode.TooManyRequests, headersOf(HttpHeaders.RetryAfter, "1"))
                }
            val client = client(engine, waits)
            try {
                val result = client.get("https://example.com/test")
                assertTrue(result.isFailure)
                assertEquals(2, calls.get())
                assertEquals(1, waits.size)
            } finally {
                client.close()
            }
        }

    @Test
    fun retryAfterAboveThirtyIsCappedAt30Seconds() =
        runTest(testDispatcher) {
            val calls = AtomicInteger(0)
            val waits = mutableListOf<Long>()
            val engine =
                MockEngine {
                    if (calls.incrementAndGet() == 1) {
                        respond("", HttpStatusCode.TooManyRequests, headersOf(HttpHeaders.RetryAfter, "999"))
                    } else {
                        respond("ok")
                    }
                }
            val client = client(engine, waits)
            try {
                val result = client.get("https://example.com/test")
                assertTrue(result.isSuccess)
                assertEquals(listOf(30000L), waits)
            } finally {
                client.close()
            }
        }

    @Test
    fun status404GivesFailureWithOneRequest() =
        runTest(testDispatcher) {
            val calls = AtomicInteger(0)
            val waits = mutableListOf<Long>()
            val engine =
                MockEngine {
                    calls.incrementAndGet()
                    respond("not found", HttpStatusCode.NotFound)
                }
            val client = client(engine, waits)
            try {
                val result = client.get("https://example.com/test")
                assertTrue(result.isFailure)
                assertEquals(1, calls.get())
                assertTrue(waits.isEmpty())
            } finally {
                client.close()
            }
        }

    @Test
    fun engineExceptionGivesFailure() =
        runTest(testDispatcher) {
            val engine = MockEngine { throw IOException("network error") }
            val client = client(engine)
            try {
                val result = client.get("https://example.com/test")
                assertTrue(result.isFailure)
            } finally {
                client.close()
            }
        }

    @Test
    fun atMostThreeRequestsAreInFlight() =
        runTest(testDispatcher) {
            val entered = AtomicInteger(0)
            val release = CompletableDeferred<Unit>()
            val engine =
                MockEngine {
                    entered.incrementAndGet()
                    release.await()
                    respond("ok")
                }
            val client = client(engine)
            val results = mutableListOf<Result<String>>()
            try {
                val jobs =
                    List(5) {
                        launch { results.add(client.get("https://example.com/test")) }
                    }
                while (entered.get() < 3) delay(10)
                delay(100)
                assertEquals(3, entered.get())
                release.complete(Unit)
                jobs.forEach { it.join() }
                assertEquals(5, results.size)
                assertTrue(results.all { it.isSuccess })
            } finally {
                release.cancel()
                client.close()
            }
        }
}
