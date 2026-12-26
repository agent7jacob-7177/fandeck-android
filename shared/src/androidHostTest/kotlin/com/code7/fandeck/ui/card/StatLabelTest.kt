package com.code7.fandeck.ui.card

import kotlin.test.Test
import kotlin.test.assertEquals

class StatLabelTest {
    @Test
    fun `singularizes count of 1 and keeps count of 2 plural for every sport`() {
        val cases =
            listOf(
                // Soccer
                "Goals" to "Goal",
                "Appearances" to "Appearance",
                // Cricket
                "Matches" to "Match",
                "Runs" to "Run",
                "Wickets" to "Wicket",
                // Baseball
                "Home runs" to "Home run",
                "Strikeouts" to "Strikeout",
                // Tennis
                "Grand Slam titles" to "Grand Slam title",
                "Singles titles" to "Singles title",
                // Basketball
                "Rebounds" to "Rebound",
                "Assists" to "Assist",
                // American football
                "Passing touchdowns" to "Passing touchdown",
                "Carries" to "Carry",
            )
        cases.forEach { (plural, singular) ->
            assertEquals(singular, statLabel(plural, 1), "count=1 for $plural")
            assertEquals(plural, statLabel(plural, 2), "count=2 for $plural")
            assertEquals(singular, statLabel(plural, "1"), "value=\"1\" for $plural")
            assertEquals(plural, statLabel(plural, "2"), "value=\"2\" for $plural")
        }
    }

    @Test
    fun `keeps invariant labels unchanged for count of 1`() {
        val invariants = listOf("World Series", "All-Star", "RBI", "Best rank", "Points per game")
        invariants.forEach { label ->
            assertEquals(label, statLabel(label, 1), "count=1 for $label")
            assertEquals(label, statLabel(label, 2), "count=2 for $label")
        }
    }
}
