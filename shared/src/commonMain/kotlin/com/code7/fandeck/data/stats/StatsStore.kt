package com.code7.fandeck.data.stats

import com.code7.fandeck.data.content.readText
import com.code7.fandeck.data.content.writeAtomically
import kotlinx.io.IOException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.serialization.json.Json

/** The last good file and the `ETag` it came with. */
data class StoredStats(
    val file: StatsFile,
    val etag: String?,
)

/**
 * Keeps the last good `stats.json` in the content cache directory. The `ETag` is the first line of the
 * same file as the body, so one move replaces both and the `ETag` is never newer than the stored numbers.
 * Blocking file IO: call it off the main thread.
 */
internal class StatsStore(
    cacheDir: Path,
    private val json: Json,
) {
    private val target = Path(cacheDir, FILE_NAME)

    /** The stored file, or null when there is none or it does not parse (then no `ETag` is sent either). */
    fun read(): StoredStats? {
        val text =
            try {
                if (SystemFileSystem.exists(target)) target.readText() else null
            } catch (_: IOException) {
                null
            }
        return text?.let { stored(it.substringAfter('\n', ""), it.substringBefore('\n').ifEmpty { null }) }
    }

    /** Stores [body] with [etag]; null, changing nothing, when [body] is not a good file or cannot be written. */
    fun write(
        body: String,
        etag: String?,
    ): StoredStats? = stored(body, etag)?.takeIf { writeAtomically(target, "${etag.orEmpty()}\n$body") }

    private fun stored(
        body: String,
        etag: String?,
    ): StoredStats? = StatsFile.parse(body, json)?.let { StoredStats(it, etag) }

    private companion object {
        /** An `ETag` line followed by the body, so not `.json`. */
        const val FILE_NAME = "stats.cache"
    }
}
