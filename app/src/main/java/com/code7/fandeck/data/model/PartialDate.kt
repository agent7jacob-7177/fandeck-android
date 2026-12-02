package com.code7.fandeck.data.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.util.regex.Pattern

@Serializable(with = PartialDateSerializer::class)
@JvmInline
@Suppress("MagicNumber")
value class PartialDate(
    val value: String,
) : Comparable<PartialDate> {
    val year: Int
        get() {
            val dash = value.indexOf('-')
            return if (dash >= 0) value.substring(0, dash).toInt() else value.toInt()
        }

    val month: Int?
        get() {
            if (value.length <= 4) return null
            val dash1 = value.indexOf('-', 4)
            if (dash1 < 0) return null
            val dash2 = value.indexOf('-', 7)
            return if (dash2 >= 0) {
                // year-month-day format: extract month between first and second dash
                value.substring(dash1 + 1, dash2).toInt()
            } else {
                // year-month format
                value.substring(dash1 + 1).toInt()
            }
        }

    val day: Int?
        get() {
            if (value.length <= 7) return null
            val dash1 = value.indexOf('-', 4)
            if (dash1 < 0) return null
            val dash2 = value.indexOf('-', 7)
            if (dash2 < 0) return null
            val dayStr = value.substring(dash2 + 1)
            return if (dayStr.length == 2) dayStr.toInt() else null
        }

    companion object {
        private const val YEAR_MONTH_LENGTH = 7
        private const val MONTH_OFFSET = 5
        private const val DAY_OFFSET = 8
        private const val MIN_MONTH = 1
        private const val MAX_MONTH = 12
        private const val MIN_DAY = 1
        private const val MAX_DAY = 31

        private val YEAR_PATTERN = Pattern.compile("^\\d{4}$")
        private val YEAR_MONTH_PATTERN = Pattern.compile("^\\d{4}-\\d{2}$")
        private val YEAR_MONTH_DAY_PATTERN = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$")

        @Suppress("ReturnCount")
        fun parseOrNull(text: String?): PartialDate? {
            if (text == null) return null
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return null

            val yearMatch = YEAR_PATTERN.matcher(trimmed).matches()
            val yearMonthMatch = YEAR_MONTH_PATTERN.matcher(trimmed).matches()
            val yearMonthDayMatch = YEAR_MONTH_DAY_PATTERN.matcher(trimmed).matches()

            val result =
                if (yearMatch) {
                    PartialDate(trimmed)
                } else if (yearMonthMatch) {
                    val month = trimmed.substring(MONTH_OFFSET).toInt()
                    if (month in MIN_MONTH..MAX_MONTH) PartialDate(trimmed) else null
                } else if (yearMonthDayMatch) {
                    val month = trimmed.substring(MONTH_OFFSET, YEAR_MONTH_LENGTH).toInt()
                    val day = trimmed.substring(DAY_OFFSET).toInt()
                    if (month in MIN_MONTH..MAX_MONTH && day in MIN_DAY..MAX_DAY) {
                        PartialDate(trimmed)
                    } else {
                        null
                    }
                } else {
                    null
                }
            return result
        }
    }

    @Suppress("ReturnCount")
    override fun compareTo(other: PartialDate): Int {
        val yearCmp = this.year.compareTo(other.year)
        if (yearCmp != 0) return yearCmp
        val thisMonth = this.month ?: 0
        val otherMonth = other.month ?: 0
        if (thisMonth != otherMonth) return thisMonth.compareTo(otherMonth)
        val thisDay = this.day ?: 0
        val otherDay = other.day ?: 0
        return thisDay.compareTo(otherDay)
    }

    override fun toString(): String = value
}

object PartialDateSerializer : KSerializer<PartialDate> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("com.code7.fandeck.data.model.PartialDate")

    override fun serialize(
        encoder: Encoder,
        value: PartialDate,
    ) {
        encoder.encodeString(value.value)
    }

    override fun deserialize(decoder: Decoder): PartialDate = PartialDate(decoder.decodeString())
}
