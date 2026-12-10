package com.code7.fandeck.data.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ModelsTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun readResource(path: String): String {
        val url = javaClass.classLoader.getResource(path)!!
        return url.openStream().bufferedReader().use { it.readText() }
    }

    @Test
    fun indexDecodes() {
        val jsonStr = readResource("fixtures/index.json")
        val index = json.decodeFromString(ContentIndex.serializer(), jsonStr)
        assertEquals(5, index.sports.size)
        assertEquals(1, index.packs.size)
        val soccer = index.sports.find { it.id == "soccer" }
        assertNotNull(soccer)
        val teamKeys = soccer!!.teamStatKeys.map { it.key }
        assertEquals(setOf("appearances", "goals"), teamKeys.toSet())
    }

    @Test
    fun packDecodes() {
        val jsonStr = readResource("fixtures/soccer/pack.json")
        val pack = json.decodeFromString(Pack.serializer(), jsonStr)
        assertEquals(3, pack.athletes.size)
        pack.athletes.forEach { athlete ->
            assertEquals(true, athlete.reviewed)
            val review = athlete.review
            assertNotNull(review)
            assertEquals(ReviewStatus.APPROVED, review!!.status)
            assertEquals(3, athlete.facts.size)
        }
    }

    @Test
    fun expectedAthleteQ615Decodes() {
        val jsonStr = readResource("fixtures/expected/athlete_Q615.json")
        val athlete = json.decodeFromString(Athlete.serializer(), jsonStr)
        assertEquals("Q615", athlete.id)
        assertEquals("Lionel Messi", athlete.name)
        assertEquals("soccer", athlete.sport)
        assertEquals(8, athlete.teams.size)
        val barcelona = athlete.teams.find { it.teamName == "FC Barcelona" }
        assertNotNull(barcelona)
        assertEquals(TeamKind.CLUB, barcelona!!.kind)
        val goals = barcelona.stats["goals"]
        assertNotNull(goals)
        assertEquals(474, goals)
        assertNotNull(athlete.photo)
    }

    @Test
    fun expectedAthleteQ213854Decodes() {
        val jsonStr = readResource("fixtures/expected/athlete_Q213854.json")
        val athlete = json.decodeFromString(Athlete.serializer(), jsonStr)
        assertEquals("Q213854", athlete.id)
        assertEquals("Virat Kohli", athlete.name)
        assertNull(athlete.photo)
    }

    @Test
    fun expectedAthleteQ36159Decodes() {
        val jsonStr = readResource("fixtures/expected/athlete_Q36159.json")
        val athlete = json.decodeFromString(Athlete.serializer(), jsonStr)
        assertEquals("Q36159", athlete.id)
        assertEquals("LeBron James", athlete.name)
        assertNotNull(athlete.photo)
    }

    @Test
    fun athleteRoundTrip() {
        val jsonStr = readResource("fixtures/expected/athlete_Q615.json")
        val athlete1 = json.decodeFromString(Athlete.serializer(), jsonStr)
        val encoded = json.encodeToString(Athlete.serializer(), athlete1)
        val athlete2 = json.decodeFromString(Athlete.serializer(), encoded)
        assertEquals(athlete1, athlete2)
    }

    @Test
    fun unknownExtraKeyDoesNotFail() {
        val jsonStr = readResource("fixtures/expected/athlete_Q615.json")
        val modified =
            jsonStr.replaceFirst(
                "\"id\":",
                "\"extra_key\": \"value\", \"id\":",
            )
        val athlete = json.decodeFromString(Athlete.serializer(), modified)
        assertEquals("Q615", athlete.id)
        assertEquals("Lionel Messi", athlete.name)
    }

    @Test
    fun minimalAthleteDecodes() {
        val jsonStr = """{"id":"Q1","name":"Test","sport":"other","reviewed":false,
            "countries":[],"positions":[],"teams":[],"awards":[],"facts":[],
            "events":[],"links":{},"sources":[]}"""
        val athlete = json.decodeFromString(Athlete.serializer(), jsonStr)
        assertEquals("Q1", athlete.id)
        assertEquals("Test", athlete.name)
        assertEquals("other", athlete.sport)
        assertEquals(false, athlete.reviewed)
        assertNull(athlete.birthDate)
        assertNull(athlete.deathDate)
        assertNull(athlete.birthPlace)
        assertEquals(emptyList<String>(), athlete.countries)
        assertEquals(emptyList<String>(), athlete.positions)
        assertNull(athlete.heightCm)
        assertNull(athlete.intro)
        assertNull(athlete.photo)
        assertEquals(emptyList<TeamSpell>(), athlete.teams)
        assertEquals(emptyList<Award>(), athlete.awards)
        assertEquals(emptyList<Fact>(), athlete.facts)
        assertEquals(emptyList<Event>(), athlete.events)
        assertEquals(Links(), athlete.links)
        assertEquals(emptyList<String>(), athlete.sources)
        assertNull(athlete.review)
    }

    @Test
    fun athleteWithAllFields() {
        val jsonStr =
            """
            {
              "id": "Q2",
              "name": "Full Athlete",
              "description": "A full athlete",
              "sport": "soccer",
              "reviewed": true,
              "birth_date": "1990-05-15",
              "death_date": "2020-01-01",
              "birth_place": "Berlin",
              "countries": ["Germany"],
              "positions": ["forward"],
              "height_cm": 180,
              "intro": {"text": "Hello", "source_url": "https://en.wikipedia.org/wiki/Q2"},
              "photo": {"url": "https://example.com/photo.jpg", "page_url": "https://commons.wikimedia.org/wiki/File:test.jpg", "credit": "Test", "licence": "CC BY 4.0", "licence_url": "https://creativecommons.org/licenses/by/4.0/"},
              "teams": [{"team_id": "Q7156", "team_name": "FC Barcelona", "kind": "club", "start": "2020", "end": "2021", "loan": false, "stats": {"goals": 10}}],
              "awards": [{"name": "Best Player", "year": "2021"}],
              "facts": [{"text": "Great player", "source_url": "https://example.com"}],
              "events": [{"date": "2020-06-01", "kind": "debut", "text": "First game", "source_url": "https://example.com"}],
              "links": {"wikipedia": "https://en.wikipedia.org/wiki/Q2", "x": "testuser"},
              "sources": ["https://example.com"],
              "review": {"status": "approved", "checked_by": "model", "approved_by": "human", "flags": []}
            }
            """.trimIndent()
        val athlete = json.decodeFromString(Athlete.serializer(), jsonStr)
        assertEquals("Q2", athlete.id)
        assertEquals("Full Athlete", athlete.name)
        assertEquals("A full athlete", athlete.description)
        assertEquals(PartialDate("1990-05-15"), athlete.birthDate)
        assertEquals(PartialDate("2020-01-01"), athlete.deathDate)
        assertEquals("Berlin", athlete.birthPlace)
        assertEquals(180, athlete.heightCm!!)
        assertEquals("Hello", athlete.intro!!.text)
        assertEquals("CC BY 4.0", athlete.photo!!.licence)
        assertEquals("FC Barcelona", athlete.teams[0].teamName)
        assertEquals(PartialDate("2020"), athlete.teams[0].start)
        assertEquals(PartialDate("2021"), athlete.teams[0].end)
        assertEquals(10, athlete.teams[0].stats["goals"]!!)
        assertEquals("Best Player", athlete.awards[0].name)
        assertEquals(PartialDate("2021"), athlete.awards[0].year)
        assertEquals("Great player", athlete.facts[0].text)
        assertEquals(PartialDate("2020-06-01"), athlete.events[0].date)
        assertEquals(EventKind.DEBUT, athlete.events[0].kind)
        assertEquals("testuser", athlete.links.x)
        val review = athlete.review!!
        assertEquals(ReviewStatus.APPROVED, review.status)
        assertEquals("model", review.checkedBy)
    }

    @Test
    fun teamKindSerializes() {
        assertEquals("\"club\"", json.encodeToString(TeamKind.serializer(), TeamKind.CLUB))
        assertEquals("\"national\"", json.encodeToString(TeamKind.serializer(), TeamKind.NATIONAL))
        assertEquals("\"youth\"", json.encodeToString(TeamKind.serializer(), TeamKind.YOUTH))
    }

    @Test
    fun eventKindSerializes() {
        assertEquals("\"debut\"", json.encodeToString(EventKind.serializer(), EventKind.DEBUT))
        assertEquals("\"milestone\"", json.encodeToString(EventKind.serializer(), EventKind.MILESTONE))
        assertEquals("\"record\"", json.encodeToString(EventKind.serializer(), EventKind.RECORD))
        assertEquals("\"injury\"", json.encodeToString(EventKind.serializer(), EventKind.INJURY))
        assertEquals("\"retirement\"", json.encodeToString(EventKind.serializer(), EventKind.RETIREMENT))
        assertEquals("\"other\"", json.encodeToString(EventKind.serializer(), EventKind.OTHER))
    }

    @Test
    fun reviewStatusSerializes() {
        assertEquals("\"draft\"", json.encodeToString(ReviewStatus.serializer(), ReviewStatus.DRAFT))
        assertEquals("\"checked\"", json.encodeToString(ReviewStatus.serializer(), ReviewStatus.CHECKED))
        assertEquals("\"approved\"", json.encodeToString(ReviewStatus.serializer(), ReviewStatus.APPROVED))
    }

    @Test
    fun statKeyDecodes() {
        val jsonStr = """{"key":"goals","label":"Goals"}"""
        val key = json.decodeFromString(StatKey.serializer(), jsonStr)
        assertEquals("goals", key.key)
        assertEquals("Goals", key.label)
    }

    @Test
    fun packRefDecodes() {
        val jsonStr = """{"sport":"soccer","pack_version":1,"count":100,"path":"soccer/pack.json"}"""
        val ref = json.decodeFromString(PackRef.serializer(), jsonStr)
        assertEquals("soccer", ref.sport)
        assertEquals(1, ref.packVersion)
        assertEquals(100, ref.count)
        assertEquals("soccer/pack.json", ref.path)
    }

    @Test
    fun textDecodes() {
        val jsonStr = """{"text":"Hello","source_url":"https://en.wikipedia.org/wiki/Test","licence":"CC BY-SA 4.0"}"""
        val text = json.decodeFromString(Text.serializer(), jsonStr)
        assertEquals("Hello", text.text)
        assertEquals("https://en.wikipedia.org/wiki/Test", text.sourceUrl)
        assertEquals("CC BY-SA 4.0", text.licence)
    }

    @Test
    fun linksDecodes() {
        val jsonStr = """{"wikipedia":"https://en.wikipedia.org/wiki/Q1","x":"user","instagram":"user"}"""
        val links = json.decodeFromString(Links.serializer(), jsonStr)
        assertEquals("https://en.wikipedia.org/wiki/Q1", links.wikipedia)
        assertEquals("user", links.x)
        assertEquals("user", links.instagram)
        assertNull(links.officialSite)
        assertNull(links.facebook)
        assertNull(links.youtubeChannelId)
        assertNull(links.bluesky)
    }

    @Test
    fun reviewDecodes() {
        val jsonStr = """{"status":"checked","checked_by":"bot","approved_by":null,"flags":["needs_review"]}"""
        val review = json.decodeFromString(Review.serializer(), jsonStr)
        assertEquals(ReviewStatus.CHECKED, review.status)
        assertEquals("bot", review.checkedBy)
        assertNull(review.approvedBy)
        assertEquals(listOf("needs_review"), review.flags)
    }

    @Test
    fun awardWithoutYear() {
        val jsonStr = """{"name":"Golden Boy"}"""
        val award = json.decodeFromString(Award.serializer(), jsonStr)
        assertEquals("Golden Boy", award.name)
        assertNull(award.year)
    }

    @Test
    fun factWithoutSource() {
        val jsonStr = """{"text":"Some fact"}"""
        val fact = json.decodeFromString(Fact.serializer(), jsonStr)
        assertEquals("Some fact", fact.text)
        assertNull(fact.sourceUrl)
    }

    @Test
    fun eventWithoutDate() {
        val jsonStr = """{"kind":"other","text":"Misc event"}"""
        val event = json.decodeFromString(Event.serializer(), jsonStr)
        assertEquals(EventKind.OTHER, event.kind)
        assertEquals("Misc event", event.text)
        assertNull(event.date)
        assertNull(event.sourceUrl)
    }

    @Test
    fun teamSpellWithoutStats() {
        val jsonStr = """{"team_id":"Q1","team_name":"Test Team","kind":"club"}"""
        val spell = json.decodeFromString(TeamSpell.serializer(), jsonStr)
        assertEquals("Q1", spell.teamId)
        assertEquals("Test Team", spell.teamName)
        assertEquals(TeamKind.CLUB, spell.kind)
        assertNull(spell.start)
        assertNull(spell.end)
        assertEquals(false, spell.loan)
        assertEquals(emptyMap<String, Int>(), spell.stats)
    }

    @Test
    fun teamSpellWithAllFields() {
        val jsonStr = """{"team_id":"Q7156","team_name":"FC Barcelona","kind":"club",
            "start":"2020","end":"2021-06","loan":true,
            "stats":{"goals":50,"assists":30}}"""
        val spell = json.decodeFromString(TeamSpell.serializer(), jsonStr)
        assertEquals("Q7156", spell.teamId)
        assertEquals("FC Barcelona", spell.teamName)
        assertEquals(TeamKind.CLUB, spell.kind)
        assertEquals(PartialDate("2020"), spell.start)
        assertEquals(PartialDate("2021-06"), spell.end)
        assertEquals(true, spell.loan)
        assertEquals(50, spell.stats["goals"]!!)
        assertEquals(30, spell.stats["assists"]!!)
    }

    @Test
    fun photoDecodes() {
        val jsonStr = """{"url":"https://example.com/photo.jpg",
            "page_url":"https://commons.wikimedia.org/wiki/File:test.jpg",
            "credit":"Photographer","licence":"CC BY 4.0",
            "licence_url":"https://creativecommons.org/licenses/by/4.0/"}"""
        val photo = json.decodeFromString(Photo.serializer(), jsonStr)
        assertEquals("https://example.com/photo.jpg", photo.url)
        assertEquals("Photographer", photo.credit)
        assertEquals("CC BY 4.0", photo.licence)
    }

    @Test
    fun contentIndexMinimal() {
        val jsonStr = """{"schema_version":1,"sports":[],"packs":[]}"""
        val index = json.decodeFromString(ContentIndex.serializer(), jsonStr)
        assertEquals(1, index.schemaVersion)
        assertEquals(emptyList<SportConfig>(), index.sports)
        assertEquals(emptyList<PackRef>(), index.packs)
    }

    @Test
    fun sportConfigMinimal() {
        val jsonStr = """{"id":"test","name":"Test Sport","position_label":"Pos"}"""
        val sport = json.decodeFromString(SportConfig.serializer(), jsonStr)
        assertEquals("test", sport.id)
        assertEquals("Test Sport", sport.name)
        assertEquals("Pos", sport.positionLabel)
        assertEquals(emptyList<String>(), sport.wikidataSportQids)
        assertEquals(emptyList<StatKey>(), sport.teamStatKeys)
        assertEquals(emptyList<String>(), sport.cardStatKeys)
    }

    @Test
    fun packMinimal() {
        val jsonStr = """{"pack_version":1,"sport":"soccer","athletes":[]}"""
        val pack = json.decodeFromString(Pack.serializer(), jsonStr)
        assertEquals(1, pack.packVersion)
        assertEquals("soccer", pack.sport)
        assertEquals(emptyList<Athlete>(), pack.athletes)
    }
}
