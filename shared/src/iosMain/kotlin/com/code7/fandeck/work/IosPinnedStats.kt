package com.code7.fandeck.work

import com.code7.fandeck.AppContainer
import com.code7.fandeck.data.content.packAthlete
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** iOS's [PinnedStatsCheck], for the background refresh and the baseline of a new alert. */
internal object IosPinnedStats {
    // Both can run at once; one after the other, the second sees the new snapshots and does not alert again.
    private val mutex = Mutex()

    /** Runs the check; false when it has to be tried again. */
    suspend fun check(container: AppContainer): Boolean =
        mutex.withLock {
            PinnedStatsCheck(
                container.userRepository,
                container.wikidataApi,
                {
                    container.contentRepository.index.value
                        ?.sports
                        .orEmpty()
                },
                IosPinNotifier::create,
                iosMorningAlerts(container),
                container.contentRepository::packAthlete,
                { container.settingsRepository.followedSports.first() },
                { container.contentRepository.stats.value },
            ).run()
        }
}
