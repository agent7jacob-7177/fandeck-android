package com.code7.fandeck.ui.table

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.domain.table.key
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The cards on the table take the numbers of a new `stats.json`. */
@OptIn(ExperimentalCoroutinesApi::class)
class TableNewStatsTest {
    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun goals(athlete: Athlete) = athlete.teams.sumOf { it.stats["goals"] ?: 0 }

    @Test
    fun aNewFileChangesTheDealtCardsWithoutDealingAgain() =
        runBlocking {
            val content = TableHarness.content()
            val table = TableHarness(content, cardCount = 10, window = TableWindow(400f, 800f))
            val before = table.dealt()
            val players =
                TableHarness.pool.joinToString(",") {
                    """"${it.id}":{"revid":1,"teams":[{"i":"Q100","s":"2020","a":3,"g":2}]}"""
                }

            assertTrue(content.installStats("""{"v":1,"teams":{"Q100":"Club"},"players":{$players}}""", null))

            // The repository works on the real Dispatchers here, the ViewModel on Main.
            val after = table.dealt()
            assertEquals(before.number, after.number)
            assertEquals(before.cards.map { it.athlete.key }, after.cards.map { it.athlete.key })
            assertEquals(List(after.cards.size) { 2 }, after.cards.map { goals(it.athlete) })
            table.close()
        }
}
