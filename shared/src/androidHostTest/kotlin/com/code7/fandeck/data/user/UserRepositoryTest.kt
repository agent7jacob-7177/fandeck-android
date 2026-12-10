package com.code7.fandeck.data.user

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Award
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UserRepositoryTest {
    private lateinit var db: FanDeckDatabase
    private lateinit var userDao: UserDao
    private lateinit var repo: UserRepository
    private var counter = 0L

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db =
            Room
                .inMemoryDatabaseBuilder(
                    context,
                    FanDeckDatabase::class.java,
                ).allowMainThreadQueries()
                .build()
        userDao = db.userDao()
        repo = UserRepository(userDao) { counter++ }
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun toggleFavoriteAddsAndReturnsTrue() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q1",
                    name = "Test Athlete",
                    sport = "soccer",
                    reviewed = false,
                )
            val added = repo.toggleFavorite(athlete)
            assertTrue(added)
            var favs: List<Favorite> = emptyList()
            userDao.favorites().take(1).collect { favs = it }
            assertEquals(1, favs.size)
            assertEquals("Q1", favs[0].athleteId)
            assertEquals("Test Athlete", favs[0].name)
            assertEquals("soccer", favs[0].sport)
        }

    @Test
    fun toggleFavoriteRemovesWhenPresentAndReturnsFalse() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q1",
                    name = "Test Athlete",
                    sport = "soccer",
                    reviewed = false,
                )
            assertTrue(repo.toggleFavorite(athlete))
            val removed = repo.toggleFavorite(athlete)
            assertFalse(removed)
            var favs: List<Favorite> = emptyList()
            userDao.favorites().take(1).collect { favs = it }
            assertEquals(0, favs.size)
        }

    @Test
    fun toggleTwiceAddsThenRemoves() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q1",
                    name = "Test Athlete",
                    sport = "soccer",
                    reviewed = false,
                )
            assertTrue(repo.toggleFavorite(athlete))
            assertFalse(repo.toggleFavorite(athlete))
            var favs: List<Favorite> = emptyList()
            userDao.favorites().take(1).collect { favs = it }
            assertEquals(0, favs.size)
        }

    @Test
    fun favouritesComeNewestFirst() =
        runTest {
            val athlete1 =
                Athlete(
                    id = "Q1",
                    name = "Athlete 1",
                    sport = "soccer",
                    reviewed = false,
                )
            val athlete2 =
                Athlete(
                    id = "Q2",
                    name = "Athlete 2",
                    sport = "cricket",
                    reviewed = false,
                )
            repo.toggleFavorite(athlete1)
            repo.toggleFavorite(athlete2)
            var favs: List<Favorite> = emptyList()
            userDao.favorites().take(1).collect { favs = it }
            assertEquals(2, favs.size)
            assertEquals("Q2", favs[0].athleteId)
            assertEquals("Q1", favs[1].athleteId)
        }

    @Test
    fun addingSameAthleteTwiceKeepsOneRow() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q1",
                    name = "Test Athlete",
                    sport = "soccer",
                    reviewed = false,
                )
            repo.toggleFavorite(athlete)
            repo.toggleFavorite(athlete)
            var favs: List<Favorite> = emptyList()
            userDao.favorites().take(1).collect { favs = it }
            assertEquals(0, favs.size)

            repo.toggleFavorite(athlete)
            favs = emptyList()
            userDao.favorites().take(1).collect { favs = it }
            assertEquals(1, favs.size)
            assertEquals("Q1", favs[0].athleteId)
        }

    private fun athlete(
        id: String,
        name: String = "Athlete $id",
    ) = Athlete(id = id, name = name, sport = "soccer", reviewed = false)

    @Test
    fun pinStoresNotifyAndStartsWithoutSnapshotSlotOrBadge() =
        runTest {
            assertTrue(repo.pin(athlete("Q1"), notify = true))
            assertEquals(
                Pin("Q1", "Athlete Q1", "soccer", 0, notify = true, snapshot = null, slot = null, badge = null),
                repo.pins.first().single(),
            )
        }

    @Test
    fun toggleFavoritePinsWithAlertsOff() =
        runTest {
            repo.toggleFavorite(athlete("Q1"))
            assertFalse(
                repo.pins
                    .first()
                    .single()
                    .notify,
            )
        }

    @Test
    fun pinningAgainChangesNotifyAndKeepsTheRest() =
        runTest {
            val snapshot =
                PinSnapshot(
                    teams = listOf(TeamSpell("Q7156", "FC Barcelona", TeamKind.CLUB, stats = mapOf("apps" to 520))),
                    awards = listOf(Award("Ballon d'Or", PartialDate("2009"))),
                )
            repo.pin(athlete("Q1"), notify = true)
            repo.setSlot("Q1", 4)
            repo.setBadge("Q1", "New award")
            repo.setSnapshot("Q1", snapshot)

            assertTrue(repo.pin(athlete("Q1", "Renamed"), notify = true))

            assertEquals(
                Pin("Q1", "Renamed", "soccer", 0, notify = true, snapshot = snapshot, slot = 4, badge = "New award"),
                repo.pins.first().single(),
            )
        }

    @Test
    fun turningNotifyOnClearsTheSnapshot() =
        runTest {
            repo.pin(athlete("Q1"), notify = true)
            repo.setSnapshot("Q1", PinSnapshot())

            repo.pin(athlete("Q1"), notify = false)
            assertEquals(
                PinSnapshot(),
                repo.pins
                    .first()
                    .single()
                    .snapshot,
            )

            repo.pin(athlete("Q1"), notify = true)
            assertNull(
                repo.pins
                    .first()
                    .single()
                    .snapshot,
            )
        }

    @Test
    fun slotAndBadgeCanBeCleared() =
        runTest {
            repo.pin(athlete("Q1"), notify = false)
            repo.setSlot("Q1", 2)
            repo.setBadge("Q1", "New")
            repo.setSlot("Q1", null)
            repo.setBadge("Q1", null)
            val pin = repo.pins.first().single()
            assertNull(pin.slot)
            assertNull(pin.badge)
        }

    @Test
    fun aDroppedSpotIsKeptClampedToTheTableAndSurvivesRepinning() =
        runTest {
            repo.pin(athlete("Q1"), notify = false)
            repo.setSpot("Q1", TableSpot(0.2f, 1.4f))
            assertEquals(
                TableSpot(0.2f, 1f),
                repo.pins
                    .first()
                    .single()
                    .spot,
            )

            repo.pin(athlete("Q1"), notify = true)
            assertEquals(
                TableSpot(0.2f, 1f),
                repo.pins
                    .first()
                    .single()
                    .spot,
            )

            repo.setSpot("Q1", null)
            assertNull(
                repo.pins
                    .first()
                    .single()
                    .spot,
            )
        }

    @Test
    fun unpinningForgetsTheSpot() =
        runTest {
            repo.pin(athlete("Q1"), notify = false)
            repo.setSpot("Q1", TableSpot(0.3f, 0.6f))
            repo.unpin("Q1")
            repo.pin(athlete("Q1"), notify = false)
            assertNull(
                repo.pins
                    .first()
                    .single()
                    .spot,
            )
        }

    @Test
    fun settersIgnoreUnpinnedAthletes() =
        runTest {
            repo.setSlot("Q9", 1)
            repo.setSpot("Q9", TableSpot(0.5f, 0.5f))
            repo.setBadge("Q9", "New")
            repo.setSnapshot("Q9", PinSnapshot())
            assertTrue(repo.pins.first().isEmpty())
        }

    @Test
    fun unpinRemovesOnlyThatPin() =
        runTest {
            repo.pin(athlete("Q1"), notify = false)
            repo.pin(athlete("Q2"), notify = false)
            repo.unpin("Q1")
            assertEquals(listOf("Q2"), repo.pins.first().map { it.athleteId })
        }

    @Test
    fun pinsAreCappedButExistingPinsCanStillChange() =
        runTest {
            repeat(UserRepository.MAX_PINS) { assertTrue(repo.pin(athlete("Q$it"), notify = false)) }

            assertFalse(repo.pin(athlete("Q100"), notify = false))
            assertTrue(repo.pin(athlete("Q0"), notify = true))
            assertEquals(20, repo.pins.first().size)

            repo.unpin("Q1")
            assertTrue(repo.pin(athlete("Q100"), notify = false))
        }

    @Test
    fun unreadableSnapshotReadsAsNone() =
        runTest {
            repo.pin(athlete("Q1"), notify = true)
            userDao.setSnapshot("Q1", "not json")
            assertNull(
                repo.pins
                    .first()
                    .single()
                    .snapshot,
            )
        }
}
