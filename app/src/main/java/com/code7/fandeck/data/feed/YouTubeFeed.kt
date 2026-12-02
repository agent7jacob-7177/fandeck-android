package com.code7.fandeck.data.feed

import com.code7.fandeck.data.wikidata.WikimediaClient
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.IOException
import javax.xml.parsers.ParserConfigurationException
import javax.xml.parsers.SAXParserFactory

/**
 * A YouTube video from a channel feed.
 */
data class Video(
    val id: String,
    val title: String,
    val published: String,
    val thumbnailUrl: String?,
) {
    /** The watch URL for this video. */
    val watchUrl: String
        get() = "https://www.youtube.com/watch?v=$id"
}

/**
 * SAX handler that collects video entries from a YouTube channel feed.
 */
private class FeedHandler {
    private var inEntry = false
    private var inPublished = false
    private var inTitle = false
    private var inVideoId = false
    private var inThumbnail = false
    private var videoId = ""
    private var title = ""
    private var published = ""
    private var thumbnailUrl: String? = null
    private val videos = mutableListOf<Video>()

    fun newEntry() {
        inEntry = true
        videoId = ""
        title = ""
        published = ""
        thumbnailUrl = null
    }

    fun endEntry() {
        if (videoId.isNotEmpty() && title.isNotEmpty()) {
            videos.add(Video(videoId, title, published, thumbnailUrl))
        }
        inEntry = false
    }

    val isEntryActive: Boolean
        get() = inEntry

    val result: List<Video>
        get() = videos.toList()

    fun characters(
        ch: CharArray,
        start: Int,
        length: Int,
    ) {
        val text = String(ch, start, length)
        if (inPublished) {
            published += text
        } else if (inTitle) {
            title += text
        } else if (inVideoId) {
            videoId += text
        } else if (inThumbnail) {
            thumbnailUrl = (thumbnailUrl ?: "") + text
        }
    }

    fun setVideoId(value: String) {
        videoId = value
    }

    fun setThumbnailUrl(value: String) {
        thumbnailUrl = value
    }

    fun resetAttributes() {
        inPublished = false
        inTitle = false
        inVideoId = false
        inThumbnail = false
    }

    fun setPublished(active: Boolean) {
        inPublished = active
    }

    fun setTitle(active: Boolean) {
        inTitle = active
    }

    fun setVideoIdActive(active: Boolean) {
        inVideoId = active
    }

    fun setThumbnail(active: Boolean) {
        inThumbnail = active
    }

    companion object {
        private val FEED_STATE_ELEMENTS = setOf("published", "title", "media:thumbnail")

        fun isFeedStateElement(name: String): Boolean = name in FEED_STATE_ELEMENTS
    }
}

/**
 * Parses a YouTube channel feed XML string into a list of [Video]s.
 *
 * Malformed XML returns whatever entries have been parsed so far, or an empty list;
 * it never throws.
 */
object YouTubeFeedParser {
    /**
     * Parse [xml] into a list of [Video]s. Never throws.
     */
    fun parse(xml: String): List<Video> {
        if (xml.isEmpty()) return emptyList()
        val handler = FeedHandler()
        return try {
            val factory = SAXParserFactory.newInstance()
            factory.isNamespaceAware = false
            hardenAgainstExternalEntities(factory)
            val parser = factory.newSAXParser()
            val inputSource = InputSource(java.io.StringReader(xml))
            parser.parse(
                inputSource,
                object : DefaultHandler() {
                    override fun startElement(
                        uri: String,
                        localName: String,
                        qName: String,
                        attributes: org.xml.sax.Attributes,
                    ) {
                        if (qName == "entry") {
                            handler.newEntry()
                        } else if (handler.isEntryActive) {
                            when (qName) {
                                "yt:videoId" -> {
                                    handler.setVideoIdActive(true)
                                }

                                "published" -> {
                                    handler.resetAttributes()
                                    handler.setPublished(true)
                                }

                                "title" -> {
                                    handler.resetAttributes()
                                    handler.setTitle(true)
                                }

                                "media:thumbnail" -> {
                                    val url = attributes.getValue("url")
                                    if (url != null) {
                                        handler.setThumbnailUrl(url)
                                        handler.setThumbnail(true)
                                    }
                                }
                            }
                        }
                    }

                    override fun endElement(
                        uri: String,
                        localName: String,
                        qName: String,
                    ) {
                        if (qName == "entry") {
                            handler.endEntry()
                        } else if (handler.isEntryActive && FeedHandler.isFeedStateElement(qName)) {
                            handler.resetAttributes()
                        } else if (handler.isEntryActive && qName == "yt:videoId") {
                            handler.resetAttributes()
                        }
                    }

                    override fun characters(
                        ch: CharArray,
                        start: Int,
                        length: Int,
                    ) {
                        handler.characters(ch, start, length)
                    }
                },
            )
            handler.result
        } catch (_: SAXException) {
            handler.result
        } catch (_: IOException) {
            handler.result
        } catch (_: ParserConfigurationException) {
            emptyList()
        }
    }

    /**
     * A feed never needs a DOCTYPE or external entities. Not every parser knows these switches
     * (Android's does not resolve external entities at all), so an unknown one is skipped.
     */
    private fun hardenAgainstExternalEntities(factory: SAXParserFactory) {
        val switches =
            mapOf(
                "http://apache.org/xml/features/disallow-doctype-decl" to true,
                "http://xml.org/sax/features/external-general-entities" to false,
                "http://xml.org/sax/features/external-parameter-entities" to false,
            )
        switches.forEach { (feature, value) -> setFeatureIfKnown(factory, feature, value) }
    }

    private fun setFeatureIfKnown(
        factory: SAXParserFactory,
        feature: String,
        value: Boolean,
    ) {
        try {
            factory.setFeature(feature, value)
        } catch (_: SAXException) {
            return
        } catch (_: ParserConfigurationException) {
            return
        }
    }
}

/**
 * Fetches the latest videos from a YouTube channel feed.
 *
 * @param client Wikimedia HTTP client used for the request.
 */
class YouTubeFeed(
    private val client: WikimediaClient,
) {
    /**
     * Fetch the latest videos from the channel identified by [channelId].
     *
     * @return success with the video list, or failure if the channel id is
     *   invalid, the request fails, or parsing fails.
     */
    suspend fun latest(channelId: String): Result<List<Video>> {
        val channelPattern = "^UC[A-Za-z0-9_-]{22}$".toRegex()
        if (!channelPattern.matches(channelId)) {
            return Result.failure(IllegalArgumentException("Invalid channel id: $channelId"))
        }
        val url = "https://www.youtube.com/feeds/videos.xml?channel_id=$channelId"
        val response = client.get(url)
        return response.map { YouTubeFeedParser.parse(it) }
    }
}
