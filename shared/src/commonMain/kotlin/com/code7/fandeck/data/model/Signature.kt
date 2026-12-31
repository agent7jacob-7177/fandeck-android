package com.code7.fandeck.data.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** How the words of a [Signature] come in (CARD_FEEL section 5). */
@Serializable
enum class SignatureStyle {
    @SerialName("shout")
    SHOUT,

    @SerialName("soft")
    SOFT,

    @SerialName("stomp")
    STOMP,
}

/** A shout, a phrase or a gesture the player is known for (DATA_FORMAT "Signature"). */
@Serializable
data class Signature(
    @SerialName("words")
    val words: String,
    @SerialName("note")
    val note: String,
    @SerialName("style")
    val style: SignatureStyle,
    /** The name of a file in `files/sounds/signature/`, without `.wav`; the app may not have it. */
    @SerialName("sound")
    val sound: String? = null,
    @SerialName("source_url")
    val sourceUrl: String,
)

/** Reads an invalid or half-filled signature as null, so it never costs the athlete or the pack. */
object SignatureOrNull : KSerializer<Signature?> {
    private const val MAX_WORDS = 16
    private const val MAX_NOTE = 40
    private val soundName = Regex("[a-z0-9_]+")
    private val httpsUrl = Regex("https://[^\\s/]+\\S*")
    private val plain = Signature.serializer().nullable

    override val descriptor: SerialDescriptor = plain.descriptor

    override fun deserialize(decoder: Decoder): Signature? {
        val input = decoder as? JsonDecoder ?: return decoder.decodeSerializableValue(plain)
        return (input.decodeJsonElement() as? JsonObject)?.let(::signatureOf)
    }

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(
        encoder: Encoder,
        value: Signature?,
    ) {
        encoder.encodeNullableSerializableValue(Signature.serializer(), value)
    }

    private fun signatureOf(json: JsonObject): Signature? {
        val words = json.string("words")?.takeIf { it.isNotBlank() && it.length <= MAX_WORDS }
        val note = json.string("note")?.takeIf(::isNote)
        // An unknown style is shown as soft; a missing one makes the signature half-filled.
        val style =
            json.string("style")?.takeIf { it.isNotBlank() }?.let { name ->
                SignatureStyle.entries.firstOrNull { it.name.lowercase() == name } ?: SignatureStyle.SOFT
            }
        val url = json.string("source_url")?.takeIf(httpsUrl::matches)
        val sound = json.string("sound")?.takeIf(soundName::matches)
        val badSound = sound == null && json["sound"].let { it != null && it != JsonNull }
        if (badSound || words == null || note == null) return null
        return if (style == null || url == null) null else Signature(words, note, style, sound, url)
    }

    private fun isNote(note: String): Boolean =
        note.isNotBlank() &&
            note.length <= MAX_NOTE &&
            note.none { it == '\n' || it == '\r' } &&
            !note.trimEnd().endsWith('.')

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
}
