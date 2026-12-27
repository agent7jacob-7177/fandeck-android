package com.code7.fandeck.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.code7.fandeck.AppContainer
import com.code7.fandeck.FanDeckApp
import com.code7.fandeck.data.stats.StatsUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlin.time.Duration

/** [NumbersCheck] with Android's notification, clock and 08:00 job. */
fun androidNumbersCheck(
    context: Context,
    container: AppContainer,
    clock: LocalClock = LocalClock(),
    book: (Duration) -> Unit = {
        StatsCheckSchedule.bookMorning(WorkManager.getInstance(context.applicationContext), it)
    },
): NumbersCheck {
    val app = context.applicationContext
    return container.numbersCheck(AndroidMorningAlerts(clock, book), clock::millis) { PinnedNotifier(app, it) }
}

/** One link of the chain [StatsCheckSchedule] keeps: checks, then books the next run. */
class StatsCheckWorker(
    context: Context,
    params: WorkerParameters,
    private val check: NumbersCheck,
) : CoroutineWorker(context, params) {
    /** Used by WorkManager's default factory. */
    constructor(context: Context, params: WorkerParameters) :
        this(context, params, androidNumbersCheck(context, (context.applicationContext as FanDeckApp).container))

    // Always succeeds: a failed link would end the chain.
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    override suspend fun doWork(): Result {
        var wanted = true
        var next = StatsUpdater.MIN_INTERVAL
        try {
            wanted = check.wanted.first()
            if (wanted) next = check.run()
        } catch (e: CancellationException) {
            // Stopped by the system: WorkManager runs this link again.
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Stats check failed", e)
        }
        if (wanted) StatsCheckSchedule.bookNext(WorkManager.getInstance(applicationContext), id, next)
        return Result.success()
    }

    private companion object {
        const val TAG = "StatsCheck"
    }
}

/**
 * Posts at 08:00 what was kept in the night. When it is still night (the clock or time zone changed), it
 * books the next 08:00 behind this run.
 */
class MorningAlertsWorker(
    context: Context,
    params: WorkerParameters,
    private val container: AppContainer,
    private val clock: LocalClock = LocalClock(),
) : CoroutineWorker(context, params) {
    /** Used by WorkManager's default factory. */
    constructor(context: Context, params: WorkerParameters) :
        this(context, params, (context.applicationContext as FanDeckApp).container)

    override suspend fun doWork(): Result {
        // Once for all the pins that still wait, after the last of them.
        var next: Duration? = null
        androidNumbersCheck(applicationContext, container, clock) { next = it }.deliver()
        next?.let {
            val workManager = WorkManager.getInstance(applicationContext)
            StatsCheckSchedule.bookMorning(workManager, it, ExistingWorkPolicy.APPEND_OR_REPLACE)
        }
        return Result.success()
    }
}
