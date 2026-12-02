package com.code7.fandeck.ui.profile

import org.junit.Assert.assertEquals
import org.junit.Test

class TeamYearsTest {
    @Test
    fun closedSpellShowsBothYears() = assertEquals("2004–2021", teamYears(2004, 2021))

    @Test
    fun openSpellEndsWithTheDash() = assertEquals("2023–", teamYears(2023, null))

    @Test
    fun onlyTheEndKnown() = assertEquals("–2021", teamYears(null, 2021))

    @Test
    fun noYearsGivesNoTextAtAll() = assertEquals("", teamYears(null, null))
}
