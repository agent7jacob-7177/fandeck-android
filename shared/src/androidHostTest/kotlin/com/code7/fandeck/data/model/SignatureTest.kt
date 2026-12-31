package com.code7.fandeck.data.model

import com.code7.fandeck.data.content.PackMerge
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SignatureTest {
    private val json = Json { ignoreUnknownKeys = true }

    private val good =
        mapOf(
            "words" to "\"SIUUU!\"",
            "note" to "\"His shout after a goal, since 2013\"",
            "style" to "\"shout\"",
            "sound" to "\"crowd_siuuu\"",
            "source_url" to "\"https://example.org/article\"",
        )

    private val read =
        Signature(
            "SIUUU!",
            "His shout after a goal, since 2013",
            SignatureStyle.SHOUT,
            "crowd_siuuu",
            "https://example.org/article",
        )

    private fun objectOf(fields: Map<String, String>): String =
        fields.entries.joinToString(",", "{", "}") { "\"${it.key}\":${it.value}" }

    private fun packOf(signature: String?): String {
        val field = signature?.let { ",\"signature\":$it" }.orEmpty()
        return """{"pack_version":1,"sport":"soccer","athletes":[""" +
            """{"id":"Q1","name":"A","sport":"soccer","reviewed":true$field},""" +
            """{"id":"Q2","name":"B","sport":"soccer","reviewed":true}]}"""
    }

    private fun pack(signature: String?): Pack = json.decodeFromString(packOf(signature))

    private fun signatureWith(
        key: String,
        value: String?,
    ): Signature? {
        val fields = if (value == null) good - key else good + (key to value)
        val pack = pack(objectOf(fields))
        assertEquals(listOf("Q1", "Q2"), pack.athletes.map { it.id })
        return pack.athletes.first().signature
    }

    @Test
    fun aCompleteSignatureIsRead() {
        assertEquals(read, pack(objectOf(good)).athletes.first().signature)
    }

    @Test
    fun aMissingRequiredFieldDropsOnlyTheSignature() {
        listOf("words", "note", "style", "source_url").forEach {
            assertNull(signatureWith(it, null), it)
            assertNull(signatureWith(it, "null"), it)
            assertNull(signatureWith(it, "\"\""), it)
        }
    }

    @Test
    fun aBrokenRuleDropsOnlyTheSignature() {
        val wrong =
            listOf(
                "words" to "\"${"a".repeat(17)}\"",
                "words" to "7",
                "words" to "[\"a\"]",
                "note" to "\"${"a".repeat(41)}\"",
                "note" to "\"two\\nlines\"",
                "note" to "\"A full stop.\"",
                "style" to "{}",
                "source_url" to "\"http://example.org\"",
                "sound" to "\"../x\"",
                "sound" to "\"Crowd\"",
                "sound" to "\"\"",
            )
        wrong.forEach { (key, value) -> assertNull(signatureWith(key, value), "$key $value") }
    }

    @Test
    fun theLengthLimitsThemselvesPass() {
        assertEquals(16, signatureWith("words", "\"${"a".repeat(16)}\"")?.words?.length)
        assertEquals(40, signatureWith("note", "\"${"a".repeat(40)}\"")?.note?.length)
    }

    @Test
    fun anUnknownStyleIsSoftAndTheSoundIsOptional() {
        assertEquals(SignatureStyle.SOFT, signatureWith("style", "\"spin\"")?.style)
        assertEquals(read.copy(sound = null), signatureWith("sound", null))
        assertEquals(read.copy(sound = null), signatureWith("sound", "null"))
    }

    @Test
    fun aSignatureThatIsNoObjectIsDropped() {
        listOf("null", "\"SIUUU\"", "[]", "3", "{}").forEach {
            assertNull(pack(it).athletes.first().signature, it)
        }
    }

    @Test
    fun aSignatureSurvivesWritingAndReading() {
        val athlete = pack(objectOf(good)).athletes.first()
        assertEquals(athlete, json.decodeFromString<Athlete>(json.encodeToString(Athlete.serializer(), athlete)))
    }

    @Serializable
    private data class OldAthlete(
        val id: String,
        val name: String,
    )

    @Serializable
    private data class OldPack(
        val athletes: List<OldAthlete>,
    )

    @Test
    fun aModelWithoutTheFieldStillReadsThePack() {
        val old = json.decodeFromString<OldPack>(packOf(objectOf(good)))
        assertEquals(listOf("A", "B"), old.athletes.map { it.name })
    }

    @Test
    fun theMergeKeepsTheSignatureWhicheverCopyIsShown() {
        val plain = pack(null)
        val signed = pack(objectOf(good))
        listOf(plain to signed, signed to plain).forEach { (featured, extra) ->
            val extras = mapOf("x" to extra)
            assertEquals(read, PackMerge.athletes(listOf(featured), extras).first().signature)
            assertEquals(read, PackMerge.athlete("Q1", listOf(featured), extras)?.signature)
            assertEquals(read, PackMerge.deck(extra, null, listOf(featured)).first().signature)
        }
        val sport = PackMerge.athletes(emptyList(), mapOf("a" to plain), listOf(signed))
        assertEquals(read, sport.first().signature)
        assertNull(sport.last().signature)
    }
}
