package com.code7.fandeck.data.feed

import com.code7.fandeck.data.wikidata.WikimediaClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeFeedTest {
    private val fixtureXml =
        """<?xml version="1.0" encoding="UTF-8"?>
<feed xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns:media="http://search.yahoo.com/mrss/" xmlns="http://www.w3.org/2005/Atom">
 <link rel="self" href="http://www.youtube.com/feeds/videos.xml?channel_id=UCWJ2lWNubArHWmf3FIHbfcQ"/>
 <id>yt:channel:WJ2lWNubArHWmf3FIHbfcQ</id>
 <yt:channelId>WJ2lWNubArHWmf3FIHbfcQ</yt:channelId>
 <title>Channel title</title>
 <link rel="alternate" href="https://www.youtube.com/channel/UCWJ2lWNubArHWmf3FIHbfcQ"/>
 <author>
  <name>Channel name</name>
  <uri>https://www.youtube.com/channel/UCWJ2lWNubArHWmf3FIHbfcQ</uri>
 </author>
 <published>2005-11-21T01:20:33+00:00</published>
 <entry>
  <id>yt:video:QImHnGDXtf8</id>
  <yt:videoId>QImHnGDXtf8</yt:videoId>
  <yt:channelId>UCWJ2lWNubArHWmf3FIHbfcQ</yt:channelId>
  <title>Video title 1</title>
  <link rel="alternate" href="https://www.youtube.com/shorts/QImHnGDXtf8"/>
  <author>
   <name>Channel name</name>
   <uri>https://www.youtube.com/channel/UCWJ2lWNubArHWmf3FIHbfcQ</uri>
  </author>
  <published>2026-12-02T00:26:47+00:00</published>
  <updated>2026-12-02T00:26:54+00:00</updated>
  <media:group>
   <media:title>Video title 1</media:title>
   <media:content url="https://www.youtube.com/v/QImHnGDXtf8?version=3" type="application/x-shockwave-flash" width="640" height="390"/>
   <media:thumbnail url="https://i2.ytimg.com/vi/QImHnGDXtf8/hqdefault.jpg" width="480" height="360"/>
   <media:description>Description</media:description>
   <media:community>
    <media:starRating count="52" average="5.00" min="1" max="5"/>
    <media:statistics views="1235"/>
   </media:community>
  </media:group>
 </entry>
<entry>
  <id>yt:video:3J_KTCqA27c</id>
  <yt:videoId>3J_KTCqA27c</yt:videoId>
  <yt:channelId>UCWJ2lWNubArHWmf3FIHbfcQ</yt:channelId>
  <title>Video title 2</title>
  <link rel="alternate" href="https://www.youtube.com/watch?v=3J_KTCqA27c"/>
  <author>
   <name>Channel name</name>
   <uri>https://www.youtube.com/channel/UCWJ2lWNubArHWmf3FIHbfcQ</uri>
  </author>
  <published>2026-12-01T22:07:28+00:00</published>
  <updated>2026-12-01T23:33:37+00:00</updated>
  <media:group>
   <media:title>Video title 2</media:title>
   <media:content url="https://www.youtube.com/v/3J_KTCqA27c?version=3" type="application/x-shockwave-flash" width="640" height="390"/>
   <media:thumbnail url="https://i4.ytimg.com/vi/3J_KTCqA27c/hqdefault.jpg" width="480" height="360"/>
   <media:description>Description</media:description>
   <media:community>
    <media:starRating count="371" average="5.00" min="1" max="5"/>
    <media:statistics views="13370"/>
   </media:community>
  </media:group>
 </entry>
<entry>
  <id>yt:video:Pu_Paoqka7A</id>
  <yt:videoId>Pu_Paoqka7A</yt:videoId>
  <yt:channelId>UCWJ2lWNubArHWmf3FIHbfcQ</yt:channelId>
  <title>Video title 3</title>
  <link rel="alternate" href="https://www.youtube.com/watch?v=Pu_Paoqka7A"/>
  <author>
   <name>Channel name</name>
   <uri>https://www.youtube.com/channel/UCWJ2lWNubArHWmf3FIHbfcQ</uri>
  </author>
  <published>2026-12-01T21:56:11+00:00</published>
  <updated>2026-12-01T23:26:56+00:00</updated>
  <media:group>
   <media:title>Video title 3</media:title>
   <media:content url="https://www.youtube.com/v/Pu_Paoqka7A?version=3" type="application/x-shockwave-flash" width="640" height="390"/>
   <media:thumbnail url="https://i1.ytimg.com/vi/Pu_Paoqka7A/hqdefault.jpg" width="480" height="360"/>
   <media:description>Description</media:description>
   <media:community>
    <media:starRating count="67" average="5.00" min="1" max="5"/>
    <media:statistics views="5504"/>
   </media:community>
  </media:group>
 </entry>
</feed>
"""

    private val dispatcher = StandardTestDispatcher()

    @Test
    fun `parse fixture gives 3 videos in feed order`() {
        val videos = YouTubeFeedParser.parse(fixtureXml)
        assertEquals(3, videos.size)

        // First video
        assertEquals("QImHnGDXtf8", videos[0].id)
        assertEquals("Video title 1", videos[0].title)
        assertTrue("published should start with 20", videos[0].published.startsWith("20"))
        assertTrue("thumbnail should start with https://", videos[0].thumbnailUrl?.startsWith("https://") == true)

        // Second video
        assertEquals("3J_KTCqA27c", videos[1].id)
        assertEquals("Video title 2", videos[1].title)
        assertTrue(videos[1].published.startsWith("20"))
        assertTrue(videos[1].thumbnailUrl?.startsWith("https://") == true)

        // Third video
        assertEquals("Pu_Paoqka7A", videos[2].id)
        assertEquals("Video title 3", videos[2].title)
        assertTrue(videos[2].published.startsWith("20"))
        assertTrue(videos[2].thumbnailUrl?.startsWith("https://") == true)
    }

    @Test
    fun `watchUrl of first video is correct`() {
        val videos = YouTubeFeedParser.parse(fixtureXml)
        val expectedWatchUrl = "https://www.youtube.com/watch?v=${videos[0].id}"
        assertEquals(expectedWatchUrl, videos[0].watchUrl)
    }

    @Test
    fun `parse empty string returns empty list`() {
        val result = YouTubeFeedParser.parse("")
        assertEquals(emptyList<Video>(), result)
    }

    @Test
    fun `parse malformed xml returns empty list without throwing`() {
        val result = YouTubeFeedParser.parse("<feed><entry>")
        assertEquals(emptyList<Video>(), result)
    }

    @Test
    fun `entry without youtube videoId is skipped`() {
        val xml =
            """<?xml version="1.0" encoding="UTF-8"?>
<feed xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns:media="http://search.yahoo.com/mrss/" xmlns="http://www.w3.org/2005/Atom">
 <entry>
  <id>yt:video:NoVideoId</id>
  <title>Title without video id</title>
 </entry>
 <entry>
  <yt:videoId>ValidId123</yt:videoId>
  <title>Valid entry</title>
 </entry>
</feed>
"""
        val videos = YouTubeFeedParser.parse(xml)
        assertEquals(1, videos.size)
        assertEquals("ValidId123", videos[0].id)
        assertEquals("Valid entry", videos[0].title)
    }

    @Test
    fun `parse entry without videoId and without title is skipped`() {
        val result = YouTubeFeedParser.parse("<feed><entry><title>Only title</title></entry></feed>")
        assertEquals(0, result.size)
    }

    @Test
    fun `valid channel id fetches fixture and returns 3 videos`() =
        runTest(dispatcher) {
            var capturedUrl = ""
            val mockEngine =
                MockEngine { request ->
                    capturedUrl = request.url.toString()
                    respond(fixtureXml)
                }
            val client = WikimediaClient(mockEngine, "1.0", dispatcher)
            val feed = YouTubeFeed(client)

            val result = feed.latest("UCWJ2lWNubArHWmf3FIHbfcQ")
            assertTrue(result.isSuccess)
            val videos = result.getOrNull()
            assertEquals(3, videos?.size)
            assertTrue(capturedUrl.contains("channel_id=UCWJ2lWNubArHWmf3FIHbfcQ"))
            client.close()
        }

    @Test
    fun `invalid channel id gives failure with zero requests`() =
        runTest(dispatcher) {
            var requestCount = 0
            val mockEngine =
                MockEngine { _ ->
                    requestCount++
                    respond(fixtureXml)
                }
            val client = WikimediaClient(mockEngine, "1.0", dispatcher)
            val feed = YouTubeFeed(client)

            val result = feed.latest("abc")
            assertTrue(result.isFailure)
            assertEquals(0, requestCount)
            assertTrue(result.exceptionOrNull() is IllegalArgumentException)
            client.close()
        }

    @Test
    fun `404 gives failure`() =
        runTest(dispatcher) {
            val mockEngine =
                MockEngine { respond("", HttpStatusCode.NotFound) }
            val client = WikimediaClient(mockEngine, "1.0", dispatcher)
            val feed = YouTubeFeed(client)

            val result = feed.latest("UCWJ2lWNubArHWmf3FIHbfcQ")
            assertTrue(result.isFailure)
            client.close()
        }

    @Test
    fun brokenFeedKeepsTheEntriesReadBeforeTheBreak() {
        val xml =
            "<feed><entry><yt:videoId>abc123</yt:videoId><title>First</title>" +
                "<published>2026-01-01T00:00:00+00:00</published></entry><entry><title>Second"

        val videos = YouTubeFeedParser.parse(xml)

        assertEquals(listOf("abc123"), videos.map { it.id })
    }

    @Test
    fun feedWithADoctypeIsRefusedWithoutThrowing() {
        val xml =
            "<?xml version=\"1.0\"?><!DOCTYPE feed [<!ENTITY x SYSTEM \"file:///etc/hostname\">]>" +
                "<feed><entry><yt:videoId>abc123</yt:videoId><title>&x;</title></entry></feed>"

        assertEquals(emptyList<Video>(), YouTubeFeedParser.parse(xml))
    }
}
