package com.code7.fandeck.ui.table

import com.code7.fandeck.data.user.InterestKind

/** The interests of the mockup's screens 10 and 11. */
object InterestSamples {
    val rows =
        listOf(
            InterestRow("Forward", InterestKind.POSITION, 0.92f),
            InterestRow("England", InterestKind.COUNTRY, 0.71f),
            InterestRow("Tottenham Hotspur F.C.", InterestKind.TEAM, 0.55f),
            InterestRow("Soccer", InterestKind.SPORT, 0.4f),
            InterestRow("Spain", InterestKind.COUNTRY, 0.18f),
        )

    fun dealt() =
        TableUiState.Dealt(
            number = 1,
            seed = 11L,
            cards = TableSamples.cards(wildcards = setOf("Q9", "Q10")),
            notice = null,
            personalised = true,
            interests = rows,
        )
}
