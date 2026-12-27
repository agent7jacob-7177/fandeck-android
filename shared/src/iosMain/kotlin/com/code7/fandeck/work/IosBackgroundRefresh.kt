package com.code7.fandeck.work

import com.code7.fandeck.AppContainer
import com.code7.fandeck.AppGraph
import com.code7.fandeck.IosApp
import com.code7.fandeck.data.currentTimeMillis
import com.code7.fandeck.data.stats.StatsUpdater
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import platform.BackgroundTasks.BGAppRefreshTaskRequest
import platform.BackgroundTasks.BGTask
import platform.BackgroundTasks.BGTaskRequest
import platform.BackgroundTasks.BGTaskScheduler
import platform.Foundation.NSDate
import platform.Foundation.NSError
import platform.Foundation.NSLog
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.timeIntervalSinceNow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.DurationUnit

/**
 * The background work on iOS (Android: StatsCheckWorker, ContentUpdateWorker and PinnedStatsWorker on
 * WorkManager), all in one BGAppRefreshTask, as iOS allows few. While a soccer pack player has alerts on,
 * it asks for the next run after `stats.json`'s `max-age` and checks the numbers first; the daily work
 * (newer packs, and the pinned athletes' awards and other sports) runs at most once a day. That time is
 * only the earliest: iOS picks the actual one from how the app is used, so an alert can take a day.
 *
 * The Xcode app must list [TASK_ID] under `BGTaskSchedulerPermittedIdentifiers`, enable the `fetch`
 * background mode and call [IosApp.registerBackgroundTasks] before it finishes launching.
 */
object IosBackgroundRefresh {
    const val TASK_ID = "com.code7.fandeck.refresh"

    /** Once a day at the earliest without a soccer pack alert, as Android's daily jobs. */
    private val DAY = 24.hours

    /** Below a day, so a run that comes a little early still does the daily work. */
    private val DAILY_WORK_AFTER = 20.hours

    /** Asks iOS for the next run unless one is pending (keeps its timing, like WorkManager's KEEP). */
    fun scheduleIfNeeded() {
        ifLaterThan(null) { scheduleNext(DAY) }
    }

    /** Brings a pending run forward when it is more than [after] away (a soccer pack alert was turned on). */
    internal fun scheduleWithin(after: Duration) {
        ifLaterThan(after) { scheduleNext(after) }
    }

    // Runs [schedule] when no run is pending, or, with a [limit], when the pending one is later than that.
    private fun ifLaterThan(
        limit: Duration?,
        schedule: () -> Unit,
    ) {
        BGTaskScheduler.sharedScheduler.getPendingTaskRequestsWithCompletionHandler { requests ->
            val pending =
                requests
                    .orEmpty()
                    .filterIsInstance<BGTaskRequest>()
                    .firstOrNull { it.identifier == TASK_ID }
            val begin = pending?.earliestBeginDate
            val late =
                limit != null && begin != null && begin.timeIntervalSinceNow > limit.toDouble(DurationUnit.SECONDS)
            if (pending == null || late) schedule()
        }
    }

    // A request with the same identifier replaces the pending one.
    @OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)
    private fun scheduleNext(after: Duration) {
        val request = BGAppRefreshTaskRequest(identifier = TASK_ID)
        request.earliestBeginDate = NSDate.dateWithTimeIntervalSinceNow(after.toDouble(DurationUnit.SECONDS))
        memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            if (!BGTaskScheduler.sharedScheduler.submitTaskRequest(request, error = error.ptr)) {
                val reason = error.value?.let { "${it.domain} ${it.code}: ${it.localizedDescription}" }
                // NSLog reads its argument as a format string.
                NSLog("Background refresh request refused: $reason".replace("%", "%%"))
            }
        }
    }

    /** Registers the task's handler; call before the app finishes launching. */
    internal fun register() {
        BGTaskScheduler.sharedScheduler.registerForTaskWithIdentifier(TASK_ID, usingQueue = null) { task ->
            task?.let(::run)
        }
    }

    /**
     * One run. Refresh tasks are one-shot, so the next one is booked first, soon, in case this run is cut
     * short; then again by what this run found. The numbers check goes first: it is one request, and a
     * run has only about half a minute.
     */
    private fun run(task: BGTask) {
        IosApp.start()
        scheduleNext(StatsUpdater.MIN_INTERVAL)
        val job =
            MainScope().launch {
                val container = AppGraph.container
                // Install over the loaded content, never under it: load() would replace what went in.
                container.ready.first { it }
                val check = iosNumbersCheck(container)
                if (check.wanted.first()) scheduleNext(check.run()) else scheduleNext(DAY)
                task.setTaskCompletedWithSuccess(daily(container))
            }
        task.expirationHandler = {
            job.cancel()
            task.setTaskCompletedWithSuccess(false)
        }
    }

    /** The daily work, unless it was done less than [DAILY_WORK_AFTER] ago; false when it failed. */
    private suspend fun daily(container: AppContainer): Boolean {
        val now = currentTimeMillis()
        val since = now - container.settingsRepository.dailyDoneAt()
        // A negative time: the clock was set back.
        if (since >= 0 && since < DAILY_WORK_AFTER.inWholeMilliseconds) return true
        val updated = !container.contentUpdater.update().failed
        val checked = IosPinnedStats.check(container)
        val done = updated && checked
        if (done) container.settingsRepository.setDailyDoneAt(now)
        return done
    }
}
