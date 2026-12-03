package com.code7.fandeck.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.code7.fandeck.data.user.Pin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit

/** The unique daily job running [PinnedStatsWorker]. */
object PinnedStatsSchedule {
    const val WORK_NAME = "pinned-stats"

    fun workManagerOrNull(context: Context): WorkManager? =
        try {
            WorkManager.getInstance(context)
        } catch (_: IllegalStateException) {
            null
        }

    /** Enqueues the job while any pin has alerts on and cancels it otherwise. Never returns for a live flow. */
    suspend fun follow(
        pins: Flow<List<Pin>>,
        workManager: WorkManager,
    ) {
        pins
            .map { list -> list.any { it.notify } }
            .distinctUntilChanged()
            .collect { wanted -> if (wanted) enqueue(workManager) else workManager.cancelUniqueWork(WORK_NAME) }
    }

    private fun enqueue(workManager: WorkManager) {
        val request =
            PeriodicWorkRequestBuilder<PinnedStatsWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
        // KEEP: an app start must not restart the day.
        workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
