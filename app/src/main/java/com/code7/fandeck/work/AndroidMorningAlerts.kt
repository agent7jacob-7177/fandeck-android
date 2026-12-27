package com.code7.fandeck.work

import com.code7.fandeck.data.user.Pin
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** The device's wall clock and time zone, both read anew each time: the user may change either. */
class LocalClock(
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private fun local(): ZonedDateTime = now().atZone(zone())

    fun millis(): Long = now().toEpochMilli()

    fun isNight(): Boolean = QuietHours.isQuiet(local().hour)

    /** The time until the next 08:00 local time. */
    fun untilMorning(): Duration {
        val from = local()
        val morning = LocalTime.of(QuietHours.END_HOUR, 0)
        val today = ZonedDateTime.of(from.toLocalDate(), morning, from.zone)
        val next =
            if (today.isAfter(from)) today else ZonedDateTime.of(from.toLocalDate().plusDays(1), morning, from.zone)
        return (next.toInstant().toEpochMilli() - from.toInstant().toEpochMilli()).milliseconds
    }
}

/** Android keeps a night's alert with its pin and books a job for 08:00 ([MorningAlertsWorker]) to post it. */
class AndroidMorningAlerts(
    private val clock: LocalClock,
    private val book: (Duration) -> Unit,
) : MorningAlerts {
    override fun isNight(): Boolean = clock.isNight()

    override suspend fun hold(
        pin: Pin,
        changes: List<StatsChange>,
    ): Boolean {
        book(clock.untilMorning())
        return false
    }
}
