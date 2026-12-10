package com.code7.fandeck.data.user

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AthleteCacheDaoTest {
    private lateinit var db: FanDeckDatabase
    private lateinit var dao: AthleteCacheDao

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
        dao = db.athleteCacheDao()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun putThenGetReturnsEntry() =
        runTest {
            val entry =
                CachedAthlete(
                    athleteId = "Q1",
                    json = """{"id":"Q1","name":"Test"}""",
                    fetchedAt = 100,
                )
            dao.put(entry)
            val result = dao.get("Q1")
            assertNotNull(result)
            assertEquals("Q1", result!!.athleteId)
            assertEquals("""{"id":"Q1","name":"Test"}""", result.json)
            assertEquals(100L, result.fetchedAt)
        }

    @Test
    fun putWithSameIdReplaces() =
        runTest {
            dao.put(
                CachedAthlete(
                    athleteId = "Q1",
                    json = """{"id":"Q1","name":"First"}""",
                    fetchedAt = 100,
                ),
            )
            dao.put(
                CachedAthlete(
                    athleteId = "Q1",
                    json = """{"id":"Q1","name":"Second"}""",
                    fetchedAt = 200,
                ),
            )
            val result = dao.get("Q1")
            assertNotNull(result)
            assertEquals("""{"id":"Q1","name":"Second"}""", result!!.json)
            assertEquals(200L, result.fetchedAt)
        }

    @Test
    fun deleteOlderThanRemovesCorrectEntries() =
        runTest {
            dao.put(
                CachedAthlete(
                    athleteId = "Q1",
                    json = """{"id":"Q1"}""",
                    fetchedAt = 50,
                ),
            )
            dao.put(
                CachedAthlete(
                    athleteId = "Q2",
                    json = """{"id":"Q2"}""",
                    fetchedAt = 150,
                ),
            )
            val count = dao.deleteOlderThan(100)
            assertEquals(1, count)
            assertNull(dao.get("Q1"))
            val kept = dao.get("Q2")
            assertNotNull(kept)
            assertEquals("Q2", kept!!.athleteId)
        }

    @Test
    fun getUnknownIdReturnsNull() =
        runTest {
            val result = dao.get("Q999")
            assertNull(result)
        }
}
