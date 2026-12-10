package com.code7.fandeck.ui.card

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.intl.Locale
import com.code7.fandeck.data.model.PartialDate
import java.time.DateTimeException
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
internal actual fun currentLocale(): Locale = Locale(LocalConfiguration.current.locales[0].toLanguageTag())

internal actual fun formatDate(
    date: PartialDate,
    locale: Locale,
): String {
    val month = date.month ?: return date.year.toString()
    val day = date.day
    return try {
        val pattern = if (day == null) "MMM yyyy" else "d MMM yyyy"
        DateTimeFormatter
            .ofPattern(pattern, java.util.Locale.forLanguageTag(locale.toLanguageTag()))
            .format(LocalDate.of(date.year, month, day ?: 1))
    } catch (_: DateTimeException) {
        date.value
    }
}
