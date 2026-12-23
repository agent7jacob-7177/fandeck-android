package com.code7.fandeck.data.user

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Award
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.work.StatValue
import com.code7.fandeck.work.StatsChange
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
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
class RecordedChangesTest {
    private lateinit var db: FanDeckDatabase
    private lateinit var repo: UserRepository
    private var clock = 100L

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, FanDeckDatabase::class.java).allowMainThreadQueries().build()
        repo = UserRepository(db.userDao()) { clock }
    }

    @After
    fun teardown() = db.close()

    private fun stat(
        old: Int,
        new: Int,
        key: String = "goals",
    ) = StatsChange.StatsChanged("Barcelona", listOf(StatValue(key, new, new - old)))

    private fun career(
        old: String,
        new: String,
    ) = StatsChange.CareerStatChanged("Test", "hundreds", old, new)

    private suspend fun pinned() = repo.pin(Athlete(id = "Q1", name = "A", sport = "cricket", reviewed = true), true)

    @Test
    fun undoingAnUnpinBringsTheChangesBack() =
        runTest {
            pinned()
            repo.recordChanges("Q1", listOf(stat(10, 11)))
            val kept = repo.recordedChanges("Q1")

            val row = checkNotNull(repo.takeOut("Q1"))
            assertTrue(repo.recordedChanges("Q1").isEmpty())
            assertTrue(repo.restore(row))

            assertEquals(1, kept.size)
            assertEquals(kept, repo.recordedChanges("Q1"))
        }

    @Test
    fun theSameNumberKeepsItsOldestOldAndNewestNewValue() =
        runTest {
            pinned()
            repo.recordChanges("Q1", listOf(stat(10, 11), career("53", "54")))
            clock = 200
            repo.recordChanges("Q1", listOf(stat(11, 13), career("54", "55")))

            val kept = repo.recordedChanges("Q1")
            assertEquals(2, kept.size)
            val goals = kept.single { it.kind == RecordedChange.KIND_STAT }
            assertEquals("10", goals.old)
            assertEquals("13", goals.new)
            assertEquals(200L, goals.foundAt)
            val hundreds = kept.single { it.kind == RecordedChange.KIND_CAREER }
            assertEquals("53", hundreds.old)
            assertEquals("55", hundreds.new)
        }

    @Test
    fun aNumberBackAtItsOldValueIsDropped() =
        runTest {
            pinned()
            repo.recordChanges("Q1", listOf(career("53", "54")))
            repo.recordChanges("Q1", listOf(career("54", "53")))

            assertTrue(repo.recordedChanges("Q1").isEmpty())
            assertEquals(null, db.userDao().recordedChanges("Q1"))
        }

    @Test
    fun differentNumbersTeamsAndAwardsAreAddedAndNotTwice() =
        runTest {
            pinned()
            val team = StatsChange.TeamAdded("Inter Miami")
            val award = StatsChange.AwardAdded(Award("Ballon d'Or", PartialDate("2023")))
            repo.recordChanges("Q1", listOf(stat(1, 2), stat(4, 5, "assists"), team, award))
            clock = 300
            repo.recordChanges(
                "Q1",
                listOf(team, award, StatsChange.AwardAdded(Award("Ballon d'Or", PartialDate("2024")))),
            )

            val kept = repo.recordedChanges("Q1")
            assertEquals(
                listOf("stat", "stat", "team", "award", "award"),
                kept.map { it.kind },
            )
            assertEquals(listOf(2023, 2024), kept.filter { it.kind == "award" }.map { it.year })
            assertEquals(300L, kept.single { it.kind == "team" }.foundAt)
        }

    @Test
    fun aStatNewToItsSpellHasNoOldValue() =
        runTest {
            pinned()
            repo.recordChanges("Q1", listOf(StatsChange.StatsChanged("Barcelona", listOf(StatValue("goals", 3, null)))))

            assertEquals(null, repo.recordedChanges("Q1").single().old)
        }

    @Test
    fun clearForgetsThemAndAnUnpinnedIdKeepsNothing() =
        runTest {
            pinned()
            repo.recordChanges("Q1", listOf(stat(1, 2)))
            assertEquals(
                1,
                repo.pins
                    .first()
                    .single()
                    .recordedChanges.size,
            )

            repo.clearRecordedChanges("Q1")
            assertTrue(repo.recordedChanges("Q1").isEmpty())

            repo.recordChanges("Q2", listOf(stat(1, 2)))
            assertTrue(repo.recordedChanges("Q2").isEmpty())
        }

    @Test
    fun unreadableChangesCountAsNone() =
        runTest {
            pinned()
            db.userDao().setRecordedChanges("Q1", "not json")
            assertTrue(repo.recordedChanges("Q1").isEmpty())
            repo.recordChanges("Q1", listOf(stat(1, 2)))
            assertEquals(1, repo.recordedChanges("Q1").size)
        }
}
