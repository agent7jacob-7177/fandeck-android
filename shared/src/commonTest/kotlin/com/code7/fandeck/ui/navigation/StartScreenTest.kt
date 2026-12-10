package com.code7.fandeck.ui.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StartScreenTest {
    private fun parse(vararg arguments: String) = StartScreen.parse(listOf("/app/iosApp", *arguments))

    @Test
    fun namesEachScreen() {
        assertEquals(StartScreen.Table, parse("-screen", "table"))
        assertEquals(StartScreen.Search(""), parse("-screen", "search"))
        assertEquals(StartScreen.Search("Pelé"), parse("-screen", "search/Pelé"))
        assertEquals(StartScreen.Card("Q11571"), parse("-AppleLanguages", "(en)", "-screen", "card/Q11571"))
    }

    @Test
    fun ignoresMissingOrUnknownScreens() {
        assertNull(parse())
        assertNull(parse("-screen"))
        assertNull(parse("-screen", "settings"))
        assertNull(parse("-screen", "card/11571"))
        assertNull(parse("table"))
    }
}
