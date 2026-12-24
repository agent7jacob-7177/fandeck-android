package com.code7.fandeck.work

import com.code7.fandeck.data.user.Pin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold

/**
 * Takes a new alert's baseline right away (task 1639): runs the pinned stats check when a pin with
 * alerts on has no snapshot, so the next daily check can already alert. Android does the same with a
 * one-off job (`PinnedStatsSchedule`), so only iOS calls this.
 *
 * Waits until the content is loaded, then follows the pins for as long as the caller's scope lives.
 * A pin waits while it has alerts on, no snapshot and a followed sport. When one starts waiting and
 * the device is online, [run]'s `check` runs up to `attempts` times, `retryDelayMs` apart. If all
 * fail, it runs again when the device comes back online or another pin starts waiting. A successful
 * check is not repeated for the pins it covered, even those it left without a snapshot (Wikidata has
 * no item), until they stop waiting and start again.
 */
object PinnedBaseline {
    const val ATTEMPTS = 3
    const val RETRY_DELAY_MS = 30_000L

    suspend fun run(
        ready: Flow<Boolean>,
        online: Flow<Boolean>,
        pins: Flow<List<Pin>>,
        followed: Flow<Set<String>>,
        check: suspend () -> Boolean,
        attempts: Int = ATTEMPTS,
        retryDelayMs: Long = RETRY_DELAY_MS,
    ) {
        ready.first { it }
        var checked = emptySet<Any>()
        var gaveUp: State? = null
        // Conflated: pins added while a check runs are seen together once it is done.
        combine(connections(online), waiting(pins, followed), ::State)
            .conflate()
            .collect { state ->
                val pending = state.waiting - checked
                val failedBefore =
                    gaveUp?.let { it.connection == state.connection && it.waiting.containsAll(pending) } == true
                if (state.connection != null && pending.isNotEmpty() && !failedBefore) {
                    val succeeded = tryCheck(check, attempts, retryDelayMs)
                    if (succeeded) checked = state.waiting
                    gaveUp = state.takeUnless { succeeded }
                }
            }
    }

    /** [connection] numbers the times the device came online (null while offline). */
    private data class State(
        val connection: Int?,
        val waiting: Set<Any>,
    )

    private fun connections(online: Flow<Boolean>): Flow<Int?> =
        online
            .distinctUntilChanged()
            .runningFold(0 to false) { (count, _), up -> (if (up) count + 1 else count) to up }
            .map { (count, up) -> count.takeIf { up } }

    // One token per wait: a pin that stops waiting and starts again gets a new one.
    private fun waiting(
        pins: Flow<List<Pin>>,
        followed: Flow<Set<String>>,
    ): Flow<Set<Any>> =
        combine(pins, followed) { list, sports ->
            list
                .filter { it.notify && it.snapshot == null && it.sport in sports }
                .mapTo(mutableSetOf()) { it.athleteId }
        }.distinctUntilChanged()
            .runningFold(emptyMap<String, Any>()) { last, ids -> ids.associateWith { last[it] ?: Any() } }
            .map { it.values.toSet() }

    private suspend fun tryCheck(
        check: suspend () -> Boolean,
        attempts: Int,
        retryDelayMs: Long,
    ): Boolean {
        repeat(attempts) { attempt ->
            if (attempt > 0) delay(retryDelayMs)
            if (check()) return true
        }
        return false
    }
}
