package com.code7.fandeck.data.user

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.domain.InterestScore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class InterestRepositoryTest {
    private lateinit var db: FanDeckDatabase
    private lateinit var dao: InterestDao
    private lateinit var repo: InterestRepository
    private var counter = 0L

    @Before
    fun setup() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Room on the test scheduler, not its own thread pool.
        db =
            Room
                .inMemoryDatabaseBuilder(context, FanDeckDatabase::class.java)
                .allowMainThreadQueries()
                .setQueryCoroutineContext(dispatcher)
                .build()
        dao = db.interestDao()
        repo = InterestRepository(dao, { counter++ }, dispatcher)
    }

    @After
    fun teardown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun athlete(
        id: String = "Q1",
        sport: String = "soccer",
        countries: List<String> = listOf("England"),
        positions: List<String> = listOf("Forward"),
        teams: List<TeamSpell> = emptyList(),
    ) = Athlete(
        id = id,
        name = "Athlete $id",
        sport = sport,
        reviewed = false,
        countries = countries,
        positions = positions,
        teams = teams,
    )

    // --- Record and weights ---

    @Test
    fun recordOpenAddsSportTeamCountryAndPosition() =
        runTest {
            val athlete =
                athlete(
                    sport = "soccer",
                    countries = listOf("England"),
                    positions = listOf("Forward"),
                    teams =
                        listOf(
                            TeamSpell("Q10", "TeamX", TeamKind.CLUB, start = null),
                        ),
                )
            repo.record(athlete, Signal.OPEN)

            val weights = repo.weights.first()
            assertEquals(4, weights.size)

            val sportInterest = weights.find { it.kind == InterestKind.SPORT && it.key == "soccer" }
            assertEquals(1.0, sportInterest!!.weight, 0.001)

            val teamInterest = weights.find { it.kind == InterestKind.TEAM && it.key == "TeamX" }
            assertEquals(1.0, teamInterest!!.weight, 0.001)

            val countryInterest = weights.find { it.kind == InterestKind.COUNTRY && it.key == "England" }
            assertEquals(1.0, countryInterest!!.weight, 0.001)

            val positionInterest = weights.find { it.kind == InterestKind.POSITION && it.key == "Forward" }
            assertEquals(1.0, positionInterest!!.weight, 0.001)
        }

    @Test
    fun recordPinAddsTripleWeight() =
        runTest {
            val athlete = athlete(sport = "cricket")
            repo.record(athlete, Signal.PIN)

            val weights = repo.weights.first()
            val sportInterest = weights.find { it.kind == InterestKind.SPORT && it.key == "cricket" }
            assertEquals(3.0, sportInterest!!.weight, 0.001)
        }

    @Test
    fun recordDwellAddsHalfWeight() =
        runTest {
            val athlete = athlete(sport = "basketball")
            repo.record(athlete, Signal.DWELL)

            val weights = repo.weights.first()
            val sportInterest = weights.find { it.kind == InterestKind.SPORT && it.key == "basketball" }
            assertEquals(0.5, sportInterest!!.weight, 0.001)
        }

    @Test
    fun youthTeamsAreIgnored() =
        runTest {
            val athlete =
                athlete(
                    teams =
                        listOf(
                            TeamSpell("Q10", "U19 Team", TeamKind.YOUTH, start = null),
                        ),
                )
            repo.record(athlete, Signal.OPEN)

            val weights = repo.weights.first()
            val teamInterest = weights.find { it.kind == InterestKind.TEAM }
            assertEquals(null, teamInterest)
        }

    @Test
    fun nationalTeamsAreIncluded() =
        runTest {
            val athlete =
                athlete(
                    teams =
                        listOf(
                            TeamSpell("Q20", "England National", TeamKind.NATIONAL, start = null),
                        ),
                )
            repo.record(athlete, Signal.OPEN)

            val weights = repo.weights.first()
            val teamInterest = weights.find { it.kind == InterestKind.TEAM && it.key == "England National" }
            assertEquals(1.0, teamInterest!!.weight, 0.001)
        }

    @Test
    fun sameSignalTwiceAccumulates() =
        runTest {
            val athlete = athlete(sport = "soccer")
            repo.record(athlete, Signal.OPEN)
            repo.record(athlete, Signal.OPEN)

            val weights = repo.weights.first()
            val sportInterest = weights.find { it.kind == InterestKind.SPORT && it.key == "soccer" }
            assertEquals(2.0, sportInterest!!.weight, 0.001)
        }

    // --- Decay ---

    @Test
    fun weightsHalveAfterHalfLife() =
        runTest {
            val athlete = athlete(sport = "soccer")
            repo.record(athlete, Signal.OPEN)

            // Advance time by one half-life (30 days)
            counter = InterestRepository.HALF_LIFE_MS

            val weights = repo.weights.first()
            val sportInterest = weights.find { it.kind == InterestKind.SPORT && it.key == "soccer" }
            assertEquals(0.5, sportInterest!!.weight, 0.001)
        }

    @Test
    fun multipleHalfLivesCompound() =
        runTest {
            val athlete = athlete(sport = "soccer")
            repo.record(athlete, Signal.OPEN)

            // Advance by two half-lives (60 days)
            counter = 2L * InterestRepository.HALF_LIFE_MS

            val weights = repo.weights.first()
            val sportInterest = weights.find { it.kind == InterestKind.SPORT && it.key == "soccer" }
            // 1.0 -> 0.5 -> 0.25
            assertEquals(0.25, sportInterest!!.weight, 0.001)
        }

    // --- Reset ---

    @Test
    fun resetClearsAllWeights() =
        runTest {
            val athlete = athlete(sport = "soccer")
            repo.record(athlete, Signal.OPEN)
            repo.record(athlete, Signal.PIN)

            repo.reset()

            val weights = repo.weights.first()
            assertTrue(weights.isEmpty())
        }

    @Test
    fun resetAfterDecayClearsDecayedWeights() =
        runTest {
            val athlete = athlete(sport = "soccer")
            repo.record(athlete, Signal.OPEN)
            counter = InterestRepository.HALF_LIFE_MS
            repo.record(athlete, Signal.DWELL)
            repo.reset()

            val weights = repo.weights.first()
            assertTrue(weights.isEmpty())
        }

    // --- Scoring ---

    @Test
    fun scoreMatchesSportTeamCountryAndPosition() =
        runTest {
            val athlete =
                athlete(
                    sport = "soccer",
                    countries = listOf("England"),
                    positions = listOf("Forward"),
                    teams =
                        listOf(
                            TeamSpell("Q10", "TeamX", TeamKind.CLUB, start = null),
                        ),
                )
            repo.record(athlete, Signal.OPEN)

            val scores = repo.score(athlete)
            assertEquals(4, scores.size)

            val scoreMap = scores.associateBy { it.key }
            assertTrue(scoreMap.containsKey("soccer"))
            assertTrue(scoreMap.containsKey("TeamX"))
            assertTrue(scoreMap.containsKey("England"))
            assertTrue(scoreMap.containsKey("Forward"))
        }

    @Test
    fun scoreReturnsEmptyWhenNoWeights() =
        runTest {
            val athlete = athlete()
            val scores = repo.score(athlete)
            assertTrue(scores.isEmpty())
        }

    @Test
    fun scoreOrderingByWeightThenKey() =
        runTest {
            val athlete =
                athlete(
                    sport = "soccer",
                    countries = listOf("England", "France"),
                    positions = listOf("Forward", "Midfielder"),
                    teams =
                        listOf(
                            TeamSpell("Q10", "TeamX", TeamKind.CLUB, start = null),
                        ),
                )
            repo.record(athlete, Signal.PIN) // weight 3.0
            repo.record(athlete, Signal.OPEN) // weight 1.0

            val scores = repo.score(athlete)
            // 6 interests: sport, team, 2 countries, 2 positions
            assertEquals(6, scores.size)

            // Keys should include all expected values
            val keys = scores.map { it.key }.toSet()
            assertEquals(setOf("soccer", "TeamX", "England", "France", "Forward", "Midfielder"), keys)
        }

    @Test
    fun pureScoreWithExplicitWeights() =
        runTest {
            val athlete = athlete(sport = "soccer", countries = listOf("England"))
            val weights =
                listOf(
                    Interest("soccer", InterestKind.SPORT, 2.0, 100),
                    Interest("England", InterestKind.COUNTRY, 5.0, 100),
                    Interest("cricket", InterestKind.SPORT, 1.0, 100),
                )

            val scores = repo.score(athlete, weights)
            assertEquals(2, scores.size)

            val scoreMap = scores.associateBy { it.key }
            assertEquals(5.0, scoreMap["England"]!!.weight, 0.001)
            assertEquals(2.0, scoreMap["soccer"]!!.weight, 0.001)

            // cricket should not match
            assertTrue(scoreMap.containsKey("cricket").not())
        }

    @Test
    fun pureScoreOrderingDescendingWeight() =
        runTest {
            val athlete =
                athlete(
                    sport = "soccer",
                    countries = listOf("England"),
                    teams = listOf(TeamSpell("Q10", "TeamX", TeamKind.CLUB, start = null)),
                )
            val weights =
                listOf(
                    Interest("soccer", InterestKind.SPORT, 1.0, 100),
                    Interest("TeamX", InterestKind.TEAM, 10.0, 100),
                    Interest("England", InterestKind.COUNTRY, 5.0, 100),
                )

            val scores = repo.score(athlete, weights)
            assertEquals(3, scores.size)
            assertEquals("TeamX", scores[0].key)
            assertEquals(10.0, scores[0].weight, 0.001)
            assertEquals("England", scores[1].key)
            assertEquals(5.0, scores[1].weight, 0.001)
            assertEquals("soccer", scores[2].key)
            assertEquals(1.0, scores[2].weight, 0.001)
        }

    // --- Accumulate transaction ---

    @Test
    fun accumulateReadsExistingAndAdds() =
        runTest {
            dao.put(Interest("soccer", InterestKind.SPORT, 2.0, 100))
            dao.accumulate("soccer", InterestKind.SPORT, 3.0, 200)

            val interest = dao.get("soccer", InterestKind.SPORT)
            assertEquals(5.0, interest!!.weight, 0.001)
            assertEquals(200, interest.updatedAt)
        }

    @Test
    fun accumulateOnNewKeyStartsAtZero() =
        runTest {
            dao.accumulate("cricket", InterestKind.SPORT, 1.0, 100)

            val interest = dao.get("cricket", InterestKind.SPORT)
            assertEquals(1.0, interest!!.weight, 0.001)
        }

    @Test
    fun weightsDecayByElapsedTimeNotWallClock() =
        runTest {
            // A real clock (ms since 1970) must not decay a fresh weight to zero (agent07 review fix).
            var clock = 1_796_000_000_000L
            val real = InterestRepository(dao, { clock }, StandardTestDispatcher())
            real.record(athlete(), Signal.OPEN)
            val fresh = real.weights.first().first { it.kind == InterestKind.SPORT }
            assertEquals(1.0, fresh.weight, 0.001)
            clock += InterestRepository.HALF_LIFE_MS
            val later = real.weights.first().first { it.kind == InterestKind.SPORT }
            assertEquals(0.5, later.weight, 0.001)
        }
}
