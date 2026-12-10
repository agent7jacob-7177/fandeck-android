package com.code7.fandeck.data.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlin.jvm.JvmInline

/**
 * A date known to the year, the month or the day: "2004", "2004-07" or "2004-07-01".
 * Build it with [parseOrNull]; the constructor does not validate.
 */
@Serializable(with = PartialDateSerializer::class)
@JvmInline
value class PartialDate(
    val value: String,
) : Comparable<PartialDate> {
    private val parts: List<Int> get() = value.split('-').map { it.toInt() }

    val year: Int get() = parts[0]
    val month: Int? get() = parts.getOrNull(1)
    val day: Int? get() = parts.getOrNull(2)

    /** Year, then month, then day; a missing month or day sorts first. */
    override fun compareTo(other: PartialDate): Int =
        compareValuesBy(this, other, { it.year }, { it.month ?: 0 }, { it.day ?: 0 })

    override fun toString(): String = value

    companion object {
        private val FORM = Regex("""\d{4}(-\d{2}(-\d{2})?)?""")
        private val MONTHS = 1..12
        private val DAYS = 1..31

        fun parseOrNull(text: String?): PartialDate? {
            if (text == null || !FORM.matches(text)) return null
            val date = PartialDate(text)
            val monthOk = date.month?.let { it in MONTHS } ?: true
            val dayOk = date.day?.let { it in DAYS } ?: true
            return if (monthOk && dayOk) date else null
        }
    }
}

object PartialDateSerializer : KSerializer<PartialDate> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("com.code7.fandeck.data.model.PartialDate", PrimitiveKind.STRING)

    override fun serialize(
        encoder: Encoder,
        value: PartialDate,
    ) = encoder.encodeString(value.value)

    override fun deserialize(decoder: Decoder): PartialDate {
        val text = decoder.decodeString()
        return PartialDate.parseOrNull(text) ?: throw SerializationException("Not a partial date: $text")
    }
}
