package com.code7.fandeck.data.content

import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.Pack
import com.code7.fandeck.data.model.PackRef
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.IOException

/**
 * Manages loading, caching, and installing content index and packs.
 */
class ContentRepository(
    private val bundled: ContentSource,
    private val cacheDir: File,
    private val json: Json,
    private val io: CoroutineDispatcher,
) {
    private val _index = MutableStateFlow<ContentIndex?>(null)
    val index: StateFlow<ContentIndex?> = _index

    private val _packs = MutableStateFlow<Map<String, Pack>>(emptyMap())
    val packs: StateFlow<Map<String, Pack>> = _packs

    /**
     * Load the index and all packs. Never throws for bad or missing files.
     */
    suspend fun load() =
        withContext(io) {
            val indexJson = loadIndexJson()
            val contentIndex = json.decodeFromString<ContentIndex>(indexJson)
            _index.value = contentIndex

            val packsMap = mutableMapOf<String, Pack>()
            for (packRef in contentIndex.packs) {
                val pack = loadPack(packRef)
                if (pack != null) {
                    packsMap[packRef.sport] = pack
                }
            }
            _packs.value = packsMap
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

            try {
                val tmpFile = File(cacheDir, "index.json.tmp")
                val destFile = File(cacheDir, "index.json")
                tmpFile.writeJson(parsed, json)
                tmpFile.renameTo(destFile)
                _index.value = parsed
                return@withContext true
            } catch (_: Exception) {
                return@withContext false
            }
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

            val sportDir = File(cacheDir, sport)
            sportDir.mkdirs()
            val tmpFile = File(sportDir, "pack.json.tmp")
            val destFile = File(sportDir, "pack.json")
            tmpFile.writeJson(parsed, json)
            tmpFile.renameTo(destFile)

            val newPacks = _packs.value.toMutableMap()
            newPacks[sport] = parsed
            _packs.value = newPacks
            return@withContext true
        }

    /**
     * Find a featured athlete by id across all loaded packs.
     */
    fun featured(id: String): com.code7.fandeck.data.model.Athlete? {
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
    fun sport(id: String): com.code7.fandeck.data.model.SportConfig? {
        val idx = _index.value ?: return null
        return idx.sports.find { it.id == id }
    }

    // ── Internal helpers ──

    private suspend fun loadIndexJson(): String {
        val cachedFile = File(cacheDir, "index.json")
        if (cachedFile.exists()) {
            try {
                val cachedText = cachedFile.readText()
                json.decodeFromString<ContentIndex>(cachedText)
                return cachedText
            } catch (_: Exception) {
                // Fall through to bundled
            }
        }
        return bundled.read("index.json")
    }

    private suspend fun loadPack(packRef: PackRef): Pack? {
        val sportDir = File(cacheDir, packRef.sport)
        val cachedFile = File(sportDir, "pack.json")

        val bundledText =
            try {
                bundled.read(packRef.path)
            } catch (_: IOException) {
                null
            }

        val cachedText =
            try {
                if (cachedFile.exists()) cachedFile.readText() else null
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

/**
 * Write a serializable object as JSON to a file atomically.
 */
private fun File.writeJson(
    value: Any,
    json: Json,
) {
    val element =
        when (value) {
            is ContentIndex -> json.encodeToJsonElement(value)
            is Pack -> json.encodeToJsonElement(value)
            else -> throw IllegalArgumentException("Unsupported type: ${value::class}")
        }
    writeText(json.encodeToString(JsonElement.serializer(), element))
}
