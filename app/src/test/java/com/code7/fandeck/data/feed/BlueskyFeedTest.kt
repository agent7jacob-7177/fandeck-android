package com.code7.fandeck.data.feed

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class BlueskyFeedTest {
    private val json = Json { ignoreUnknownKeys = true }

    private val fixtureBody by lazy {
        checkNotNull(
            javaClass.getResource("/fixtures/feed/bluesky_author_feed.json"),
        ).readText()
    }

    @Test
    fun parseFixtureReturnsExactlyOnePost() {
        val posts = BlueskyFeedParser.parse(fixtureBody, "athlete.bsky.social", json)
        assertEquals(1, posts.size)
        val post = posts[0]
        assertEquals("Post text 2", post.text)
        assertEquals("https://bsky.app/profile/athlete.bsky.social/post/3kpost000002", post.url)
        assertEquals(20, post.likeCount)
        assertEquals("2026-11-28T17:58:10.156Z", post.createdAt)
    }

    @Test
    fun handleComparisonIgnoresCase() {
        val posts = BlueskyFeedParser.parse(fixtureBody, "Athlete.Bsky.Social", json)
        assertEquals(1, posts.size)
        assertEquals("Post text 2", posts[0].text)
    }

    @Test
    fun parseNotJsonReturnsEmptyList() {
        val posts = BlueskyFeedParser.parse("not json", "athlete.bsky.social", json)
        assertTrue(posts.isEmpty())
    }

    @Test
    fun parseEmptyObjectReturnsEmptyList() {
        val posts = BlueskyFeedParser.parse("{}", "athlete.bsky.social", json)
        assertTrue(posts.isEmpty())
    }

    @Test
    fun parseItemWithoutRecordTextIsSkipped() {
        val body =
            """
            {
             "feed": [
              {
               "post": {
                "uri": "at://did:plc:athleteaccount0000000000/app.bsky.feed.post/3kpost000004",
                "author": {
                 "handle": "athlete.bsky.social"
                },
                "record": {
                 "createdAt": "2026-12-01T00:00:00.000Z"
                }
               }
              }
             ]
            }
            """.trimIndent()
        val posts = BlueskyFeedParser.parse(body, "athlete.bsky.social", json)
        assertTrue(posts.isEmpty())
    }

    @Test
    fun parseItemWithoutUriIsSkipped() {
        val body =
            """
            {
             "feed": [
              {
               "post": {
                "author": {
                 "handle": "athlete.bsky.social"
                },
                "record": {
                 "createdAt": "2026-12-01T00:00:00.000Z",
                 "text": "some text"
                },
                "likeCount": 5
               }
              }
             ]
            }
            """.trimIndent()
        val posts = BlueskyFeedParser.parse(body, "athlete.bsky.social", json)
        assertTrue(posts.isEmpty())
    }

    @Test
    fun latestWithFixtureReturnsOnePost() =
        runTest {
            val requestCaptured = mutableListOf<String>()
            val engine =
                MockEngine { req ->
                    requestCaptured.add(req.url.toString())
                    respond(fixtureBody)
                }
            val client =
                com.code7.fandeck.data.wikidata.WikimediaClient(
                    engine,
                    "1.0",
                    StandardTestDispatcher(testScheduler),
                )
            val feed = BlueskyFeed(client, json)

            try {
                val result = feed.latest("@athlete.bsky.social")
                assertTrue(result.isSuccess)
                val posts = result.getOrNull()!!
                assertEquals(1, posts.size)
                assertEquals("Post text 2", posts[0].text)
                assertEquals("https://bsky.app/profile/athlete.bsky.social/post/3kpost000002", posts[0].url)
                assertEquals(20, posts[0].likeCount)

                assertEquals(1, requestCaptured.size)
                val url = requestCaptured[0]
                assertTrue("Request should contain actor parameter", url.contains("actor=athlete.bsky.social"))
                assertTrue("Request should contain limit parameter", url.contains("limit=20"))
                assertTrue("Request should contain filter parameter", url.contains("filter=posts_no_replies"))
            } finally {
                client.close()
            }
        }

    @Test
    fun latestWithBlankSpaceGivesFailure() =
        runTest {
            val engine = MockEngine { throw AssertionError("should not be called") }
            val client =
                com.code7.fandeck.data.wikidata.WikimediaClient(
                    engine,
                    "1.0",
                    StandardTestDispatcher(testScheduler),
                )
            val feed = BlueskyFeed(client, json)

            try {
                val result = feed.latest(" ")
                assertTrue(result.isFailure)
                assertTrue(result.exceptionOrNull() is IllegalArgumentException)
            } finally {
                client.close()
            }
        }

    @Test
    fun latestWithSpaceInHandleGivesFailure() =
        runTest {
            val engine = MockEngine { throw AssertionError("should not be called") }
            val client =
                com.code7.fandeck.data.wikidata.WikimediaClient(
                    engine,
                    "1.0",
                    StandardTestDispatcher(testScheduler),
                )
            val feed = BlueskyFeed(client, json)

            try {
                val result = feed.latest("a b")
                assertTrue(result.isFailure)
                assertTrue(result.exceptionOrNull() is IllegalArgumentException)
            } finally {
                client.close()
            }
        }

    @Test
    fun latestWithSlashInHandleGivesFailure() =
        runTest {
            val engine = MockEngine { throw AssertionError("should not be called") }
            val client =
                com.code7.fandeck.data.wikidata.WikimediaClient(
                    engine,
                    "1.0",
                    StandardTestDispatcher(testScheduler),
                )
            val feed = BlueskyFeed(client, json)

            try {
                val result = feed.latest("a/b")
                assertTrue(result.isFailure)
                assertTrue(result.exceptionOrNull() is IllegalArgumentException)
            } finally {
                client.close()
            }
        }

    @Test
    fun latestWith500GivesFailure() =
        runTest {
            val engine =
                MockEngine {
                    respond("", HttpStatusCode.ServiceUnavailable)
                }
            val client =
                com.code7.fandeck.data.wikidata.WikimediaClient(
                    engine,
                    "1.0",
                    StandardTestDispatcher(testScheduler),
                )
            val feed = BlueskyFeed(client, json)

            try {
                val result = feed.latest("athlete.bsky.social")
                assertTrue(result.isFailure)
            } finally {
                client.close()
            }
        }

    @Test
    fun latestWithNetworkErrorGivesFailure() =
        runTest {
            val engine = MockEngine { throw IOException("network error") }
            val client =
                com.code7.fandeck.data.wikidata.WikimediaClient(
                    engine,
                    "1.0",
                    StandardTestDispatcher(testScheduler),
                )
            val feed = BlueskyFeed(client, json)

            try {
                val result = feed.latest("athlete.bsky.social")
                assertTrue(result.isFailure)
            } finally {
                client.close()
            }
        }

    @Test
    fun oneMalformedItemDoesNotDropTheOthers() {
        val body =
            """
            {"feed":[
              {"post":"not an object"},
              {"post":{"uri":"at://did:plc:a/app.bsky.feed.post/3kgood","author":{"handle":"athlete.bsky.social"},
                       "record":{"text":"Kept"}}},
              {"post":{"uri":"at://did:plc:a/app.bsky.feed.post/3kbad","author":{"handle":"athlete.bsky.social"},
                       "record":{"text":42},"likeCount":"many"}}
            ]}
            """.trimIndent()

        val posts = BlueskyFeedParser.parse(body, "athlete.bsky.social", Json)

        assertEquals(listOf("Kept"), posts.map { it.text })
        assertEquals("", posts[0].createdAt)
        assertEquals(0, posts[0].likeCount)
    }

    @Test
    fun bodyThatIsAJsonArrayGivesEmptyListWithoutThrowing() {
        assertEquals(emptyList<Post>(), BlueskyFeedParser.parse("[]", "athlete.bsky.social", json))
    }

    @Test
    fun parsingDoesNotDependOnLenientJsonSettings() {
        val posts = BlueskyFeedParser.parse(fixtureBody, "athlete.bsky.social", Json)
        assertEquals(1, posts.size)
    }
}
