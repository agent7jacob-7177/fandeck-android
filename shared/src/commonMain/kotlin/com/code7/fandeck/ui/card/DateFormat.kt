package com.code7.fandeck.ui.card

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.intl.Locale
import com.code7.fandeck.data.model.PartialDate

/** The locale the cards are shown in (on Android the configuration's first locale). */
@Composable
internal expect fun currentLocale(): Locale

/**
 * "24 Jun 1987", "Jun 1987" or "1987", as precise as the date is, with [locale]'s month names.
 * PartialDate allows day 31 in any month; such a date is shown as it was written.
 */
internal expect fun formatDate(
    date: PartialDate,
    locale: Locale,
): String

/** Whether [day] exists in [month] of [year] (proleptic Gregorian, as java.time.LocalDate). */
internal fun isRealDate(
    year: Int,
    month: Int,
    day: Int,
): Boolean {
    val days = DaysInMonth.getOrNull(month - 1) ?: return false
    val leapDay = if (month == Gregorian.FEBRUARY && isLeapYear(year)) 1 else 0
    return day in 1..days + leapDay
}

private fun isLeapYear(year: Int) =
    (year % Gregorian.LEAP_EVERY == 0 && year % Gregorian.CENTURY != 0) || year % Gregorian.LEAP_CENTURY == 0

private object Gregorian {
    const val FEBRUARY = 2
    const val LEAP_EVERY = 4
    const val CENTURY = 100
    const val LEAP_CENTURY = 400
}

/** Days in each month of a common year. */
private val DaysInMonth = listOf(31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
