package com.code7.fandeck.domain

import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale

/** iOS implementation of the time functions. */
actual fun currentTimeHour(): Int {
    val formatter = NSDateFormatter()
    formatter.dateFormat = "HH"
    val hourStr = formatter.stringFromDate(NSDate())
    return hourStr?.toIntOrNull() ?: 0
}

actual fun currentTimeMinute(): Int {
    val formatter = NSDateFormatter()
    formatter.dateFormat = "mm"
    val minuteStr = formatter.stringFromDate(NSDate())
    return minuteStr?.toIntOrNull() ?: 0
}
