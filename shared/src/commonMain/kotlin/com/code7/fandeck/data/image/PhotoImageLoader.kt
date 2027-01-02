package com.code7.fandeck.data.image

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.disk.DiskCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.UserAgent
import okio.Path

/**
 * The image loader for athlete photos (Coil's app-wide singleton, set up by the platform shell).
 *
 * Wikimedia answers `403 Please set a user-agent` to a request without one, so every photo request
 * carries the same FanDeck User-Agent as [com.code7.fandeck.data.wikidata.WikimediaClient] and, as
 * for the API, at most [MAX_REQUESTS_PER_HOST] requests per host are in flight ([photoHttpEngine];
 * docs/DATA_FORMAT.md section 8). Photos are kept in a disk cache so a dealt table shows them again
 * offline.
 */
object PhotoImageLoader {
    /** Requests in flight to one host, as for the Wikimedia API. */
    const val MAX_REQUESTS_PER_HOST = 3

    /** Disk cache size for photo thumbnails (about 600 of the 640-pixel-wide thumbnails). */
    const val DISK_CACHE_BYTES = 64L * 1024 * 1024

    /** Folder under the app's cache directory that holds the photo disk cache. */
    const val DISK_CACHE_DIR = "photo_cache"

    /** A client on [engine] that sets [userAgent] on every request. */
    fun httpClient(
        engine: HttpClientEngine,
        userAgent: String,
    ): HttpClient = HttpClient(engine) { install(UserAgent) { agent = userAgent } }

    /**
     * Builds the loader, its disk cache in [DISK_CACHE_DIR] under [cacheDir]; [configure] sets what
     * one platform needs on top.
     */
    fun build(
        context: PlatformContext,
        userAgent: String,
        cacheDir: Path,
        engine: HttpClientEngine = photoHttpEngine(),
        configure: ImageLoader.Builder.() -> Unit = {},
    ): ImageLoader {
        val client = httpClient(engine, userAgent)
        return ImageLoader
            .Builder(context)
            .components { add(KtorNetworkFetcherFactory(httpClient = { client })) }
            .diskCache {
                DiskCache
                    .Builder()
                    .directory(cacheDir / DISK_CACHE_DIR)
                    .maxSizeBytes(DISK_CACHE_BYTES)
                    .build()
            }.apply(configure)
            .build()
    }
}

/** The platform's HTTP engine with at most [PhotoImageLoader.MAX_REQUESTS_PER_HOST] requests per host. */
expect fun photoHttpEngine(): HttpClientEngine
