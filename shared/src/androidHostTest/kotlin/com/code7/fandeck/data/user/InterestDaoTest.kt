package com.code7.fandeck.data.user

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class InterestDaoTest {
    private lateinit var db: FanDeckDatabase
    private lateinit var dao: InterestDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db =
            Room
                .inMemoryDatabaseBuilder(context, FanDeckDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        dao = db.interestDao()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun everyKindRoundTripsAsItsLowercaseName() =
        runTest {
            InterestKind.entries.forEach { dao.put(Interest("x", it, 1.0, 5)) }

            assertEquals(
                InterestKind.entries.toSet(),
                dao
                    .all()
                    .first()
                    .map { it.kind }
                    .toSet(),
            )
            db.openHelper.readableDatabase.query("SELECT kind FROM interests ORDER BY kind").use { cursor ->
                val stored = generateSequence { if (cursor.moveToNext()) cursor.getString(0) else null }.toList()
                assertEquals(listOf("country", "position", "sport", "team"), stored)
            }
        }

    @Test
    fun putReplacesTheSameKeyAndKindOnly() =
        runTest {
            dao.put(Interest("England", InterestKind.COUNTRY, 1.0, 1))
            dao.put(Interest("England", InterestKind.TEAM, 2.0, 1))
            dao.put(Interest("England", InterestKind.COUNTRY, 3.5, 2))

            assertEquals(Interest("England", InterestKind.COUNTRY, 3.5, 2), dao.get("England", InterestKind.COUNTRY))
            assertEquals(2, dao.all().first().size)
        }

    @Test
    fun getUnknownReturnsNullAndClearEmptiesTheTable() =
        runTest {
            assertNull(dao.get("soccer", InterestKind.SPORT))
            dao.put(Interest("soccer", InterestKind.SPORT, 1.0, 1))
            dao.clear()
            assertEquals(emptyList<Interest>(), dao.all().first())
        }
}
