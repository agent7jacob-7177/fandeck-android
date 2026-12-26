package com.code7.fandeck.domain

import kotlin.time.Duration.Companion.hours

/**
 * Whether the current local time is in quiet hours (22:00 to 08:00).
 * Used to suppress alert notifications while still updating cards and snapshots.
 */
fun isQuietHours(): Boolean {
    val hour = currentTimeHour()
    return hour >= 22 || hour < 8
}

/**
 * Format the current time for display in a morning digest notification.
 * Returns the time in 12-hour format with AM/PM.
 */
fun formatTimeForQuietHour(): String {
    val hour = currentTimeHour()
    val minute = currentTimeMinute()
    val period = if (hour >= 12) "PM" else "AM"
    val displayHour = if (hour == 0) 12 else if (hour > 12) hour - 12 else hour
    return String.format("%d:%02d %s", displayHour, minute, period)
}

/** Platform-specific: current hour in 24-hour format (0-23). */
expect fun currentTimeHour(): Int

/** Platform-specific: current minute (0-59). */
expect fun currentTimeMinute(): Int
