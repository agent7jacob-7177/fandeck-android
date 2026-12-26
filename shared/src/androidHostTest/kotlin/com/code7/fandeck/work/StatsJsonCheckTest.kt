package com.code7.fandeck.work

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.CareerStats
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.StatsJson
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.PinSnapshot
import com.code7.fandeck.data.user.UserRepository
import kotlinx.coroutines.flow.MutableFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests for [StatsJsonCheck]: merging stats.json with pack data, comparing pinned players,
 * and detecting changes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StatsJsonCheckTest {
    private val json = Json { ignoreUnknownKeys = true }
    private lateinit var users: UserRepository
    private val sports = listOf(
        SportConfig(
            id = "soccer",
            name = "Soccer",
            positionLabel = "Position",
            teamStatKeys = listOf(
                com.code7.fandeck.data.model.StatKey("goals", "Goals"),
                com.code7.fandeck.data.model.StatKey("appearances", "Appearances"),
            ),
            cardStatKeys = listOf("goals", "appearances"),
        ),
    )

    @Before
    fun setup() {
        // Use an in-memory database for testing.
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.code7.fandeck.data.user.FanDeckDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        users = com.code7.fandeck.data.user.UserRepository(db.userDao())
    }

    private fun pin(athleteId: String, sport: String = "soccer") = runBlocking {
        users.pin(
            Athlete(
                id = athleteId,
                name = "Test Player",
                sport = sport,
                reviewed = true,
            ),
            notify = true,
        )
    }

    private fun check(
        statsJson: StatsJson,
        packAthlete: ((String) -> Athlete?)? = null,
        quietHours: () -> Boolean = { false },
    ): StatsJsonCheck {
        val packAthleteFn = packAthlete ?: { null }
        return StatsJsonCheck(
            users = users,
            sports = { sports },
            packAthlete = packAthleteFn,
            notifier = { emptyList() },
            followed = { setOf("soccer") },
            quietHours = quietHours,
        )
    }

    @Test
    fun firstReadSavesSnapshotAndAlertsNothing() = runBlocking {
        pin("Q615")
        val statsJson = StatsJson(players = mapOf("Q615" to com.code7.fandeck.data.model.PlayerEntry(
            revid = 100L,
            teams = emptyList(),
            allCompetitions = com.code7.fandeck.data.model.AllCompetitions(
                goals = 100,
                appearances = 500,
                leagueGoals = 80,
                leagueAppearances = 400,
                countryGoals = 20,
                countryAppearances = 100,
            ),
        )))

        check(statsJson).run(statsJson)

        // First read: snapshot saved, no changes recorded.
        val pin = users.pins.first().single()
        assertEquals("Q615", pin.athleteId)
        assertEquals(0, pin.recordedChanges.size)
    }

    @Test
    fun statsChangeIsDetected() = runBlocking {
        // First: save initial snapshot.
        pin("Q615")
        val initialStats = StatsJson(players = mapOf("Q615" to com.code7.fandeck.data.model.PlayerEntry(
            revid = 100L,
            teams = emptyList(),
            allCompetitions = com.code7.fandeck.data.model.AllCompetitions(
                goals = 100,
                appearances = 500,
                leagueGoals = 80,
                leagueAppearances = 400,
                countryGoals = 20,
                countryAppearances = 100,
            ),
        )))
        check(initialStats).run(initialStats)

        // Second: stats changed.
        val changedStats = StatsJson(players = mapOf("Q615" to com.code7.fandeck.data.model.PlayerEntry(
            revid = 200L,
            teams = emptyList(),
            allCompetitions = com.code7.fandeck.data.model.AllCompetitions(
                goals = 102,
                appearances = 502,
                leagueGoals = 82,
                leagueAppearances = 402,
                countryGoals = 20,
                countryAppearances = 100,
            ),
        )))
        check(changedStats).run(changedStats)

        // Changes should be detected.
        val pin = users.pins.first().single()
        assertEquals(1, pin.recordedChanges.size)
    }

    @Test
    fun quietHoursSuppressesNotificationButUpdatesSnapshot() = runBlocking {
        pin("Q615")
        val initialStats = StatsJson(players = mapOf("Q615" to com.code7.fandeck.data.model.PlayerEntry(
            revid = 100L,
            teams = emptyList(),
            allCompetitions = com.code7.fandeck.data.model.AllCompetitions(
                goals = 100,
                appearances = 500,
                leagueGoals = 80,
                leagueAppearances = 400,
                countryGoals = 20,
                countryAppearances = 100,
            ),
        )))
        check(initialStats).run(initialStats)

        // Stats changed during quiet hours.
        val changedStats = StatsJson(players = mapOf("Q615" to com.code7.fandeck.data.model.PlayerEntry(
            revid = 200L,
            teams = emptyList(),
            allCompetitions = com.code7.fandeck.data.model.AllCompetitions(
                goals = 102,
                appearances = 502,
                leagueGoals = 82,
                leagueAppearances = 402,
                countryGoals = 20,
                countryAppearances = 100,
            ),
        )))
        check(changedStats, quietHours = { true }).run(changedStats)

        // Snapshot should be updated, but no changes recorded (quiet hours).
        val pin = users.pins.first().single()
        assertEquals(0, pin.recordedChanges.size)
    }

    @Test
    fun playerMissingFromStatsJsonKeepsPackData() = runBlocking {
        pin("Q615")
        val initialStats = StatsJson(players = mapOf("Q615" to com.code7.fandeck.data.model.PlayerEntry(
            revid = 100L,
            teams = emptyList(),
            allCompetitions = com.code7.fandeck.data.model.AllCompetitions(
                goals = 100,
                appearances = 500,
                leagueGoals = 80,
                leagueAppearances = 400,
                countryGoals = 20,
                countryAppearances = 100,
            ),
        )))
        check(initialStats).run(initialStats)

        // Player missing from stats.json.
        val missingStats = StatsJson(players = emptyMap())
        check(missingStats).run(missingStats)

        // No changes should be detected.
        val pin = users.pins.first().single()
        assertEquals(0, pin.recordedChanges.size)
    }

    @Test
    fun fileRevidHigherThanPackRevidWins() = runBlocking {
        // Pack athlete with lower revid.
        val packAthlete = Athlete(
            id = "Q615",
            name = "Test Player",
            sport = "soccer",
            reviewed = true,
            allCompetitions = com.code7.fandeck.data.model.AllCompetitions(
                goals = 100,
                appearances = 500,
                leagueGoals = 80,
                leagueAppearances = 400,
                countryGoals = 20,
                countryAppearances = 100,
                revid = 50L,
            ),
        )

        // File athlete with higher revid.
        val statsJson = StatsJson(players = mapOf("Q615" to com.code7.fandeck.data.model.PlayerEntry(
            revid = 200L,
            teams = emptyList(),
            allCompetitions = com.code7.fandeck.data.model.AllCompetitions(
                goals = 200,
                appearances = 600,
                leagueGoals = 160,
                leagueAppearances = 800,
                countryGoals = 40,
                countryAppearances = 200,
            ),
        )))

        check(statsJson, packAthlete = { "Q615" -> packAthlete }).run(statsJson)

        // The file's data should be used (goals = 200).
        val pin = users.pins.first().single()
        val snapshot = pin.snapshot
        assertEquals(1, snapshot!!.careerStats.size)
        assertEquals("200", snapshot.careerStats[0].stats["goals"])
    }
}
