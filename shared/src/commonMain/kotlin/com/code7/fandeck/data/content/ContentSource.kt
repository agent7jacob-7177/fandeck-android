package com.code7.fandeck.data.content

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString

/**
 * Reads raw content strings by path. Throws [IOException] when the path does not exist.
 */
fun interface ContentSource {
    suspend fun read(path: String): String
}

/**
 * Reads content from a directory on disk at `<dir>/<path>`.
 */
class FileContentSource(
    private val dir: Path,
) : ContentSource {
    override suspend fun read(path: String): String =
        withContext(Dispatchers.IO) {
            val file = Path(dir, path)
            if (!SystemFileSystem.exists(file)) {
                throw IOException("File not found: $file")
            }
            file.readText()
        }
}

/** The file's text as UTF-8. Throws [IOException] when it cannot be read. */
internal fun Path.readText(): String = SystemFileSystem.source(this).buffered().use { it.readString() }
