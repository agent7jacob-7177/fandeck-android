package com.code7.fandeck.work

import com.code7.fandeck.data.model.Award
import com.code7.fandeck.data.model.PartialDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StatsChangeMergeTest {
    private fun merge(
        kept: StatsChange,
        added: StatsChange,
    ) = StatsChange.merge(listOf(kept), listOf(added))

    @Test
    fun aNumberThatRoseTwiceNamesBothRises() {
        val merged = merge(StatsChange.TotalChanged("goals", 1, 2), StatsChange.TotalChanged("goals", 2, 4))

        assertEquals(listOf<StatsChange>(StatsChange.TotalChanged("goals", 1, 4)), merged)
    }

    @Test
    fun aNumberBackWhereItWasIsNotNamed() {
        val career = StatsChange.CareerStatChanged("Test", "average", "50", "51")

        assertTrue(merge(career, career.copy(old = "51", new = "50")).isEmpty())
    }

    @Test
    fun aTeamsStatsAddUpAndKeepTheOnesThatDidNotChange() {
        val first = StatsChange.StatsChanged("A", listOf(StatValue("appearances", 10, 1), StatValue("goals", 3, 0)))
        val second = StatsChange.StatsChanged("A", listOf(StatValue("appearances", 12, 2)))

        val merged = merge(first, second).single()

        assertEquals(
            StatsChange.StatsChanged("A", listOf(StatValue("appearances", 12, 3), StatValue("goals", 3, 0))),
            merged,
        )
    }

    @Test
    fun aTeamOrAwardIsNamedOnce() {
        val award = StatsChange.AwardAdded(Award("Golden Boot", PartialDate("2026")))

        assertEquals(listOf<StatsChange>(award), merge(award, award))
        assertFalse(merge(award, StatsChange.TeamAdded("A")).size == 1)
    }
}
