package com.code7.fandeck.data.user

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.model.Athlete
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
