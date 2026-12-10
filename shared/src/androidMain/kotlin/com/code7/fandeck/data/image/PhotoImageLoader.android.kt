package com.code7.fandeck.data.image

import android.content.Context
import coil3.ImageLoader
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.io.File

/** The OkHttp client under [photoHttpEngine]: at most [PhotoImageLoader.MAX_REQUESTS_PER_HOST] per host. */
internal fun photoOkHttpClient(): OkHttpClient =
    OkHttpClient
        .Builder()
        .dispatcher(Dispatcher().apply { maxRequestsPerHost = PhotoImageLoader.MAX_REQUESTS_PER_HOST })
        .build()

actual fun photoHttpEngine(): HttpClientEngine = OkHttp.create { preconfigured = photoOkHttpClient() }

/** Builds the loader; [cacheDir] defaults to the app's cache directory. */
fun PhotoImageLoader.create(
    context: Context,
    userAgent: String,
    cacheDir: File = context.cacheDir,
): ImageLoader = build(context, userAgent, cacheDir.toOkioPath())
