package com.code7.fandeck.domain

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.CareerStats
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.PartialDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class SportCardStatsTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun fixture(name: String): String =
        javaClass.classLoader!!
            .getResource("fixtures/multi_sport/$name")
            ?.readText()
            ?: throw AssertionError("Missing fixture: $name")

    private val index = json.decodeFromString(ContentIndex.serializer(), fixture("index_example.json"))

    private val athletes: Map<String, Athlete> =
        (
            listOf("cricket", "basketball", "tennis", "baseball", "american_football")
                .map { json.decodeFromString(Athlete.serializer(), fixture("$it.json")) } +
                json.decodeFromString(ListSerializer, fixture("card_athletes.json"))
        ).associateBy { it.id }

    private fun statsOf(athlete: Athlete): SportCardStats? =
        sportCardStats(
            athlete,
            index.sports.single {
                it.id ==
                    athlete.sport
            },
        )

    private fun repoFile(path: String): File =
        generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, path) }.first { it.exists() }

    private val cards: JsonArray =
        json
            .parseToJsonElement(
                repoFile("docs/design/multi-sport/cards.json").readText(),
            ).jsonArray

    /** The wording of the approved cards where it differs from the profile label of the index example. */
    private fun cardLabel(
        label: String,
        card: JsonObject,
    ): String =
        when (label) {
            "Titles" -> {
                card
                    .getValue("scope")
                    .jsonPrimitive.content
                    .substringBefore(' ') + " titles"
            }

            "MVP awards" -> {
                if (card.getValue("sport").jsonPrimitive.content == "baseball") "AL MVP" else label
            }

            "Pro Bowls" -> {
                "Pro Bowl"
            }

            else -> {
                label
            }
        }

    @Test
    fun `the ten approved cards come out as designed`() {
        for (card in cards.map { it.jsonObject }) {
            val name = card.getValue("name").jsonPrimitive.content
            val athlete = athletes.getValue(card.getValue("qid").jsonPrimitive.content)
            val stats = statsOf(athlete) ?: throw AssertionError("no stats for $name")
            val big = card.getValue("big").jsonArray.map { it.jsonArray }
            val tiles = card.getValue("tiles").jsonArray.map { it.jsonArray }
            assertEquals(
                name,
                big.map { it[0].jsonPrimitive.content to it[1].jsonPrimitive.content },
                stats.hero.map {
                    it.value to
                        cardLabel(it.label, card)
                },
            )
            assertEquals(
                name,
                big.map { parts(it[2]) },
                stats.hero.map { h ->
                    h.parts.map {
                        it.label to
                            it.value.replace(",", "").toInt()
                    }
                },
            )
            assertEquals(
                name,
                tiles.map { it[0].jsonPrimitive.content to it[1].jsonPrimitive.content },
                stats.tiles.map { cardLabel(it.label, card) to it.value },
            )
            assertEquals(name, card.getValue("scope").jsonPrimitive.content, stats.covers)
        }
    }

    private fun parts(element: kotlinx.serialization.json.JsonElement): List<Pair<String, Int>> =
        if (element is JsonNull) {
            emptyList()
        } else {
            element.jsonArray.map { it.jsonArray[0].jsonPrimitive.content to it.jsonArray[1].jsonPrimitive.int }
        }

    @Test
    fun `a sum names the scopes when the athlete lacks a block`() {
        val kohli = athletes.getValue("Q213854")
        val noT20 = kohli.copy(careerStats = kohli.careerStats.filter { it.scope != "T20I" })
        val stats = statsOf(noT20)!!
        assertEquals("24,679", stats.hero.single().value)
        assertEquals(
            listOf("Test", "ODI"),
            stats.hero
                .single()
                .parts
                .map { it.label },
        )
        assertEquals("Test and ODI · 14 Dec 2026", stats.covers)
    }

    @Test
    fun `a sum is left out when a block lacks the key`() {
        val kohli = athletes.getValue("Q213854")
        val odi = kohli.careerStats.single { it.scope == "ODI" }
        val without: CareerStats = odi.copy(stats = odi.stats - "matches")
        val stats =
            statsOf(
                kohli.copy(
                    careerStats =
                        kohli.careerStats.map {
                            if (it.scope ==
                                "ODI"
                            ) {
                                without
                            } else {
                                it
                            }
                        },
                ),
            )!!
        assertEquals(listOf("Hundreds", "ODI average"), stats.tiles.map { it.label })
    }

    @Test
    fun `no profile or no numbers gives no block`() {
        val kohli = athletes.getValue("Q213854")
        assertNull(sportCardStats(kohli, null))
        assertNull(statsOf(kohli.copy(careerStats = emptyList())))
        assertNotNull(statsOf(kohli))
    }

    @Test
    fun `a missing Grand Slam counts 0 and awards without a match are skipped`() {
        val stats = statsOf(athletes.getValue("Q26840238"))!!
        assertEquals("6", stats.hero.single().value)
        assertEquals(
            listOf("French" to "4", "Wimbledon" to "1", "US" to "1"),
            stats.hero.single().parts.map {
                it.label to
                    it.value
            },
        )
        val lebron = athletes.getValue("Q36159")
        val noTitles = statsOf(lebron.copy(awards = lebron.awards.filter { it.name != "NBA champion" }))!!
        assertEquals(listOf("Rebounds", "Assists", "Games", "MVP awards", "All-Star"), noTitles.tiles.map { it.label })
    }

    @Test
    fun `without a Grand Slam title the card leads with singles titles, then the record`() {
        val swiatek = athletes.getValue("Q26840238")
        val singles = swiatek.careerStats.single { it.scope == "Singles" }
        val none = singles.stats.mapValues { (key, value) -> if (key in SLAMS) "0" else value }

        fun card(stats: Map<String, String>) =
            statsOf(swiatek.copy(careerStats = listOf(singles.copy(stats = stats + ("win_loss" to "20-16")))))!!

        val titles = card(none + ("singles_titles" to "11"))
        assertEquals(listOf(SportHero("Singles titles", "11")), titles.hero)
        assertEquals(listOf("Won–lost", "Best rank"), titles.tiles.map { it.label })
        assertEquals("Singles", titles.covers.substringBefore(" · "))

        val record = card(none + ("singles_titles" to "0"))
        assertEquals(listOf(SportHero("Won–lost", "20–16")), record.hero)
        assertEquals(listOf("Singles titles", "Best rank"), record.tiles.map { it.label })
    }

    @Test
    fun `the date of a partial as_of is shown as month or year`() {
        val judge = athletes.getValue("Q16234676")
        val mlb = judge.careerStats.single().copy(asOf = PartialDate("2026-12"), through = null)
        assertEquals("MLB regular season · Dec 2026", statsOf(judge.copy(careerStats = listOf(mlb)))!!.covers)
    }

    private companion object {
        val SLAMS = setOf("australian_open_titles", "french_open_titles", "wimbledon_titles", "us_open_titles")
        val ListSerializer = kotlinx.serialization.builtins.ListSerializer(Athlete.serializer())
    }
}
