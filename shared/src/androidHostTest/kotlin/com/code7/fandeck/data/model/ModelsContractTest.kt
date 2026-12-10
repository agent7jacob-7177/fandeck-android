package com.code7.fandeck.data.model

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsContractTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun fixture(path: String): String = checkNotNull(javaClass.getResource("/fixtures/$path")).readText()

    @Test
    fun `photo without a licence url decodes`() {
        val photo =
            json.decodeFromString<Photo>(
                """{"url":"https://upload.wikimedia.org/a.jpg",""" +
                    """"page_url":"https://commons.wikimedia.org/wiki/File:A.jpg",""" +
                    """"credit":"Jane Doe","licence":"Public domain"}""",
            )
        assertNull(photo.licenceUrl)
    }

    @Test
    fun `a malformed date fails decoding instead of failing later`() {
        assertThrows(SerializationException::class.java) {
            json.decodeFromString<Award>("""{"name":"Cup","year":"2004-7-1"}""")
        }
    }

    @Test
    fun `enums use lower case names on the wire`() {
        val spell = TeamSpell(teamId = "Q1", teamName = "Team", kind = TeamKind.NATIONAL)
        assertTrue(json.encodeToString(TeamSpell.serializer(), spell).contains(""""kind":"national""""))
        assertEquals(EventKind.RETIREMENT, json.decodeFromString<EventKind>(""""retirement""""))
        assertEquals(ReviewStatus.CHECKED, json.decodeFromString<ReviewStatus>(""""checked""""))
    }

    @Test
    fun `every expected athlete fixture decodes and keeps its dates in order`() {
        for (qid in listOf("Q615", "Q213854", "Q36159", "Q260725", "Q561004")) {
            val athlete = json.decodeFromString<Athlete>(fixture("expected/athlete_$qid.json"))
            assertEquals(qid, athlete.id)
            val starts = athlete.teams.mapNotNull { it.start }
            assertEquals(starts.sorted(), starts)
        }
    }
}
