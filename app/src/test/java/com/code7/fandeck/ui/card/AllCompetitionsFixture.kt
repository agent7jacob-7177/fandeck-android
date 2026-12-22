package com.code7.fandeck.ui.card

import com.code7.fandeck.data.model.AllCompetitions
import com.code7.fandeck.data.model.PartialDate

/** Messi's all-competitions block as the soccer pack has it (task 1253), for the card screenshots of task 1254. */
internal object AllCompetitionsFixture {
    val messi =
        AllCompetitions(
            goals = 937,
            appearances = 1187,
            asOf = PartialDate("2026-11-27"),
            sourceUrl = "https://en.wikipedia.org/wiki/Lionel_Messi#Career_statistics",
            revid = 1391068129,
        )

    /** What a screen reader says for [messi]. */
    const val MESSI_DESCRIPTION = "All competitions: 937 goals, 1187 games, as of 27 Nov 2026, Wikipedia"
}
