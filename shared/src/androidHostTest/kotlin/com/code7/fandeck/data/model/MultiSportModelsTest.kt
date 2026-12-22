package com.code7.fandeck.data.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MultiSportModelsTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun readFixture(path: String): String =
        javaClass
            .classLoader
            .getResource("fixtures/multi_sport/$path")
            ?.readText()
            ?: throw AssertionError("Missing fixture: $path")

    @Test
    fun `kohli has three scopes and ODI runs 15449`() {
        val athlete = json.decodeFromString(Athlete.serializer(), readFixture("cricket.json"))
        assertEquals("Q213854", athlete.id)
        assertEquals("Virat Kohli", athlete.name)
        assertEquals(3, athlete.careerStats.size)
        val scopes = athlete.careerStats.map { it.scope }.toSet()
        assertEquals(setOf("Test", "ODI", "T20I"), scopes)
        val odi = athlete.careerStats.find { it.scope == "ODI" }
        assertNotNull(odi)
        assertEquals("15449", odi!!.stats["runs"])
    }

    @Test
    fun `lebron has 22 NBA All-Star awards`() {
        val athlete = json.decodeFromString(Athlete.serializer(), readFixture("basketball.json"))
        assertEquals("Q36159", athlete.id)
        val allStarCount = athlete.awards.count { it.name == "NBA All-Star" }
        assertEquals(22, allStarCount)
    }

    @Test
    fun `alcaraz has Ranking scope and plays`() {
        val athlete = json.decodeFromString(Athlete.serializer(), readFixture("tennis.json"))
        assertEquals("Q85518537", athlete.id)
        val ranking = athlete.careerStats.find { it.scope == "Ranking" }
        assertNotNull(ranking)
        val singles = athlete.careerStats.find { it.scope == "Singles" }
        assertNotNull(singles)
        assertEquals("329-70", singles!!.stats["win_loss"])
        assertEquals("Right-handed", athlete.plays)
    }

    @Test
    fun `yamamoto era is 2 61`() {
        val athlete = json.decodeFromString(Athlete.serializer(), readFixture("baseball.json"))
        assertEquals("Q30935992", athlete.id)
        val mlb = athlete.careerStats.find { it.scope == "MLB" }
        assertNotNull(mlb)
        assertEquals("2.61", mlb!!.stats["era"])
    }

    @Test
    fun `mahomes through is 2026 week 15`() {
        val athlete = json.decodeFromString(Athlete.serializer(), readFixture("american_football.json"))
        assertEquals("Q19667998", athlete.id)
        val nfl = athlete.careerStats.find { it.scope == "NFL" }
        assertNotNull(nfl)
        assertEquals("2026 week 15", nfl!!.through)
    }

    @Test
    fun `ten sport packs with five featured`() {
        val index = json.decodeFromString(ContentIndex.serializer(), readFixture("index_example.json"))
        assertEquals(10, index.sportPacks.size)
        assertEquals(5, index.sportPacks.count { it.featured })
        // Verify all are usable
        assertTrue(index.sportPacks.all { it.usable })
    }

    @Test
    fun `card profiles baseball two_way first and last profile empty positions`() {
        val index = json.decodeFromString(ContentIndex.serializer(), readFixture("index_example.json"))
        val baseball = index.sports.find { it.id == "baseball" }
        assertNotNull(baseball)
        val profiles = baseball!!.cardProfiles
        assertEquals(3, profiles.size)
        assertEquals("two-way", profiles[0].id)
        assertTrue(profiles.last().positions.isEmpty())

        // Last profile of each sport has empty positions
        val cricket = index.sports.find { it.id == "cricket" }
        assertTrue(
            cricket!!
                .cardProfiles
                .last()
                .positions
                .isEmpty(),
        )

        val basketball = index.sports.find { it.id == "basketball" }
        assertTrue(
            basketball!!
                .cardProfiles
                .last()
                .positions
                .isEmpty(),
        )

        val tennis = index.sports.find { it.id == "tennis" }
        assertTrue(
            tennis!!
                .cardProfiles
                .last()
                .positions
                .isEmpty(),
        )

        val americanFootball = index.sports.find { it.id == "american_football" }
        assertTrue(
            americanFootball!!
                .cardProfiles
                .last()
                .positions
                .isEmpty(),
        )
    }

    @Test
    fun `the published index parses and is unchanged for soccer`() {
        val text = repoFile("content/v1/index.json").readText()
        val index = json.decodeFromString(ContentIndex.serializer(), text)
        assertTrue(index.packs.any { it.sport == "soccer" })
        assertEquals(emptyList<CardProfile>(), index.sports.single { it.id == "soccer" }.cardProfiles)
    }

    @Test
    fun `the fixtures are the ones of the contract`() {
        val names = listOf("american_football", "baseball", "basketball", "cricket", "index_example", "tennis")
        for (name in names) {
            assertEquals(repoFile("docs/fixtures/multi_sport/$name.json").readText(), readFixture("$name.json"))
        }
    }

    /** A file of the repository; Gradle runs the tests in the module's directory. */
    private fun repoFile(path: String): File =
        generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, path) }.first { it.exists() }

    @Test
    fun `soccer sport config has no card profiles`() {
        // Verify soccer is unchanged
        val jsonStr =
            """
            {
              "schema_version": 1,
              "sports": [
                {
                  "id": "soccer",
                  "name": "Soccer",
                  "position_label": "Position",
                  "team_stat_keys": [
                    {"key": "appearances", "label": "Appearances"},
                    {"key": "goals", "label": "Goals"}
                  ],
                  "card_stat_keys": ["appearances", "goals"]
                }
              ],
              "packs": [
                {"sport": "soccer", "pack_version": 1, "count": 300, "path": "soccer/pack.json"}
              ]
            }
            """.trimIndent()
        val index = json.decodeFromString(ContentIndex.serializer(), jsonStr)
        assertEquals(1, index.sports.size)
        val soccer = index.sports[0]
        assertEquals("soccer", soccer.id)
        assertEquals(emptyList<CardProfile>(), soccer.cardProfiles)
        assertEquals(emptyList<SportPackRef>(), index.sportPacks)
    }
}
