package com.code7.fandeck.work

import com.code7.fandeck.AppGraph
import com.code7.fandeck.IosApp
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

/**
 * The daily background work on iOS (Android: ContentUpdateWorker, PinnedStatsWorker and
 * StatsJsonWorker on WorkManager): one BGAppRefreshTask at most once a day, as iOS allows few,
 * which installs newer packs and, while a pin has alerts on, checks the pinned athletes' stats.
 *
 * The stats.json file is also checked during this refresh. Because iOS decides when background
 * work runs, an alert from stats.json can take up to a day to be delivered. The morning alert
 * (after 08:00 local time) is delivered as a local notification scheduled for 08:00, ensuring
 * that changes detected during quiet hours (22:00-08:00) are presented together in the morning.
 *
 * The Xcode app must list [TASK_ID] under `BGTaskSchedulerPermittedIdentifiers`, enable the
 * `fetch` background mode and call [IosApp.registerBackgroundTasks] before it finishes launching.
 */
object IosBackgroundRefresh {
    const val TASK_ID = "com.code7.fandeck.refresh"

    /** Once a day at the earliest, as the Android jobs; iOS picks the actual time. */
    private const val PERIOD_SECONDS = 24 * 60 * 60.0

    /** Asks iOS for the next run unless one is pending (keeps its timing, like WorkManager's KEEP). */
    fun scheduleIfNeeded() {
        BGTaskScheduler.sharedScheduler.getPendingTaskRequestsWithCompletionHandler { requests ->
            val pending = requests.orEmpty().any { (it as? BGTaskRequest)?.identifier == TASK_ID }
            if (!pending) scheduleNext()
        }
    }

    @OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)
    private fun scheduleNext() {
        val request = BGAppRefreshTaskRequest(identifier = TASK_ID)
        request.earliestBeginDate = NSDate.dateWithTimeIntervalSinceNow(PERIOD_SECONDS)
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

    /** One run: the next one is booked first (refresh tasks are one-shot), then the updates run. */
    private fun run(task: BGTask) {
        IosApp.start()
        scheduleNext()
        val job =
            MainScope().launch {
                val container = AppGraph.container
                // Install over the loaded content, never under it: load() would replace what went in.
                container.ready.first { it }
                val updated = !container.contentUpdater.update().failed
                val checked = IosPinnedStats.check(container)
                task.setTaskCompletedWithSuccess(updated && checked)
            }
        task.expirationHandler = {
            job.cancel()
            task.setTaskCompletedWithSuccess(false)
        }
    }
}
