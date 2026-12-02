package com.code7.fandeck.data.feed

import com.code7.fandeck.data.wikidata.WikimediaClient
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/**
 * A single post from a Bluesky author feed.
 */
data class Post(
    val url: String,
    val text: String,
    val createdAt: String,
    val likeCount: Int,
)

/**
 * Parser for the Bluesky `app.bsky.feed.getAuthorFeed` response body.
 *
 * @param body raw JSON string from the API
 * @param handle the author handle to filter by (lowercase comparison)
 * @param json Json instance for parsing
 * @return list of [Post] items, never null; empty list on invalid input
 */
object BlueskyFeedParser {
    @Suppress("ReturnCount")
    fun parse(
        body: String,
        handle: String,
        json: Json,
    ): List<Post> {
        val element = runCatching { json.parseToJsonElement(body) }.getOrNull() ?: return emptyList()
        val feedArray =
            element.jsonObject["feed"]?.let {
                runCatching { json.decodeFromJsonElement<List<FeedItem>>(it) }.getOrNull()
            } ?: return emptyList()

        return feedArray.mapNotNull { item ->
            // Skip reposts (items with a reason member)
            if (item.reason != null) {
                return@mapNotNull null
            }

            val post = item.post ?: return@mapNotNull null

            // Skip items missing uri
            val uri = post.uri ?: return@mapNotNull null

            val author = post.author ?: return@mapNotNull null

            // Skip if author handle doesn't match (case-insensitive)
            if (!author.handle.equals(handle, ignoreCase = true)) {
                return@mapNotNull null
            }

            val record = post.record ?: return@mapNotNull null
            val text = record.text ?: return@mapNotNull null

            val rkey = uri.substringAfterLast("/")
            val postUrl = "https://bsky.app/profile/${author.handle}/post/$rkey"

            Post(
                url = postUrl,
                text = text,
                createdAt = record.createdAt,
                likeCount = post.likeCount ?: 0,
            )
        }
    }
}

@Serializable
private data class FeedItem(
    val post: FeedPost?,
    val reason: Reason?,
)

@Serializable
@Suppress("ConstructorParameterNaming")
private data class Reason(
    val `$type`: String,
)

@Serializable
private data class FeedPost(
    val uri: String?,
    val author: FeedAuthor?,
    val record: FeedRecord?,
    @SerialName("likeCount")
    val likeCount: Int? = 0,
)

@Serializable
private data class FeedAuthor(
    val handle: String,
)

@Serializable
private data class FeedRecord(
    val text: String?,
    @SerialName("createdAt")
    val createdAt: String,
)

/**
 * Fetches the latest posts from a Bluesky author's public feed.
 *
 * @param client HTTP client for making requests (WikimediaClient).
 * @param json Json instance for parsing responses.
 */
class BlueskyFeed(
    private val client: WikimediaClient,
    private val json: Json,
) {
    /**
     * Fetch the latest posts from the given handle.
     *
     * @param handle the Bluesky handle (with or without @ prefix)
     * @param limit maximum number of posts to return (default 20)
     * @return success with the list of [Post], or failure if validation fails or the request fails
     */
    suspend fun latest(
        handle: String,
        limit: Int = 20,
    ): Result<List<Post>> {
        val trimmed = handle.trim()
        val normalized = if (trimmed.startsWith("@")) trimmed.substring(1) else trimmed

        // Validate handle
        if (normalized.isBlank()) {
            return Result.failure(IllegalArgumentException("Handle is blank"))
        }
        if (normalized.contains(' ')) {
            return Result.failure(IllegalArgumentException("Handle contains a space"))
        }
        if (normalized.contains('/')) {
            return Result.failure(IllegalArgumentException("Handle contains a slash"))
        }

        val params =
            mapOf(
                "actor" to normalized,
                "limit" to limit.toString(),
                "filter" to "posts_no_replies",
            )

        val url = "https://public.api.bsky.app/xrpc/app.bsky.feed.getAuthorFeed"
        val bodyResult = client.get(url, params)

        return bodyResult.mapCatching { responseBody ->
            BlueskyFeedParser.parse(responseBody, normalized, json)
        }
    }
}
