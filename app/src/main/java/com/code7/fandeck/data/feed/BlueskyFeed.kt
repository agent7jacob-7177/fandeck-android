package com.code7.fandeck.data.feed

import com.code7.fandeck.data.wikidata.WikimediaClient
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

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
 * Each item is read on its own, so one item with an unexpected shape never drops the others.
 * Reposts (items with a `reason`) and posts by another account are left out. Never throws.
 */
object BlueskyFeedParser {
    fun parse(
        body: String,
        handle: String,
        json: Json,
    ): List<Post> {
        val root =
            try {
                json.parseToJsonElement(body) as? JsonObject
            } catch (_: SerializationException) {
                null
            }
        val feed = root?.get("feed") as? JsonArray ?: return emptyList()
        return feed.mapNotNull { item -> (item as? JsonObject)?.let { toPost(it, handle) } }
    }

    private fun toPost(
        item: JsonObject,
        handle: String,
    ): Post? {
        val post = item["post"] as? JsonObject
        val author = (post?.get("author") as? JsonObject)?.string("handle")
        val record = post?.get("record") as? JsonObject
        val uri = post?.string("uri")
        val text = record?.string("text")
        val own = "reason" !in item && author.equals(handle, ignoreCase = true)
        val complete = author != null && uri != null && text != null
        return if (own && complete) {
            Post(
                url = "https://bsky.app/profile/$author/post/${uri.orEmpty().substringAfterLast('/')}",
                text = text.orEmpty(),
                createdAt = record?.string("createdAt").orEmpty(),
                likeCount = (post["likeCount"] as? JsonPrimitive)?.intOrNull ?: 0,
            )
        } else {
            null
        }
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
}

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
    private companion object {
        const val FEED_URL = "https://public.api.bsky.app/xrpc/app.bsky.feed.getAuthorFeed"
    }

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
        val actor = handle.trim().removePrefix("@")
        if (actor.isBlank() || actor.any { it == ' ' || it == '/' }) {
            return Result.failure(IllegalArgumentException("Not a Bluesky handle: $handle"))
        }
        val params = mapOf("actor" to actor, "limit" to limit.toString(), "filter" to "posts_no_replies")
        return client.get(FEED_URL, params).map { body -> BlueskyFeedParser.parse(body, actor, json) }
    }
}
