package com.code7.fandeck.work

import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.UserRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** No alert from [START_HOUR] to [END_HOUR] local time (docs/STATS_JSON.md decision 20). */
object QuietHours {
    const val START_HOUR = 22
    const val END_HOUR = 8

    /** Whether [hour] (0..23, local time) is in the night: 21:59 is not, 22:00 and 07:59 are, 08:00 is not. */
    fun isQuiet(hour: Int): Boolean = hour >= START_HOUR || hour < END_HOUR
}

/** The platform's side of an alert that has to wait for the morning. */
interface MorningAlerts {
    /** Whether it is night by the device's clock and time zone as they are now ([QuietHours]). */
    fun isNight(): Boolean

    /** The pins whose alert the system itself holds for 08:00. */
    suspend fun held(): Set<String> = emptySet()

    /**
     * Sees to it that [pin]'s [changes] are told at 08:00, replacing what was arranged before. True when
     * the system now holds the notification itself and shows it without the app (iOS); false when the
     * app has to run again to post it (Android).
     */
    suspend fun hold(
        pin: Pin,
        changes: List<StatsChange>,
    ): Boolean

    /** Takes back what the system holds for [ids]. */
    suspend fun drop(ids: Set<String>) = Unit
}

/**
 * Tells the user what the checks kept with their pins ([Pin.pending]): at once by day, at 08:00 when it
 * is night, one notification per player. An alert is cleared only after it was posted, so a process
 * killed in between posts it again (the same notification) instead of losing it.
 *
 * The checks write what they find through [keeping], so no alert grows between being posted and being
 * marked as told: it would stay waiting whole, and the next one would name the posted changes again.
 *
 * @param notifier only asked when there is something to post: its texts need the loaded content.
 */
class PinAlerts(
    private val users: UserRepository,
    private val morning: MorningAlerts,
    private val followed: suspend () -> Set<String>,
    private val notifier: suspend () -> PinNotifier,
) {
    private companion object {
        /** Jobs, the app's start and its screens may all ask or write at once; each change is told once. */
        val telling = Mutex()
    }

    /** Runs [write], which may add to a pin's alert, while nothing is being told. */
    suspend fun <T> keeping(write: suspend () -> T): T = telling.withLock { write() }

    suspend fun deliver() =
        telling.withLock {
            val held = morning.held()
            val followed = followed()
            // A pin that is gone, or has alerts off, or whose sport is switched off, is told nothing.
            val waiting =
                users.pins
                    .first()
                    .filter { it.pending != null && it.notify && it.sport in followed }
            val dropped = held - waiting.mapTo(mutableSetOf()) { it.athleteId }
            if (dropped.isNotEmpty()) morning.drop(dropped)
            waiting.forEach { tell(it, held) }
        }

    private suspend fun tell(
        pin: Pin,
        held: Set<String>,
    ) {
        val pending = pin.pending ?: return
        when {
            // The system held it and no longer does: it has been shown.
            pending.held && pin.athleteId !in held -> {
                users.alertTold(pin.athleteId, pending)
            }

            morning.isNight() -> {
                if (morning.hold(pin, pending.changes)) users.holdAlert(pin.athleteId, pending)
            }

            else -> {
                notifier().post(pin, pending.changes)
                users.alertTold(pin.athleteId, pending)
            }
        }
    }
}
