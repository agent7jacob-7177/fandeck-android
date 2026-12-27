package com.code7.fandeck.work

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Award
import com.code7.fandeck.data.model.CareerStats
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.PinSnapshot
import com.code7.fandeck.data.user.RecordedChange
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.data.wikidata.WikidataApi
import com.code7.fandeck.data.wikidata.WikimediaClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PinnedStatsCheckTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val sports: List<SportConfig> =
        json.decodeFromString(ContentIndex.serializer(), fixture("multi_sport/index_example.json")).sports
    private lateinit var db: FanDeckDatabase
    private lateinit var users: UserRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, FanDeckDatabase::class.java).allowMainThreadQueries().build()
        users = UserRepository(db.userDao())
    }

    @After
    fun teardown() = db.close()

    private fun fixture(name: String): String = javaClass.classLoader!!.getResource("fixtures/$name")!!.readText()

    private fun pin(): Pin = runBlocking { users.pins.first().single() }

    private fun check(
        entityJson: String,
        labelsJson: String,
        notifier: PinNotifier,
        followed: Set<String> = Sports.ALL.toSet(),
        packAthlete: ((String) -> Athlete?)? = null,
    ): PinnedStatsCheck {
        val engine =
            MockEngine { request ->
                val props = request.url.parameters["props"].orEmpty()
                respond(if (props == "labels") labelsJson else entityJson)
            }
        val api = WikidataApi(WikimediaClient(engine, "1.0", Dispatchers.IO), json)
        return PinnedStatsCheck(
            users,
            api,
            { sports },
            { notifier },
            FakeMorning(),
            packAthlete ?: { null },
            { followed },
        )
    }

    private class FakeNotifier(
        private val badgeText: String = "Updated",
    ) : PinNotifier {
        val posted = mutableListOf<Pair<Pin, List<StatsChange>>>()

        override fun post(
            pin: Pin,
            changes: List<StatsChange>,
        ) {
            posted += pin to changes
        }

        override fun badge(changes: List<StatsChange>): String = badgeText
    }

    @Test
    fun defaultPackAthleteIsNone() =
        runBlocking {
            users.pin(Athlete(id = "Q213854", name = "Virat Kohli", sport = "cricket", reviewed = true), notify = true)
            val notifier = FakeNotifier()
            val runner =
                check(
                    fixture("wikidata/entity_Q213854.json"),
                    fixture("wikidata/labels_Q213854.json"),
                    notifier,
                )

            assertTrue(runner.run())

            assertEquals(emptyList<CareerStats>(), pin().snapshot!!.careerStats)
            assertTrue(notifier.posted.isEmpty())
        }

    @Test
    fun takesCareerStatsFromPackAthleteAndDetectsChanges() =
        runBlocking {
            val packKohli = json.decodeFromString(Athlete.serializer(), fixture("multi_sport/cricket.json"))
            users.pin(packKohli, notify = true)
            var currentPack = packKohli
            val notifier = FakeNotifier(badgeText = "+214 runs")
            val runner =
                check(fixture("wikidata/entity_Q213854.json"), fixture("wikidata/labels_Q213854.json"), notifier) {
                    if (it == "Q213854") currentPack else null
                }

            assertTrue(runner.run())
            assertEquals(packKohli.careerStats, pin().snapshot!!.careerStats)
            assertTrue(notifier.posted.isEmpty())

            val updatedStats =
                packKohli.careerStats.map { block ->
                    if (block.scope == "Test") {
                        block.copy(stats = block.stats + ("runs" to "9444"))
                    } else {
                        block
                    }
                }
            currentPack = packKohli.copy(careerStats = updatedStats)

            assertTrue(runner.run())
            assertEquals(1, notifier.posted.size)
            assertEquals(
                listOf(StatsChange.CareerStatChanged("Test", "runs", "9230", "9444")),
                notifier.posted.single().second,
            )
            assertEquals("+214 runs", pin().badge)
            assertEquals(updatedStats, pin().snapshot!!.careerStats)
        }

    @Test
    fun emptyWikidataCareerWithPackCareerStatsKeepsOldTeamsAndAwards() =
        runBlocking {
            val packKohli = json.decodeFromString(Athlete.serializer(), fixture("multi_sport/cricket.json"))
            users.pin(packKohli, notify = true)
            val oldTeams =
                listOf(
                    TeamSpell(
                        teamId = "Q1403435",
                        teamName = "Royal Challengers Bengaluru",
                        kind = TeamKind.CLUB,
                        start = PartialDate("2008"),
                    ),
                )
            val oldAwards = listOf(Award("Padma Shri", PartialDate("2017")))
            users.setSnapshot(
                "Q213854",
                PinSnapshot(
                    teams = oldTeams,
                    awards = oldAwards,
                    awardsVersion = PinSnapshot.AWARDS_VERSION,
                    careerStats = packKohli.careerStats,
                ),
            )

            val updatedStats =
                packKohli.careerStats.map { block ->
                    if (block.scope == "Test") block.copy(stats = block.stats + ("runs" to "9444")) else block
                }
            val updatedPack = packKohli.copy(careerStats = updatedStats)
            val brokenEntity = """{"entities":{"Q213854":{"id":"Q213854","type":"item","claims":{}}}}"""
            val notifier = FakeNotifier(badgeText = "+214 runs")

            assertTrue(check(brokenEntity, """{"entities":{}}""", notifier) { updatedPack }.run())

            assertEquals(1, notifier.posted.size)
            assertEquals(
                listOf(StatsChange.CareerStatChanged("Test", "runs", "9230", "9444")),
                notifier.posted.single().second,
            )
            val saved = pin().snapshot!!
            assertEquals(oldTeams, saved.teams)
            assertEquals(oldAwards, saved.awards)
            assertEquals(updatedStats, saved.careerStats)

            // Next run when Wikidata recovers must not announce old teams/awards as new.
            val recoveryNotifier = FakeNotifier()
            val (recoveredEntity, recoveredLabels) = recoveredKohliPayload()
            assertTrue(check(recoveredEntity, recoveredLabels, recoveryNotifier) { updatedPack }.run())
            assertTrue(recoveryNotifier.posted.isEmpty())
        }

    @Test
    fun anEmptyAnswerRightAfterTheUpdateKeepsTheOldVersionSoRecoveryIsQuiet() =
        runBlocking {
            val packKohli = json.decodeFromString(Athlete.serializer(), fixture("multi_sport/cricket.json"))
            users.pin(packKohli, notify = true)
            users.setSnapshot(
                "Q213854",
                PinSnapshot(awards = listOf(Award("Padma Shri", PartialDate("2017"))), awardsVersion = 2),
            )
            val brokenEntity = """{"entities":{"Q213854":{"id":"Q213854","type":"item","claims":{}}}}"""
            val notifier = FakeNotifier()

            assertTrue(check(brokenEntity, """{"entities":{}}""", notifier) { packKohli }.run())
            val (entity, labels) = recoveredKohliPayload()
            assertTrue(check(entity, labels, notifier) { packKohli }.run())

            assertTrue(notifier.posted.isEmpty())
            assertEquals(PinSnapshot.AWARDS_VERSION, pin().snapshot!!.awardsVersion)
        }

    private fun recoveredKohliPayload(): Pair<String, String> {
        val entity =
            """
            {
              "entities": {
                "Q213854": {
                  "id": "Q213854",
                  "type": "item",
                  "claims": {
                    "P54": [
                      {
                        "mainsnak": {
                          "snaktype": "value",
                          "datavalue": {"type": "wikibase-entityid", "value": {"id": "Q1403435"}}
                        },
                        "qualifiers": {
                          "P580": [{"snaktype": "value", "datavalue": {"type": "time", "value": {"time": "+2008-00-00T00:00:00Z", "precision": 9}}}]
                        }
                      }
                    ],
                    "P166": [
                      {
                        "mainsnak": {
                          "snaktype": "value",
                          "datavalue": {"type": "wikibase-entityid", "value": {"id": "Q949225"}}
                        },
                        "qualifiers": {
                          "P585": [{"snaktype": "value", "datavalue": {"type": "time", "value": {"time": "+2017-00-00T00:00:00Z", "precision": 9}}}]
                        }
                      }
                    ]
                  }
                }
              }
            }
            """.trimIndent()
        val labels =
            """
            {
              "entities": {
                "Q1403435": {"id": "Q1403435", "labels": {"en": {"value": "Royal Challengers Bengaluru"}}},
                "Q949225": {"id": "Q949225", "labels": {"en": {"value": "Padma Shri"}}}
              }
            }
            """.trimIndent()
        return entity to labels
    }

    @Test
    fun emptyBadgeDoesNotOverwriteOrSetBlankBadge() =
        runBlocking {
            val packAlcaraz = json.decodeFromString(Athlete.serializer(), fixture("multi_sport/tennis.json"))
            users.pin(packAlcaraz, notify = true)
            users.setSnapshot(
                "Q85518537",
                PinSnapshot(
                    awardsVersion = PinSnapshot.AWARDS_VERSION,
                    careerStats = listOf(CareerStats("Ranking", mapOf("current_ranking" to "3"))),
                ),
            )
            val updated =
                packAlcaraz.copy(
                    careerStats = listOf(CareerStats("Ranking", mapOf("current_ranking" to "2"))),
                )
            val entity = """{"entities":{"Q85518537":{"id":"Q85518537","type":"item","claims":{}}}}"""
            val notifier = FakeNotifier(badgeText = "")

            assertTrue(check(entity, """{"entities":{}}""", notifier) { updated }.run())
            assertEquals(null, pin().badge)
        }

    /** Kohli pinned with alerts and his first snapshot saved; returns the pack athlete with 214 more Test runs. */
    private suspend fun kohliWithAChange(): Athlete {
        val packKohli = json.decodeFromString(Athlete.serializer(), fixture("multi_sport/cricket.json"))
        users.pin(packKohli, notify = true)
        val first =
            check(fixture("wikidata/entity_Q213854.json"), fixture("wikidata/labels_Q213854.json"), FakeNotifier()) {
                packKohli
            }
        assertTrue(first.run())
        val updated =
            packKohli.careerStats.map { block ->
                if (block.scope == "Test") block.copy(stats = block.stats + ("runs" to "9444")) else block
            }
        return packKohli.copy(careerStats = updated)
    }

    @Test
    fun announcedChangesAreRecordedWithThePinAndTheNextOnesMerge() =
        runBlocking {
            val updated = kohliWithAChange()
            val notifier = FakeNotifier()
            val runner =
                check(fixture("wikidata/entity_Q213854.json"), fixture("wikidata/labels_Q213854.json"), notifier) {
                    updated
                }

            assertTrue(runner.run())

            val recorded = users.recordedChanges("Q213854").single()
            assertEquals(RecordedChange.KIND_CAREER, recorded.kind)
            assertEquals("9230", recorded.old)
            assertEquals("9444", recorded.new)
            assertEquals(recorded, pin().recordedChanges.single())
        }

    @Test
    fun aChangeTheNotifierDoesNotNameIsNotRecorded() =
        runBlocking {
            val updated = kohliWithAChange()
            val silent =
                object : PinNotifier {
                    override fun post(
                        pin: Pin,
                        changes: List<StatsChange>,
                    ) = Unit

                    override fun announces(
                        pin: Pin,
                        change: StatsChange,
                    ) = false

                    override fun badge(changes: List<StatsChange>) = ""
                }

            check(fixture("wikidata/entity_Q213854.json"), fixture("wikidata/labels_Q213854.json"), silent) {
                updated
            }.run()

            assertTrue(users.recordedChanges("Q213854").isEmpty())
        }

    @Test
    fun aSwitchedOffSportSendsNothingAndComesBackWhenSwitchedOn() =
        runBlocking {
            val updated = kohliWithAChange()
            val notifier = FakeNotifier()
            val entity = fixture("wikidata/entity_Q213854.json")
            val labels = fixture("wikidata/labels_Q213854.json")

            assertTrue(check(entity, labels, notifier, followed = setOf("soccer")) { updated }.run())
            assertTrue(notifier.posted.isEmpty())
            assertTrue(users.recordedChanges("Q213854").isEmpty())
            // The pin, its alerts and its snapshot stay as they were.
            assertTrue(pin().notify)
            assertEquals(null, pin().badge)

            assertTrue(check(entity, labels, notifier) { updated }.run())
            assertEquals(1, notifier.posted.size)
            assertEquals(1, users.recordedChanges("Q213854").size)
        }
}
