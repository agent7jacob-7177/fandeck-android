package com.code7.fandeck.data.content

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/**
 * Reads raw content strings by path. Throws [IOException] when the path does not exist.
 */
fun interface ContentSource {
    suspend fun read(path: String): String
}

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

/**
 * Reads content from a directory on disk at `<dir>/<path>`.
 */
class FileContentSource(
    private val dir: File,
) : ContentSource {
    override suspend fun read(path: String): String =
        withContext(Dispatchers.IO) {
            val file = File(dir, path)
            if (!file.exists()) {
                throw IOException("File not found: $file")
            }
            file.readText(StandardCharsets.UTF_8)
        }
}
