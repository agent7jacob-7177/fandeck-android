package com.code7.fandeck.domain

import com.code7.fandeck.data.stats.StatsFixtures
import com.code7.fandeck.data.user.RecordedChange
import com.code7.fandeck.work.StatsChange
import kotlin.test.Test
import kotlin.test.assertEquals

/** How a rise of a total is marked on the open card. */
class TotalMarksTest {
    private val athlete = StatsFixtures.mbappe()
    private val goals = careerTotals(athlete, StatsFixtures.soccer).first().total

    private fun marks(new: Int) =
        cardMarks(
            athlete,
            StatsFixtures.soccer,
            emptyList(),
            emptyList(),
            RecordedChange.of(listOf(StatsChange.TotalChanged("goals", new - 1, new)), 1),
        )

    @Test
    fun theTotalTheCardShowsIsMarked() {
        val marks = marks(goals)

        assertEquals(listOf(MarkedTotal("goals", "1")), marks.totals)
        assertEquals(emptyList(), marks.offCard)
    }

    @Test
    fun aTotalTheCardDoesNotHaveYetIsNamedBesideIt() {
        val marks = marks(goals + 1)

        assertEquals(emptyList(), marks.totals)
        assertEquals("1", (marks.offCard.single() as ChangeNote.Number).rise)
    }
}
