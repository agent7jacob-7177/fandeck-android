package com.code7.fandeck.domain

import java.util.Calendar

/** Android implementation of the time functions. */
actual fun currentTimeHour(): Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

actual fun currentTimeMinute(): Int = Calendar.getInstance().get(Calendar.MINUTE)
