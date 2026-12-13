package com.code7.fandeck.data.content

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first

/**
 * The content update an app start runs in the foreground (task 872). On iOS the daily
 * BGAppRefreshTask is the only other trigger, and iOS runs it a day or more after install, so a
 * downloaded-only pack such as World Cup 2026 would be missing until then. Android's
 * ContentUpdateWorker runs soon after the first start already, so only iOS calls this.
 *
 * Waits until the bundled content is loaded (an install must go over it, never under it) and the
 * device is online. Then it runs [update] up to [attempts] times, [retryDelayMs] apart, and if every
 * attempt fails it tries again the next time the device comes back online. Returns after the first
 * successful run. [ContentUpdater] only downloads packs newer than the installed ones, so a run per
 * app start costs one small index request when nothing changed.
 */
object LaunchContentUpdate {
    const val ATTEMPTS = 3
    const val RETRY_DELAY_MS = 30_000L

    suspend fun run(
        ready: Flow<Boolean>,
        online: Flow<Boolean>,
        update: suspend () -> UpdateResult,
        attempts: Int = ATTEMPTS,
        retryDelayMs: Long = RETRY_DELAY_MS,
    ) {
        ready.first { it }
        online
            .distinctUntilChanged()
            .filter { it }
            .first { tryUpdate(update, attempts, retryDelayMs) }
    }

    private suspend fun tryUpdate(
        update: suspend () -> UpdateResult,
        attempts: Int,
        retryDelayMs: Long,
    ): Boolean {
        repeat(attempts) { attempt ->
            if (attempt > 0) delay(retryDelayMs)
            if (!update().failed) return true
        }
        return false
    }
}
