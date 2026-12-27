package com.code7.fandeck.work

import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.code7.fandeck.data.stats.StatsUpdater
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlin.time.Duration

/**
 * The jobs of the near-real-time check. [WORK_NAME] is a chain of one-off jobs: each run books the next
 * one after the file's `max-age`. A process killed during a run has WorkManager run it again, a run
 * never fails, and every start of the app's process starts a chain that has ended for any other reason.
 * The names are stored on installed phones: do not change them.
 */
object StatsCheckSchedule {
    const val WORK_NAME = "stats-check"
    const val MORNING_WORK_NAME = "pinned-alerts-morning"

    /**
     * Keeps a chain going exactly while [wanted]. A new one starts at a random offset within the
     * shortest interval, so phones do not all ask at once. Never returns for a live flow.
     */
    suspend fun follow(
        wanted: Flow<Boolean>,
        workManager: WorkManager,
        random: Random = Random,
    ) {
        wanted.distinctUntilChanged().collect { if (it) start(workManager, random) else cancel(workManager) }
    }

    private fun start(
        workManager: WorkManager,
        random: Random,
    ) {
        val offset = random.nextLong(StatsUpdater.MIN_INTERVAL.inWholeMilliseconds)
        // KEEP: a chain that is waiting or running stays as it is; an ended one is replaced.
        workManager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, check(offset))
    }

    private fun cancel(workManager: WorkManager) {
        workManager.cancelUniqueWork(WORK_NAME)
    }

    /** Called by the run [running] at its end: the next one, [after] from now. */
    suspend fun bookNext(
        workManager: WorkManager,
        running: UUID,
        after: Duration,
    ) {
        // A run that was killed after booking is run again, and must not book a second one.
        val booked =
            workManager
                .getWorkInfosForUniqueWorkFlow(WORK_NAME)
                .first()
                .any { it.id != running && !it.state.isFinished }
        if (booked) return
        val request = check(after.inWholeMilliseconds)
        workManager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /**
     * The one-off job that posts the night's alerts. [policy] is REPLACE, so the delay follows the clock
     * and time zone of now; the job itself appends the next one.
     */
    fun bookMorning(
        workManager: WorkManager,
        after: Duration,
        policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE,
    ) {
        val request =
            OneTimeWorkRequestBuilder<MorningAlertsWorker>()
                .setInitialDelay(after.inWholeMilliseconds, TimeUnit.MILLISECONDS)
                .build()
        workManager.enqueueUniqueWork(MORNING_WORK_NAME, policy, request)
    }

    private fun check(delayMillis: Long): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<StatsCheckWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .build()
}
