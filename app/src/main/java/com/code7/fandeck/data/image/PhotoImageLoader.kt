package com.code7.fandeck.data.image

import android.content.Context
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.code7.fandeck.data.wikidata.fanDeckUserAgent
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.io.File

/**
 * The image loader for athlete photos (Coil's app-wide singleton, set up by `FanDeckApp`).
 *
 * Wikimedia answers `403 Please set a user-agent` to a request without one, which is what Coil's
 * default OkHttp client sends, so every photo request carries the same FanDeck User-Agent as
 * [com.code7.fandeck.data.wikidata.WikimediaClient] and, as for the API, at most
 * [MAX_REQUESTS_PER_HOST] requests per host are in flight (docs/DATA_FORMAT.md section 8).
 * Photos are kept in a disk cache so a dealt table shows them again offline.
 */
object PhotoImageLoader {
    /** Requests in flight to one host, as for the Wikimedia API. */
    const val MAX_REQUESTS_PER_HOST = 3

    /** Disk cache size for photo thumbnails (about 600 of the 640-pixel-wide thumbnails). */
    const val DISK_CACHE_BYTES = 64L * 1024 * 1024

    /** Folder under the app's cache directory that holds the photo disk cache. */
    const val DISK_CACHE_DIR = "photo_cache"

    /** An OkHttp client that sets [userAgent] on every request. */
    fun httpClient(userAgent: String): OkHttpClient =
        OkHttpClient
            .Builder()
            .dispatcher(Dispatcher().apply { maxRequestsPerHost = MAX_REQUESTS_PER_HOST })
            .addInterceptor { chain ->
                chain.proceed(
                    chain
                        .request()
                        .newBuilder()
                        .header("User-Agent", userAgent)
                        .build(),
                )
            }.build()

    /** Builds the loader; [cacheDir] defaults to the app's cache directory. */
    fun create(
        context: Context,
        userAgent: String,
        cacheDir: File = context.cacheDir,
    ): ImageLoader {
        val client = httpClient(userAgent)
        return ImageLoader
            .Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
            .diskCache {
                DiskCache
                    .Builder()
                    .directory(File(cacheDir, DISK_CACHE_DIR).toOkioPath())
                    .maxSizeBytes(DISK_CACHE_BYTES)
                    .build()
            }.build()
    }
}
