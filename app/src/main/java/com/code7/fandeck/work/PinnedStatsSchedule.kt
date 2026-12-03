package com.code7.fandeck.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.code7.fandeck.data.user.Pin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import java.util.concurrent.TimeUnit

/** The unique daily job running [PinnedStatsWorker], and the one-off run that takes a new alert's baseline. */
object PinnedStatsSchedule {
    const val WORK_NAME = "pinned-stats"
    const val BASELINE_WORK_NAME = "pinned-stats-baseline"

    fun workManagerOrNull(context: Context): WorkManager? =
        try {
            WorkManager.getInstance(context)
        } catch (_: IllegalStateException) {
            null
        }

    /**
     * Enqueues the daily job while any pin has alerts on and cancels it otherwise. A pin with alerts
     * on and no snapshot yet also gets a one-off run, so its baseline is not up to a day late.
     * Never returns for a live flow.
     */
    suspend fun follow(
        pins: Flow<List<Pin>>,
        workManager: WorkManager,
    ) {
        var daily: Boolean? = null
        pins
            .map { list -> list.filter { it.notify } }
            // Each step: the ids waiting for a baseline before and now, and whether any alert is on.
            .runningFold(Step()) { last, watched ->
                val waiting = watched.filter { it.snapshot == null }.mapTo(mutableSetOf()) { it.athleteId }
                Step(before = last.waiting, waiting = waiting, wanted = watched.isNotEmpty())
            }.drop(1)
            .collect { step ->
                if (step.wanted != daily) {
                    daily = step.wanted
                    if (step.wanted) enqueue(workManager) else workManager.cancelUniqueWork(WORK_NAME)
                }
                if ((step.waiting - step.before).isNotEmpty()) enqueueBaseline(workManager)
            }
    }

    private data class Step(
        val before: Set<String> = emptySet(),
        val waiting: Set<String> = emptySet(),
        val wanted: Boolean = false,
    )

    private val connected = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    private fun enqueue(workManager: WorkManager) {
        val request =
            PeriodicWorkRequestBuilder<PinnedStatsWorker>(1, TimeUnit.DAYS)
                .setConstraints(connected)
                .build()
        // KEEP: an app start must not restart the day.
        workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    private fun enqueueBaseline(workManager: WorkManager) {
        val request = OneTimeWorkRequestBuilder<PinnedStatsWorker>().setConstraints(connected).build()
        // Appended: a run already under way may have read the pins before this one was added.
        workManager.enqueueUniqueWork(BASELINE_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }
}
