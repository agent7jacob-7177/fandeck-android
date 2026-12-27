package com.code7.fandeck.data.user

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.model.AllCompetitions
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Award
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The two parts of a pin's snapshot, written by two jobs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SnapshotPartsTest {
    private lateinit var db: FanDeckDatabase
    private lateinit var users: UserRepository
    private val athlete = Athlete(id = "Q1", name = "A", sport = "soccer", reviewed = true)

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, FanDeckDatabase::class.java).allowMainThreadQueries().build()
        users = UserRepository(db.userDao())
    }

    @After
    fun teardown() = db.close()

    private fun numbers(goals: Int) =
        SnapshotNumbers(
            teams = listOf(TeamSpell("Q2", "Club", TeamKind.CLUB, stats = mapOf("goals" to goals))),
            allCompetitions = AllCompetitions(goals = goals),
            careerStats = emptyList(),
            from = NumbersSource.PACK,
        )

    private fun awards(count: Int) = SnapshotAwards(List(count) { Award("Award $it") })

    private suspend fun snapshot() =
        users.pins
            .first()
            .single()
            .snapshot!!

    @Test
    fun bothPartsWrittenByTwoCallersBothSurvive() =
        runBlocking {
            users.pin(athlete, notify = true)

            repeat(50) { round ->
                val first = launch(Dispatchers.IO) { users.updateSnapshotNumbers(athlete.id, numbers(round)) }
                val second = launch(Dispatchers.IO) { users.updateSnapshotAwards(athlete.id, awards(round)) }
                first.join()
                second.join()

                val snapshot = snapshot()
                assertEquals(numbers(round).teams, snapshot.teams)
                assertEquals(AllCompetitions(goals = round), snapshot.allCompetitions)
                assertEquals(NumbersSource.PACK, snapshot.numbersFrom)
                assertEquals(round, snapshot.awards.size)
                assertEquals(PinSnapshot.AWARDS_VERSION, snapshot.awardsVersion)
            }
        }

    @Test
    fun aWriteGivesBackWhatWasThereAndWhatIsThereNow() =
        runBlocking {
            users.pin(athlete, notify = true)

            val first = users.updateSnapshotAwards(athlete.id, awards(1))!!
            val second = users.updateSnapshotNumbers(athlete.id, numbers(3))!!

            assertNull(first.old)
            // No numbers yet: they are not from the packs, so the first ones alert nothing.
            assertEquals(NumbersSource.WIKIDATA, second.old!!.numbersFrom)
            assertEquals(first.new, second.old)
            assertEquals(snapshot(), second.new)
        }

    @Test
    fun aCardThatIsNotPinnedIsLeftAlone() =
        runBlocking {
            assertNull(users.updateSnapshotNumbers(athlete.id, numbers(1)))
            assertEquals(emptyList<Pin>(), users.pins.first())
        }
}
