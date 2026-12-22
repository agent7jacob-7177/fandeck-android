package com.code7.fandeck.data.content

import com.code7.fandeck.data.model.AllCompetitions
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.PartialDate
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AllCompetitionsTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

    @Test
    fun decodesFullAllCompetitionsBlock() {
        val raw =
            """
            {
              "id": "Q11571",
              "name": "Cristiano Ronaldo",
              "sport": "soccer",
              "reviewed": true,
              "all_competitions": {
                "goals": 989,
                "appearances": 1351,
                "league_goals": 611,
                "league_appearances": 772,
                "country_goals": 146,
                "country_appearances": 234,
                "as_of": "2026-12-12",
                "source_url": "https://en.wikipedia.org/wiki/Cristiano_Ronaldo#Career_statistics",
                "revid": 1391448785
              }
            }
            """.trimIndent()

        val athlete = json.decodeFromString<Athlete>(raw)
        assertEquals(
            AllCompetitions(
                goals = 989,
                appearances = 1351,
                leagueGoals = 611,
                leagueAppearances = 772,
                countryGoals = 146,
                countryAppearances = 234,
                asOf = PartialDate("2026-12-12"),
                sourceUrl = "https://en.wikipedia.org/wiki/Cristiano_Ronaldo#Career_statistics",
                revid = 1391448785L,
            ),
            athlete.allCompetitions,
        )
    }

    @Test
    fun decodesGoalsOnlyAllCompetitionsBlock() {
        val raw =
            """
            {
              "id": "Q1",
              "name": "Minimal Scorer",
              "sport": "soccer",
              "reviewed": true,
              "all_competitions": {
                "goals": 412
              }
            }
            """.trimIndent()

        val ac = json.decodeFromString<Athlete>(raw).allCompetitions
        assertEquals(AllCompetitions(goals = 412), ac)
        assertNull(ac?.appearances)
        assertNull(ac?.asOf)
        assertNull(ac?.sourceUrl)
        assertNull(ac?.revid)
    }

    @Test
    fun decodesAthleteWithoutAllCompetitionsAsNull() {
        val raw =
            """
            {
              "id": "Q12897",
              "name": "Pelé",
              "sport": "soccer",
              "reviewed": true
            }
            """.trimIndent()

        val athlete = json.decodeFromString<Athlete>(raw)
        assertNull(athlete.allCompetitions)
    }
}
