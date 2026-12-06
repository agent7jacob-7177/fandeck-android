package com.code7.fandeck.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.code7.fandeck.FanDeckApp
import com.code7.fandeck.data.content.UpdateResult
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * The daily content update: the published index, then every newer featured or extra pack
 * (`ContentUpdater`). Its first run is soon after the first start with a network, which is when a
 * downloaded-only pack such as World Cup 2026 arrives. Offline, nothing changes and it retries.
 */
class ContentUpdateWorker(
    context: Context,
    params: WorkerParameters,
    private val update: suspend () -> UpdateResult,
) : CoroutineWorker(context, params) {
    /** Used by WorkManager's default factory. */
    constructor(context: Context, params: WorkerParameters) :
        this(context, params, fromApp(context))

    override suspend fun doWork(): Result = if (update().failed) Result.retry() else Result.success()

    companion object {
        const val WORK_NAME = "content-update"

        private fun fromApp(context: Context): suspend () -> UpdateResult {
            val container = (context.applicationContext as FanDeckApp).container
            return {
                // Install over the loaded content, never under it: load() would replace what went in.
                container.ready.first { it }
                container.contentUpdater.update()
            }
        }

        /** Enqueues the daily job once; KEEP, so an app start does not restart the day. */
        fun schedule(workManager: WorkManager) {
            val request =
                PeriodicWorkRequestBuilder<ContentUpdateWorker>(1, TimeUnit.DAYS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build()
            workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
