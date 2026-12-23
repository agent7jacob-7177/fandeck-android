package com.code7.fandeck.data.content

import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.Pack
import com.code7.fandeck.data.model.PackRef
import com.code7.fandeck.data.model.SportPackRef
import com.code7.fandeck.data.wikidata.WikimediaClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Outcome of an on-demand [ContentUpdater.downloadSportPack] call. */
enum class SportPackDownload {
    Installed,
    AlreadyInstalled,
    Failed,
    Unknown,
}

/**
 * What one update run changed, and whether any step failed. [packsUpdated] lists sport ids,
 * [extraPacksUpdated] the `pack_id`s of extra packs, [sportPacksUpdated] the `pack_id`s of sport packs.
 * [failed] is also set by a failed sport pack, but that never holds back the index.
 */
data class UpdateResult(
    val indexUpdated: Boolean,
    val packsUpdated: List<String>,
    val failed: Boolean,
    val extraPacksUpdated: List<String> = emptyList(),
    val sportPacksUpdated: List<String> = emptyList(),
)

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
    private val followedSports: () -> Set<String>? = { null },
) {
    companion object {
        const val DEFAULT_BASE_URL = "https://agent7jacob-7177.github.io/fandeck-android/content/v1/"
    }

    private val sportPackMutex = Mutex()
    private val inFlightSportPacks = mutableMapOf<String, CompletableDeferred<SportPackDownload>>()
    private val sportInstallMutex = Mutex()

    private sealed interface SportPackPlan {
        data object Unknown : SportPackPlan

        data object AlreadyInstalled : SportPackPlan

        data class Follow(
            val deferred: CompletableDeferred<SportPackDownload>,
        ) : SportPackPlan

        data class Lead(
            val ref: SportPackRef,
            val deferred: CompletableDeferred<SportPackDownload>,
        ) : SportPackPlan
    }

    /**
     * Download and install a sport pack by [packId] from the currently loaded index.
     *
     * Concurrent calls for the same [packId] share a single network request. Cancellation is
     * rethrown without leaving a partial file on disk.
     */
    suspend fun downloadSportPack(packId: String): SportPackDownload {
        var result: SportPackDownload? = null
        while (result == null) {
            currentCoroutineContext().ensureActive()
            result =
                when (val plan = planSportPackDownload(packId)) {
                    SportPackPlan.Unknown -> {
                        SportPackDownload.Unknown
                    }

                    SportPackPlan.AlreadyInstalled -> {
                        SportPackDownload.AlreadyInstalled
                    }

                    is SportPackPlan.Follow -> {
                        try {
                            plan.deferred.await()
                        } catch (_: CancellationException) {
                            currentCoroutineContext().ensureActive()
                            null
                        }
                    }

                    is SportPackPlan.Lead -> {
                        runSportPackDownload(packId, plan.ref, plan.deferred)
                    }
                }
        }
        return result
    }

    /**
     * Download the index and any newer packs.
     *
     * Sport packs (DATA_FORMAT section 3) are fetched only for sports in [followedSports] (null means
     * all). Featured ones download when newer; a league pack only when it is already installed.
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

        // Step b2: the extra packs (DATA_FORMAT section 3), by pack_id, each against its own version.
        val (extrasUpdated, extrasFailed) = updateExtraPacks(remoteIndex)
        failed = failed || extrasFailed

        // Step b3: sport packs. A failure here is retried next run and never holds back the index.
        val (sportsUpdated, sportsFailed) = updateSportPacks(remoteIndex)

        // Step c: the index goes in last, and only when every newer soccer and extra pack went in. An
        // index that runs ahead of its packs would describe content the app does not have; the next run retries.
        if (!failed && remoteIndex != content.index.value) {
            indexUpdated = content.installIndex(indexText)
            failed = !indexUpdated
        }
        return UpdateResult(indexUpdated, packsUpdated, failed || sportsFailed, extrasUpdated, sportsUpdated)
    }

    /**
     * Downloads each newer sport pack of a followed sport: featured packs, and league packs that are
     * already installed. Returns the `pack_id`s installed, and whether any download failed.
     */
    private suspend fun updateSportPacks(remoteIndex: ContentIndex): Pair<List<String>, Boolean> {
        val installed = mutableListOf<String>()
        var failed = false
        val followed = followedSports()
        val due =
            remoteIndex.sportPacks
                .filter { it.usable && (followed == null || it.sport in followed) }
                .distinctBy { it.packId }
                .filter { ref ->
                    val have = content.sportPacks.value[ref.packId]
                    (ref.featured || have != null) && ref.packVersion > (have?.packVersion ?: 0)
                }
        for (ref in due) {
            if (installSportPack(ref)) installed += ref.packId else failed = true
        }
        return installed to failed
    }

    private suspend fun planSportPackDownload(packId: String): SportPackPlan =
        sportPackMutex.withLock {
            val ref =
                content.index.value
                    ?.sportPacks
                    ?.firstOrNull { it.usable && it.packId == packId }
            val installed = content.sportPacks.value[packId]
            when {
                ref == null -> {
                    SportPackPlan.Unknown
                }

                installed != null && installed.packVersion >= ref.packVersion -> {
                    SportPackPlan.AlreadyInstalled
                }

                else -> {
                    val existing = inFlightSportPacks[packId]
                    if (existing != null) {
                        SportPackPlan.Follow(existing)
                    } else {
                        val created = CompletableDeferred<SportPackDownload>()
                        inFlightSportPacks[packId] = created
                        SportPackPlan.Lead(ref, created)
                    }
                }
            }
        }

    private suspend fun runSportPackDownload(
        packId: String,
        ref: SportPackRef,
        deferred: CompletableDeferred<SportPackDownload>,
    ): SportPackDownload {
        var outcome: SportPackDownload? = null
        var cancelled: CancellationException? = null
        try {
            val result = if (installSportPack(ref)) SportPackDownload.Installed else SportPackDownload.Failed
            outcome = result
            return result
        } catch (e: CancellationException) {
            cancelled = e
            throw e
        } finally {
            withContext(NonCancellable) {
                sportPackMutex.withLock {
                    if (inFlightSportPacks[packId] === deferred) {
                        inFlightSportPacks.remove(packId)
                    }
                }
            }
            val cancelCause = cancelled
            if (cancelCause != null) {
                deferred.cancel(cancelCause)
            } else {
                deferred.complete(outcome ?: SportPackDownload.Failed)
            }
        }
    }

    private suspend fun installSportPack(ref: SportPackRef): Boolean {
        val text = downloadText("$baseUrl${ref.path}") ?: return false
        return sportInstallMutex.withLock {
            content.installSportPack(ref, text)
        }
    }

    /** Downloads and installs each newer extra pack; the `pack_id`s installed, and whether any failed. */
    private suspend fun updateExtraPacks(remoteIndex: ContentIndex): Pair<List<String>, Boolean> {
        val installed = mutableListOf<String>()
        var failed = false
        for (ref in remoteIndex.extraPacks.filter { it.usable }.distinctBy { it.packId }) {
            val installedVersion = content.extraPacks.value[ref.packId]?.packVersion ?: 0
            if (ref.packVersion <= installedVersion) continue
            val text = downloadText("$baseUrl${ref.path}")
            if (text != null && content.installExtraPack(ref, text)) installed += ref.packId else failed = true
        }
        return installed to failed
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
    private suspend fun downloadAndInstallPack(packRef: PackRef): PackInstallResult {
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
