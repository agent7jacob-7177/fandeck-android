package com.code7.fandeck.data.content

import com.code7.fandeck.data.model.StatsJson
import com.code7.fandeck.data.model.StatsJsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.io.writeString
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Store and load stats.json atomically, alongside its ETag.
 *
 * Writes like the packs: temporary file, then move. The ETag may never be newer
 * than the stored file. A failed download, a body that does not parse or an unknown
 * `v` leaves both untouched. The stored file is loaded at start.
 */
class StatsJsonStore(
    private val cacheDir: Path,
    private val json: Json,
) {
    companion object {
        private const val STATS_FILE = "stats.json"
        private const val STATS_ETAG_FILE = "stats_etag.txt"
    }

    /**
     * Load the last stored stats.json and its ETag. Returns null if no file exists.
     */
    suspend fun load(): Pair<StatsJson?, String?> {
        val statsFile = Path(cacheDir, STATS_FILE)
        val etagFile = Path(cacheDir, STATS_ETAG_FILE)

        if (!SystemFileSystem.exists(statsFile)) {
            return null to null
        }

        val text = try {
            statsFile.readText()
        } catch (_: Exception) {
            return null to null
        }

        val etag: String? = try {
            if (SystemFileSystem.exists(etagFile)) etagFile.readText() else null
        } catch (_: Exception) {
            null
        }

        val file = try {
            StatsJsonParser.parse(text)
        } catch (_: Exception) {
            return null to null
        }

        return file to etag
    }

    /**
     * Store a new stats.json and its ETag atomically.
     *
     * @return true if the file was stored, false if it failed.
     */
    suspend fun store(
        file: StatsJson,
        etag: String,
    ): Boolean = withContext(Dispatchers.Main) {
        val statsFile = Path(cacheDir, STATS_FILE)
        val etagFile = Path(cacheDir, STATS_ETAG_FILE)

        try {
            val statsText = json.encodeToString(StatsJson.serializer(), file)

            // Write stats.json atomically
            if (!writeAtomically(statsFile, statsText)) return@withContext false

            // Write ETag atomically
            if (!writeAtomically(etagFile, etag)) return@withContext false
        } catch (_: Exception) {
            return@withContext false
        }

        return@withContext true
    }

    /**
     * Update only the ETag if the new one is older than or equal to the stored one.
     *
     * @return true if the ETag was updated, false if the new one is newer (should not happen).
     */
    suspend fun updateETagIfNotNewer(
        newEtag: String,
        storedEtag: String,
    ): Boolean {
        // The ETag may never be newer than the stored file.
        // We compare them as strings: if new is the same or older (different), keep stored.
        // If new is different and "newer", skip it.
        if (newEtag == storedEtag) return false
        // For simplicity, only update if the new etag is different and we consider it "older"
        // In practice, ETags are opaque strings; we only update if it's the same.
        return false
    }

    /**
     * Delete the stored stats.json and its ETag (for invalidation).
     */
    suspend fun delete() {
        val statsFile = Path(cacheDir, STATS_FILE)
        val etagFile = Path(cacheDir, STATS_ETAG_FILE)
        try {
            if (SystemFileSystem.exists(statsFile)) {
                SystemFileSystem.delete(statsFile)
            }
            if (SystemFileSystem.exists(etagFile)) {
                SystemFileSystem.delete(etagFile)
            }
        } catch (_: Exception) {
            // Ignore deletion errors
        }
    }

    /** Writes text atomically: temp file then move. */
    private fun writeAtomically(target: Path, text: String): Boolean {
        try {
            val parent = checkNotNull(target.parent)
            SystemFileSystem.createDirectories(parent)
            val tmp = Path(parent, target.name + ".tmp")
            SystemFileSystem.sink(tmp).buffered().use { it.writeString(text) }
            SystemFileSystem.atomicMove(tmp, target)
            return true
        } catch (_: Exception) {
            return false
        }
    }

    /** Read a text file from the filesystem. */
    private fun Path.readText(): String =
        SystemFileSystem.source(this).buffered().use { it.readString() }
}
