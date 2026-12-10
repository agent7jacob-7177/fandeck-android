package com.code7.fandeck.ui.card

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.intl.Locale
import com.code7.fandeck.data.model.PartialDate
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSDate
import platform.Foundation.NSDateComponents
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSTimeZone
import platform.Foundation.timeZoneForSecondsFromGMT

@Composable
internal actual fun currentLocale(): Locale = Locale.current

internal actual fun formatDate(
    date: PartialDate,
    locale: Locale,
): String {
    val month = date.month ?: return date.year.toString()
    val day = date.day
    val nsDate = if (isRealDate(date.year, month, day ?: 1)) gregorianDate(date.year, month, day ?: 1) else null
    return nsDate?.let {
        NSDateFormatter()
            .apply {
                this.locale = NSLocale(localeIdentifier = locale.toLanguageTag())
                calendar = Gregorian
                timeZone = Utc
                dateFormat = if (day == null) "MMM yyyy" else "d MMM yyyy"
            }.stringFromDate(it)
    } ?: date.value
}

private val Utc = NSTimeZone.timeZoneForSecondsFromGMT(0)

private val Gregorian = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian).apply { timeZone = Utc }

private fun gregorianDate(
    year: Int,
    month: Int,
    day: Int,
): NSDate? =
    Gregorian.dateFromComponents(
        NSDateComponents().apply {
            setYear(year.toLong())
            setMonth(month.toLong())
            setDay(day.toLong())
        },
    )
