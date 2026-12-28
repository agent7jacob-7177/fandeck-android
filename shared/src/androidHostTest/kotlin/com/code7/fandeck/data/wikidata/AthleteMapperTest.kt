package com.code7.fandeck.data.wikidata

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.Photo
import com.code7.fandeck.data.model.TeamKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AthleteMapperTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val sports = json.decodeFromString<ContentIndex>(text("index.json")).sports

    private fun text(path: String): String = checkNotNull(javaClass.getResource("/fixtures/$path")).readText()

    private fun obj(text: String): JsonObject = json.parseToJsonElement(text).jsonObject

    private fun fixture(path: String): JsonObject = obj(text(path))

    private fun entityOf(qid: String): JsonObject =
        fixture("wikidata/entity_$qid.json")
            .getValue("entities")
            .jsonObject
            .getValue(qid)
            .jsonObject

    private fun labelsOf(qid: String): Map<String, String> =
        fixture("wikidata/labels_$qid.json")
            .getValue("entities")
            .jsonObject
            .mapNotNull { (id, item) ->
                item.jsonObject["labels"]
                    ?.jsonObject
                    ?.get("en")
                    ?.jsonObject
                    ?.get("value")
                    ?.jsonPrimitive
                    ?.content
                    ?.let { id to it }
            }.toMap()

    private fun imageInfoOf(qid: String): JsonObject =
        fixture("commons/imageinfo_$qid.json")
            .getValue("query")
            .jsonObject
            .getValue("pages")
            .jsonObject.values
            .first()
            .jsonObject
            .getValue("imageinfo")
            .let { it as JsonArray }
            .first()
            .jsonObject

    private fun mapped(qid: String): Athlete =
        AthleteMapper.map(
            entity = entityOf(qid),
            labels = labelsOf(qid),
            sports = sports,
            intro = AthleteMapper.introFromSummary(fixture("wikipedia/summary_$qid.json")),
            photo = AthleteMapper.photoFromImageInfo(imageInfoOf(qid)),
        )

    private fun map(
        entity: String,
        labels: Map<String, String> = emptyMap(),
    ): Athlete = AthleteMapper.map(obj(entity), labels, sports)

    private fun firstDifference(
        expected: Athlete,
        actual: Athlete,
    ): String {
        val e = json.encodeToJsonElement(Athlete.serializer(), expected).jsonObject
        val a = json.encodeToJsonElement(Athlete.serializer(), actual).jsonObject
        val field = (e.keys + a.keys).firstOrNull { e[it] != a[it] } ?: return "none"
        return "$field: expected ${e[field]} but was ${a[field]}"
    }

    private fun statement(
        item: String,
        extra: String = "",
    ) = """{"rank":"normal","mainsnak":{"snaktype":"value","datavalue":{"value":{"id":"$item"}}}$extra}"""

    // Equality with the reference output

    @Test
    fun `fixtures map to the expected athlete`() {
        for (qid in listOf("Q615", "Q213854", "Q36159", "Q260725", "Q561004")) {
            val expected = json.decodeFromString<Athlete>(text("expected/athlete_$qid.json"))
            val actual = mapped(qid)
            assertEquals("$qid, first difference ${firstDifference(expected, actual)}", expected, actual)
        }
    }

    @Test
    fun `referenced ids are unique and in first seen order`() {
        val ids = AthleteMapper.referencedIds(entityOf("Q615"))
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.all { it.startsWith("Q") })
        assertEquals(
            listOf("Q999"),
            AthleteMapper.referencedIds(obj("""{"claims":{"P54":[${statement("Q999")}]}}""")),
        )
        val two =
            """{"claims":{"P54":[${statement("Q3")}],"P27":[${statement("Q2")}],"P19":[${statement("Q3")}]}}"""
        assertEquals(listOf("Q3", "Q2"), AthleteMapper.referencedIds(obj(two)))
    }

    // Cases from the Python tests

    @Test
    fun `messi keeps his whole career although the current team is preferred`() {
        val teams = mapped("Q615").teams
        val names = teams.map { it.teamName }
        assertTrue(teams.size >= 8)
        assertTrue("FC Barcelona" in names && "Inter Miami CF" in names)
        val barcelona = teams.first { it.teamName == "FC Barcelona" }
        assertEquals(TeamKind.CLUB, barcelona.kind)
        assertEquals(PartialDate("2004"), barcelona.start)
        assertTrue(checkNotNull(barcelona.stats["goals"]) > 400)
        val starts = teams.mapNotNull { it.start }
        assertEquals(starts.sorted(), starts)
    }

    @Test
    fun `sport and stat keys come from config`() {
        assertEquals("soccer", mapped("Q615").sport)
        val kohli = mapped("Q213854")
        assertEquals("cricket", kohli.sport)
        assertTrue(kohli.teams.all { it.stats.isEmpty() })
        assertEquals("basketball", mapped("Q36159").sport)
        assertEquals("other", map("""{"id":"Q1","claims":{}}""").sport)
    }

    @Test
    fun `awards have no exact duplicates`() {
        val awards = mapped("Q615").awards
        assertEquals(awards.size, awards.toSet().size)
    }

    @Test
    fun `photo with an unlisted licence is dropped`() {
        assertNull(mapped("Q213854").photo)
        val photo = checkNotNull(mapped("Q615").photo)
        assertTrue(photo.credit.isNotEmpty() && photo.licence.isNotEmpty())
        assertTrue(photo.pageUrl.startsWith("https://commons.wikimedia.org/wiki/File:"))
    }

    @Test
    fun `photo credit has tags removed and whitespace collapsed`() {
        val info =
            obj(
                """{"descriptionurl":"https://c/File:A.jpg","url":"https://c/a.jpg","extmetadata":{
                    "Artist":{"value":"<a href=\"x\">Jane</a>\n  <b>Doe</b>"},
                    "LicenseShortName":{"value":" cc by 2.0 "}}}""",
            )
        val photo = checkNotNull(AthleteMapper.photoFromImageInfo(info))
        assertEquals(Photo("https://c/a.jpg", "https://c/File:A.jpg", "Jane Doe", "cc by 2.0"), photo)
        assertNull(AthleteMapper.photoFromImageInfo(null))
        assertNull(AthleteMapper.photoFromImageInfo(obj("""{"url":"u"}""")))
    }

    @Test
    fun `intro needs an extract and a page url`() {
        assertNull(AthleteMapper.introFromSummary(null))
        assertNull(AthleteMapper.introFromSummary(obj("""{"extract":"x"}""")))
        assertNull(AthleteMapper.introFromSummary(obj("""{"content_urls":{"desktop":{"page":"u"}}}""")))
        assertEquals(
            "CC BY-SA 4.0",
            AthleteMapper.introFromSummary(obj("""{"extract":"x","content_urls":{"desktop":{"page":"u"}}}"""))?.licence,
        )
    }

    private fun birth(
        time: String,
        precision: Int,
    ): PartialDate? =
        map(
            """{"id":"Q1","claims":{"P569":[{"rank":"normal","mainsnak":{"snaktype":"value",
            "datavalue":{"value":{"time":"$time","precision":$precision}}}}]}}""",
        ).birthDate

    @Test
    fun `partial date follows precision`() {
        assertEquals(PartialDate("2004"), birth("+2004-00-00T00:00:00Z", 9))
        assertEquals(PartialDate("2004-07"), birth("+2004-07-00T00:00:00Z", 10))
        assertEquals(PartialDate("2004-07-01"), birth("+2004-07-01T00:00:00Z", 11))
        assertNull(birth("+1900-00-00T00:00:00Z", 7))
        assertNull(birth("-0100-00-00T00:00:00Z", 9))
        assertNull(map("""{"id":"Q1"}""").birthDate)
    }

    @Test
    fun `teams are sorted by start with undated last and a stable order`() {
        fun spell(
            item: String,
            start: String?,
        ): String {
            val qualifier =
                start?.let {
                    val (time, precision) = it.split("|")
                    ""","qualifiers":{"P580":[{"snaktype":"value",
                    "datavalue":{"value":{"time":"$time","precision":$precision}}}]}"""
                }
            return statement(item, qualifier.orEmpty())
        }
        val entity =
            """{"id":"Q1","claims":{"P54":[${spell("Q1", null)},${spell("Q2", "+2004-07-01T00:00:00Z|11")},
            ${spell("Q3", null)},${spell("Q4", "+2004-00-00T00:00:00Z|9")},${spell("Q5", "+2003-12-00T00:00:00Z|10")},
            ${spell("Q6", "+2004-07-00T00:00:00Z|10")},${spell("Q7", "+2004-00-00T00:00:00Z|9")}]}}"""
        val labels = (1..7).associate { "Q$it" to "Team $it" }
        assertEquals(listOf("Q5", "Q4", "Q7", "Q6", "Q2", "Q1", "Q3"), map(entity, labels).teams.map { it.teamId })
    }

    @Test
    fun `team kind comes from the label`() {
        assertEquals(TeamKind.YOUTH, AthleteMapper.teamKind("Argentina national under-20 football team"))
        assertEquals(TeamKind.YOUTH, AthleteMapper.teamKind("Spain U21"))
        assertEquals(TeamKind.NATIONAL, AthleteMapper.teamKind("India national cricket team"))
        assertEquals(TeamKind.CLUB, AthleteMapper.teamKind("FC Barcelona"))
        assertEquals(TeamKind.CLUB, AthleteMapper.teamKind("FC Barcelona B"))
        assertEquals(TeamKind.CLUB, AthleteMapper.teamKind("Nationals Park Rangers"))

        // Non-senior national sides
        assertEquals(TeamKind.YOUTH, AthleteMapper.teamKind("Scotland B national football team"))
        assertEquals(TeamKind.YOUTH, AthleteMapper.teamKind("Ghana A' national football team"))
        assertEquals(TeamKind.YOUTH, AthleteMapper.teamKind("Ghana A’ national football team"))
        assertEquals(TeamKind.YOUTH, AthleteMapper.teamKind("Turkey A2 national football team"))
        assertEquals(TeamKind.YOUTH, AthleteMapper.teamKind("England national association football C team"))
        assertEquals(TeamKind.YOUTH, AthleteMapper.teamKind("Germany national football B team"))
        assertEquals(TeamKind.YOUTH, AthleteMapper.teamKind("Turkey national youth football team"))
        assertEquals(TeamKind.YOUTH, AthleteMapper.teamKind("Denmark League XI national football team"))

        // Senior national sides that must stay national
        assertEquals(TeamKind.NATIONAL, AthleteMapper.teamKind("Brazil men's national football team"))
        assertEquals(TeamKind.NATIONAL, AthleteMapper.teamKind("Algeria men's national football team"))
        assertEquals(TeamKind.NATIONAL, AthleteMapper.teamKind("Czech Republic national football team"))
        assertEquals(TeamKind.NATIONAL, AthleteMapper.teamKind("Costa Rica national football team"))
        assertEquals(TeamKind.NATIONAL, AthleteMapper.teamKind("Argentina national football team"))
    }

    @Test
    fun `deprecated and no value statements are ignored`() {
        val entity =
            """{"id":"Q1","claims":{"P569":[
            {"rank":"deprecated","mainsnak":{"snaktype":"value","datavalue":{"value":{"time":"+1990-01-01T00:00:00Z","precision":11}}}},
            {"rank":"normal","mainsnak":{"snaktype":"somevalue"}},
            {"rank":"normal","mainsnak":{"snaktype":"value",
            "datavalue":{"value":{"time":"+1991-00-00T00:00:00Z","precision":9}}}}]}}"""
        val athlete = map(entity)
        assertEquals(PartialDate("1991"), athlete.birthDate)
        assertEquals(emptyList<Any>(), athlete.teams)
        assertEquals("Q1", athlete.name)
    }

    @Test
    fun `team without an english label is skipped`() {
        val entity = """{"id":"Q1","claims":{"P54":[${statement("Q999")}]}}"""
        assertEquals(emptyList<Any>(), map(entity).teams)
    }

    @Test
    fun `non history properties keep only preferred statements`() {
        val entity =
            """{"id":"Q1","claims":{"P27":[${statement("Q2")},
            {"rank":"preferred","mainsnak":{"snaktype":"value","datavalue":{"value":{"id":"Q3"}}}}]}}"""
        assertEquals(listOf("C"), map(entity, mapOf("Q2" to "B", "Q3" to "C")).countries)
    }

    @Test
    fun `height loan and wikipedia link`() {
        val unit = "http://www.wikidata.org/entity/Q11573"
        val loan =
            statement(
                "Q9",
                ""","qualifiers":{"P1642":[{"snaktype":"value","datavalue":{"value":{"id":"Q2914547"}}}]}""",
            )
        val entity =
            """{"id":"Q1","sitelinks":{"enwiki":{"title":"José Müller (a/b)"}},"claims":{
            "P2048":[{"rank":"normal","mainsnak":{"snaktype":"value","datavalue":{"value":{"amount":"+1.825","unit":"$unit"}}}}],
            "P54":[$loan]}}"""
        val athlete = map(entity, mapOf("Q9" to "Club"))
        assertEquals(182, athlete.heightCm)
        assertTrue(athlete.teams.single().loan)
        assertEquals("https://en.wikipedia.org/wiki/Jos%C3%A9_M%C3%BCller_(a%2Fb)", athlete.links.wikipedia)
        assertEquals(listOf("https://www.wikidata.org/wiki/Q1", athlete.links.wikipedia), athlete.sources)
    }

    // Malformed input

    @Test
    fun `entity without claims maps to a bare athlete`() {
        val athlete = map("""{"id":"Q7"}""")
        assertEquals("Q7", athlete.name)
        assertEquals("other", athlete.sport)
        assertEquals(emptyList<Any>(), AthleteMapper.referencedIds(obj("{}")))
        assertNotNull(map("{}"))
    }

    @Test
    fun `a team statement whose value is a string is ignored`() {
        val entity =
            """{"id":"Q1","claims":{"P54":[{"rank":"normal","mainsnak":{"snaktype":"value","datavalue":{"value":"Q5"}}}],
            "P569":"oops","P19":[1,"x",null]},"labels":[],"sitelinks":5}"""
        assertEquals(emptyList<Any>(), map(entity, mapOf("Q5" to "Team")).teams)
        assertEquals(emptyList<String>(), AthleteMapper.referencedIds(obj(entity)))
    }

    @Test
    fun `a time value with precision 7 gives no date`() {
        assertNull(birth("+1900-00-00T00:00:00Z", 7))
    }

    @Test
    fun `photoFileName prefers the preferred P18 value`() {
        val name = "Virat Kohli during the India vs Aus 4th Test match at Narendra Modi Stadium on 09 March 2023.jpg"
        assertEquals(name, AthleteMapper.photoFileName(entityOf("Q213854")))
        assertEquals(
            "LeBron James (51959977144) (cropped2).jpg",
            AthleteMapper.photoFileName(entityOf("Q36159")),
        )
    }

    @Test
    fun `photoFileName is null without a usable P18`() {
        assertNull(AthleteMapper.photoFileName(obj("{}")))
        assertNull(
            AthleteMapper.photoFileName(
                obj("""{"claims":{"P18":[{"rank":"normal","mainsnak":{"snaktype":"somevalue"}}]}}"""),
            ),
        )
        val blank = """{"claims":{"P18":[{"mainsnak":{"snaktype":"value","datavalue":{"value":""}}}]}}"""
        assertNull(AthleteMapper.photoFileName(obj(blank)))
    }

    @Test
    fun `wikipediaTitle is the enwiki sitelink title`() {
        assertEquals("Virat Kohli", AthleteMapper.wikipediaTitle(entityOf("Q213854")))
        assertNull(AthleteMapper.wikipediaTitle(obj("""{"sitelinks":{}}""")))
        assertNull(AthleteMapper.wikipediaTitle(obj("""{"sitelinks":{"enwiki":{"title":""}}}""")))
    }

    @Test
    fun `an award keeps every year of its statement`() {
        val years =
            mapped(
                "Q615",
            ).awards.filter { it.name in setOf("Ballon d'Or", "FIFA Ballon d'Or") }.map { it.year?.year }
        assertEquals(listOf(2009, 2010, 2011, 2012, 2015, 2019, 2021, 2023), years.filterNotNull().sorted())
    }

    @Test
    fun `birth place is the town and not the hospital`() {
        fun place(
            id: String,
            rank: String,
        ) = """{"rank":"$rank","mainsnak":{"snaktype":"value","datavalue":{"value":{"id":"$id"}}}}"""
        val entity = obj("""{"id":"Q1","claims":{"P19":[${place("Q3", "normal")},${place("Q2", "preferred")}]}}""")
        val labels = mapOf("Q2" to "Hospital Dr. Nélio Mendonça", "Q3" to "Funchal")
        assertEquals(listOf("Q3", "Q2"), AthleteMapper.referencedIds(entity))
        assertEquals("Funchal", AthleteMapper.map(entity, labels, sports).birthPlace)
        assertEquals("Hospital Dr. Nélio Mendonça", AthleteMapper.map(entity, labels - "Q3", sports).birthPlace)
    }

    @Test
    fun `name resolves en only, mul only, both (en wins), and neither`() {
        assertEquals(
            "En Only",
            map("""{"id":"Q1","labels":{"en":{"value":"En Only"}}}""").name,
        )
        assertEquals(
            "Novak Djokovic",
            map("""{"id":"Q5812","labels":{"mul":{"value":"Novak Djokovic"}}}""").name,
        )
        assertEquals(
            "En Wins",
            map("""{"id":"Q2","labels":{"en":{"value":"En Wins"},"mul":{"value":"Mul Loses"}}}""").name,
        )
        assertEquals(
            "Q3",
            map("""{"id":"Q3","labels":{"fr":{"value":"Fr Only"}}}""").name,
        )
        assertEquals(
            "Mul Fallback",
            map("""{"id":"Q4","labels":{"en":{"value":""},"mul":{"value":"Mul Fallback"}}}""").name,
        )
    }
}
