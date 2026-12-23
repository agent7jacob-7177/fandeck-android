package com.code7.fandeck.data.wikidata

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Photo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** The same `data_rules.json` is checked against the Python rules in `test_wikidata_map.py`. */
class DataRulesTest {
    private val fixture: JsonObject =
        Json
            .parseToJsonElement(checkNotNull(javaClass.getResource("/fixtures/rules/data_rules.json")).readText())
            .jsonObject

    private fun table(name: String): Map<String, Map<String, String?>> =
        fixture.getValue(name).jsonObject.mapValues { (_, sport) ->
            sport.jsonObject.mapValues { it.value.jsonPrimitive.contentOrNull }
        }

    private fun cases(name: String): List<JsonObject> = fixture.getValue(name).jsonArray.map { it.jsonObject }

    private fun JsonObject.list(key: String) = getValue(key).jsonArray.map { it.jsonPrimitive.content }

    @Test
    fun `the tables are the Python ones`() {
        assertEquals(table("positions"), DataRules.positions)
        assertEquals(table("aliases"), DataRules.aliases)
        assertEquals(table("archaic"), DataRules.archaic)
    }

    @Test
    fun `shared position cases`() {
        for (case in cases("position_cases")) {
            val sport = case.getValue("sport").jsonPrimitive.content
            assertEquals(case.toString(), case.list("out"), DataRules.normalisePositions(case.list("in"), sport))
        }
    }

    @Test
    fun `shared credit cases`() {
        for (case in cases("credit_cases")) {
            val input = case.getValue("in").jsonPrimitive.content
            assertEquals(case.toString(), case.getValue("out").jsonPrimitive.contentOrNull, DataRules.credit(input))
        }
        assertEquals(null, DataRules.credit(null))
    }

    @Test
    fun `multi-sport positions fixture matches the docs copy and every case passes`() {
        val resourceText = checkNotNull(javaClass.getResource("/fixtures/multi_sport/positions.json")).readText()
        assertEquals(repoFile("docs/fixtures/multi_sport/positions.json").readText(), resourceText)
        val fixtureCases = Json.parseToJsonElement(resourceText).jsonArray.map { it.jsonObject }
        for (case in fixtureCases) {
            val sport = case.getValue("sport").jsonPrimitive.content
            assertEquals(
                case.toString(),
                case.list("expected"),
                DataRules.normalisePositions(case.list("input"), sport),
            )
        }
    }

    @Test
    fun `unknown sports keep non-number labels while tennis is always empty`() {
        assertEquals(listOf("forward"), DataRules.normalisePositions(listOf("10", "forward"), "other"))
        assertEquals(emptyList<String>(), DataRules.normalisePositions(listOf("singles player", "center"), "tennis"))
    }

    @Test
    fun `a cached athlete gets the rules`() {
        val photo = Photo("https://c/a.jpg", "https://c/File:A.jpg", "Unknown authorUnknown author", "CC0")
        val raw =
            Athlete(
                id = "Q1",
                name = "A",
                sport = "soccer",
                reviewed = false,
                positions = listOf("wing half", "10"),
                photo = photo,
            )
        val cleaned = AthleteMapper.applyDataRules(raw)
        assertEquals(listOf("attacking midfielder"), cleaned.positions)
        assertEquals(photo.copy(credit = "Unknown author"), cleaned.photo)
    }

    /** A file of the repository; Gradle runs the tests in the module's directory. */
    private fun repoFile(path: String): File =
        generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, path) }.first { it.exists() }
}
