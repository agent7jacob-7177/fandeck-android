package com.code7.fandeck.ui.card

import com.code7.fandeck.data.model.AllCompetitions
import com.code7.fandeck.data.model.PartialDate

/** Messi's all-competitions block as the soccer pack has it (task 1253), for the card screenshots of task 1254. */
internal object AllCompetitionsFixture {
    val messi =
        AllCompetitions(
            goals = 937,
            appearances = 1187,
            leagueGoals = 572,
            leagueAppearances = 662,
            countryGoals = 126,
            countryAppearances = 208,
            asOf = PartialDate("2026-11-27"),
            sourceUrl = "https://en.wikipedia.org/wiki/Lionel_Messi#Career_statistics",
            revid = 1391068129,
        )

    /** What a screen reader says for [messi]. */
    const val MESSI_DESCRIPTION = "Goals in all competitions 937: League 572, Cups 239, Country 126"
}
