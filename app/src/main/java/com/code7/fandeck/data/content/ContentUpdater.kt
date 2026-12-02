package com.code7.fandeck.data.content

import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.Pack
import com.code7.fandeck.data.wikidata.WikimediaClient
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

/**
 * Downloads the latest content index and packs from the published server.
 *
 * Compares the remote index and pack versions with what is installed.
 * Installs newer packs first, then the index. Never throws to callers
 * except for [CancellationException], which is rethrown.
 */
class ContentUpdater(
    private val client: WikimediaClient,
    private val content: ContentRepository,
    private val json: Json,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    companion object {
        const val DEFAULT_BASE_URL = "https://agent7jacob-7177.github.io/fandeck-android/content/v1/"
    }

    /**
     * Result of an update cycle.
     */
    data class UpdateResult(
        val indexUpdated: Boolean,
        val packsUpdated: List<String>,
        val failed: Boolean,
    )

    /**
     * Download the index and any newer packs.
     *
     * @return the result describing what changed and whether any step failed.
     */
    suspend fun update(): UpdateResult {
        var failed = false
        val packsUpdated = mutableListOf<String>()
        var indexUpdated = false

        // Step a: download and parse index
        val indexText = downloadText("${baseUrl}index.json")
        val remoteIndex = indexText?.let { parseOrNull<ContentIndex>(it) }
        if (remoteIndex == null) {
            return UpdateResult(false, emptyList(), failed = true)
        }

        // Step b: download and install newer packs
        for (packRef in remoteIndex.packs) {
            val installedVersion = content.packs.value[packRef.sport]?.packVersion ?: 0
            if (packRef.packVersion <= installedVersion) continue

            val result = downloadAndInstallPack(packRef)
            failed = failed || result.failed
            if (result.installed) {
                packsUpdated.add(packRef.sport)
            }
        }

        // Step c: install the index after packs, but only if it differs from installed
        val installedIndex = content.index.value
        if (remoteIndex != installedIndex) {
            indexUpdated = content.installIndex(indexText)
            if (indexUpdated != true) {
                failed = true
            }
        }

        return UpdateResult(indexUpdated, packsUpdated, failed)
    }

    /** Parse [text] as [T], returning null on failure. */
    private inline fun <reified T> parseOrNull(text: String): T? =
        try {
            json.decodeFromString<T>(text)
        } catch (_: Exception) {
            null
        }

    /** Result of downloading and installing a single pack. */
    private data class PackInstallResult(
        val installed: Boolean,
        val failed: Boolean,
    )

    /**
     * Download a pack from the server, parse it, and install it.
     *
     * @return a result indicating whether the pack was installed and whether any step failed.
     */
    private suspend fun downloadAndInstallPack(packRef: com.code7.fandeck.data.model.PackRef): PackInstallResult {
        val packText = downloadText("$baseUrl${packRef.path}")
        val pack = packText?.let { parseOrNull<Pack>(it) }
        if (pack == null || pack.athletes.isEmpty()) {
            return PackInstallResult(false, true)
        }

        val installed = content.installPack(packRef.sport, packText)
        return PackInstallResult(installed, !installed)
    }

    /**
     * GET [url] through the WikimediaClient. Returns the body text on success, null on failure.
     */
    private suspend fun downloadText(url: String): String? =
        try {
            val result = client.get(url)
            if (result.isSuccess) result.getOrNull() else null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
}
