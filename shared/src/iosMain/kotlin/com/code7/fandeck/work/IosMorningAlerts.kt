package com.code7.fandeck.work

import com.code7.fandeck.AppContainer
import com.code7.fandeck.data.user.Pin
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSDate
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

/**
 * iOS holds a night's alert itself: a local notification with a calendar trigger for 08:00, so it comes
 * without the app running and follows the time zone and clock the device has then. A new one for the same
 * pin replaces it.
 */
internal class IosMorningAlerts(
    private val notifier: suspend () -> IosPinNotifier,
) : MorningAlerts {
    private val center get() = UNUserNotificationCenter.currentNotificationCenter()

    override fun isNight(): Boolean =
        QuietHours.isQuiet(NSCalendar.currentCalendar.component(NSCalendarUnitHour, fromDate = NSDate()).toInt())

    override suspend fun held(): Set<String> =
        suspendCoroutine { continuation ->
            center.getPendingNotificationRequestsWithCompletionHandler { requests ->
                val ids =
                    requests
                        .orEmpty()
                        .filterIsInstance<UNNotificationRequest>()
                        .filter { it.content.categoryIdentifier == IosNotifications.CATEGORY_PIN && it.trigger != null }
                        .map { it.identifier }
                continuation.resume(ids.toSet())
            }
        }

    override suspend fun hold(
        pin: Pin,
        changes: List<StatsChange>,
    ): Boolean = notifier().atMorning(pin, changes)

    override suspend fun drop(ids: Set<String>) {
        center.removePendingNotificationRequestsWithIdentifiers(ids.toList())
    }
}

/** [NumbersCheck] with iOS's notification and its 08:00 trigger, for every way the app runs. */
internal fun iosNumbersCheck(container: AppContainer): NumbersCheck =
    container.numbersCheck(iosMorningAlerts(container), notifier = IosPinNotifier::create)

internal fun iosMorningAlerts(container: AppContainer): MorningAlerts =
    IosMorningAlerts {
        IosPinNotifier.create(
            container.contentRepository.index.value
                ?.sports
                .orEmpty(),
        )
    }
