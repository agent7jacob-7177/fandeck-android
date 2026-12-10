package com.code7.fandeck.data.content

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.ExtraPackRef
import com.code7.fandeck.data.model.Pack
import com.code7.fandeck.data.model.PackRef
import com.code7.fandeck.data.model.SportConfig
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.writeString
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** The directory under the cache that holds the extra packs, one `<pack_id>.json` each. */
private const val EXTRAS = "extra"

/**
 * Manages loading, caching, and installing content index and packs, featured and extra.
 */
class ContentRepository(
    private val bundled: ContentSource,
    private val cacheDir: Path,
    private val json: Json,
    private val io: CoroutineDispatcher,
) {
    private val _index = MutableStateFlow<ContentIndex?>(null)
    val index: StateFlow<ContentIndex?> = _index

    private val _packs = MutableStateFlow<Map<String, Pack>>(emptyMap())
    val packs: StateFlow<Map<String, Pack>> = _packs

    private val _extraPacks = MutableStateFlow<Map<String, Pack>>(emptyMap())

    /** The installed extra packs (DATA_FORMAT section 3, `extra_packs`), keyed by `pack_id`. */
    val extraPacks: StateFlow<Map<String, Pack>> = _extraPacks

    /**
     * Load the index and all packs. Never throws for bad or missing files.
     */
    suspend fun load() =
        withContext(io) {
            val contentIndex = loadIndex() ?: return@withContext
            _index.value = contentIndex

            val packsMap = mutableMapOf<String, Pack>()
            for (packRef in contentIndex.packs) {
                val pack = loadPack(packRef)
                if (pack != null) {
                    packsMap[packRef.sport] = pack
                }
            }
            _packs.value = packsMap

            // Extra packs: the cached copy, or the bundled seed when the entry says there is one; the
            // higher version wins. One the index does not list is not loaded.
            val extras = mutableMapOf<String, Pack>()
            for (ref in contentIndex.extraPacks.filter { it.usable }.distinctBy { it.packId }) {
                val file = extraFile(cacheDir, ref)
                val cached =
                    parseOrNull<Pack>(readOrNull { if (SystemFileSystem.exists(file)) file.readText() else null })
                val seed = if (ref.bundled) parseOrNull<Pack>(readOrNull { bundled.read(ref.path) }) else null
                listOfNotNull(cached, seed)
                    .filter { it.fits(ref) }
                    .maxByOrNull { it.packVersion }
                    ?.let { extras[ref.packId] = it }
            }
            _extraPacks.value = extras
        }

    /**
     * Install a new index from raw JSON. Writes atomically; emits on success.
     * Returns false and changes nothing when it does not parse.
     */
    suspend fun installIndex(raw: String): Boolean =
        withContext(io) {
            val parsed =
                try {
                    json.decodeFromString<ContentIndex>(raw)
                } catch (_: Exception) {
                    return@withContext false
                }

            if (!writeAtomically(Path(cacheDir, "index.json"), raw)) return@withContext false
            _index.value = parsed
            true
        }

    /**
     * Install a new pack for a sport. Requires matching sport id, non-empty athletes,
     * and higher pack_version than installed. Writes atomically; emits on success.
     */
    suspend fun installPack(
        sport: String,
        raw: String,
    ): Boolean =
        withContext(io) {
            val parsed =
                try {
                    json.decodeFromString<Pack>(raw)
                } catch (_: Exception) {
                    return@withContext false
                }

            if (parsed.sport != sport) return@withContext false
            if (parsed.athletes.isEmpty()) return@withContext false

            val currentPack = _packs.value[sport]
            if (currentPack != null && parsed.packVersion <= currentPack.packVersion) {
                return@withContext false
            }

            if (!writeAtomically(Path(cacheDir, sport, "pack.json"), raw)) return@withContext false

            val newPacks = _packs.value.toMutableMap()
            newPacks[sport] = parsed
            _packs.value = newPacks
            return@withContext true
        }

    /**
     * Install a downloaded extra pack for index entry [ref] (DATA_FORMAT section 3): it must parse,
     * carry [ref]'s `pack_id` and sport, have athletes, and a higher `pack_version` than the installed
     * copy. Written as downloaded to `extra/<pack_id>.json`; on any failure the last good copy stays.
     */
    suspend fun installExtraPack(
        ref: ExtraPackRef,
        raw: String,
    ): Boolean =
        withContext(io) {
            if (!ref.usable) return@withContext false
            val parsed = parseOrNull<Pack>(raw)?.takeIf { it.fits(ref) } ?: return@withContext false
            val installed = _extraPacks.value[ref.packId]
            if (installed != null && parsed.packVersion <= installed.packVersion) return@withContext false
            if (!writeAtomically(extraFile(cacheDir, ref), raw)) return@withContext false
            _extraPacks.value += ref.packId to parsed
            true
        }

    /**
     * Find a featured athlete by id across all loaded packs.
     */
    fun featured(id: String): Athlete? {
        for (pack in _packs.value.values) {
            for (athlete in pack.athletes) {
                if (athlete.id == id) return athlete
            }
        }
        return null
    }

    /**
     * Get the SportConfig for a sport id from the loaded index.
     */
    fun sport(id: String): SportConfig? {
        val idx = _index.value ?: return null
        return idx.sports.find { it.id == id }
    }

    // ── Internal helpers ──

    /** The cached index when it parses, else the bundled one; null when neither can be read. */
    private suspend fun loadIndex(): ContentIndex? {
        val cached = parseOrNull<ContentIndex>(readOrNull { Path(cacheDir, "index.json").readText() })
        return cached ?: parseOrNull<ContentIndex>(readOrNull { bundled.read("index.json") })
    }

    private inline fun <reified T> parseOrNull(text: String?): T? =
        try {
            text?.let { json.decodeFromString<T>(it) }
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    /** Writes the downloaded text as it came, so fields this version does not know are kept. */
    private fun writeAtomically(
        target: Path,
        text: String,
    ): Boolean =
        try {
            val parent = checkNotNull(target.parent)
            SystemFileSystem.createDirectories(parent)
            val tmp = Path(parent, target.name + ".tmp")
            SystemFileSystem.sink(tmp).buffered().use { it.writeString(text) }
            SystemFileSystem.atomicMove(tmp, target)
            true
        } catch (_: IOException) {
            false
        }

    private suspend fun loadPack(packRef: PackRef): Pack? {
        val cachedFile = Path(cacheDir, packRef.sport, "pack.json")

        val bundledText =
            try {
                bundled.read(packRef.path)
            } catch (_: IOException) {
                null
            }

        val cachedText =
            try {
                if (SystemFileSystem.exists(cachedFile)) cachedFile.readText() else null
            } catch (_: Exception) {
                null
            }

        val bundledPack =
            bundledText?.let {
                try {
                    json.decodeFromString<Pack>(it)
                } catch (_: Exception) {
                    null
                }
            }

        val cachedPack =
            cachedText?.let {
                try {
                    json.decodeFromString<Pack>(it)
                } catch (_: Exception) {
                    null
                }
            }

        return when {
            bundledPack != null && cachedPack != null -> {
                if (cachedPack.packVersion > bundledPack.packVersion) cachedPack else bundledPack
            }

            cachedPack != null -> {
                cachedPack
            }

            bundledPack != null -> {
                bundledPack
            }

            else -> {
                null
            }
        }
    }
}

/** Every pack athlete once, featured and extra, the featured copy winning ([PackMerge.athletes]). */
fun ContentRepository.athletes(): List<Athlete> = PackMerge.athletes(packs.value.values, extraPacks.value)

/** The pack athlete with [id]: featured first, then the extra packs; null when no pack has it. */
fun ContentRepository.packAthlete(id: String): Athlete? = PackMerge.athlete(id, packs.value.values, extraPacks.value)

private suspend fun readOrNull(read: suspend () -> String?): String? =
    try {
        read()
    } catch (_: IOException) {
        null
    }

private fun extraFile(
    cacheDir: Path,
    ref: ExtraPackRef,
) = Path(cacheDir, EXTRAS, "${ref.packId}.json")

/** Whether a parsed extra pack is the one [ref] describes, with athletes to deal. */
private fun Pack.fits(ref: ExtraPackRef): Boolean = packId == ref.packId && sport == ref.sport && athletes.isNotEmpty()
