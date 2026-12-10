package com.code7.fandeck.data.content

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/**
 * Reads content from the APK assets directory at `assets/<root>/<path>`.
 */
class AssetContentSource(
    private val context: Context,
    private val root: String = "content",
) : ContentSource {
    override suspend fun read(path: String): String =
        withContext(Dispatchers.IO) {
            val assetPath = if (path.isEmpty()) root else "$root/$path"
            val stream = context.assets.open(assetPath)
            InputStreamReader(stream, StandardCharsets.UTF_8).use { it.readText() }
        }
}
