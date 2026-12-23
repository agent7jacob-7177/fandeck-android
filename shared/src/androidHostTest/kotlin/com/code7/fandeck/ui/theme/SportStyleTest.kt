package com.code7.fandeck.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.sport_long_name_american_football
import com.code7.fandeck.resources.sport_name_american_football
import com.code7.fandeck.resources.sport_name_baseball
import com.code7.fandeck.resources.sport_name_basketball
import com.code7.fandeck.resources.sport_name_cricket
import com.code7.fandeck.resources.sport_name_soccer
import com.code7.fandeck.resources.sport_name_tennis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SportStyleTest {
    private val knownIds = listOf("soccer", "cricket", "basketball", "tennis", "baseball", "american_football")

    @Test
    fun allSixSportsResolveWithExpectedNamesAndIcons() {
        val expectedNames =
            mapOf(
                "soccer" to (Res.string.sport_name_soccer to Res.string.sport_name_soccer),
                "cricket" to (Res.string.sport_name_cricket to Res.string.sport_name_cricket),
                "basketball" to (Res.string.sport_name_basketball to Res.string.sport_name_basketball),
                "tennis" to (Res.string.sport_name_tennis to Res.string.sport_name_tennis),
                "baseball" to (Res.string.sport_name_baseball to Res.string.sport_name_baseball),
                "american_football" to
                    (Res.string.sport_name_american_football to Res.string.sport_long_name_american_football),
            )
        for (id in knownIds) {
            val style = sportStyle(id)
            assertNotNull("Expected style for $id", style)
            style!!
            assertEquals(expectedNames[id]?.first, style.name)
            assertEquals(expectedNames[id]?.second, style.longName)
            assertEquals(16.dp, style.icon.defaultWidth)
            assertEquals(16.dp, style.icon.defaultHeight)
            assertEquals(16f, style.icon.viewportWidth, 0f)
            assertEquals(16f, style.icon.viewportHeight, 0f)
            assertTrue("Expected paths in icon for $id", style.icon.root.size > 0)
        }
    }

    @Test
    fun unknownSportIdReturnsNull() {
        assertNull(sportStyle(""))
        assertNull(sportStyle("other"))
        assertNull(sportStyle("unknown"))
        assertNull(sportStyle("Soccer"))
        assertNull(sportStyle("football"))
    }

    @Test
    fun whiteTextHasSufficientContrastOnEveryAccent() {
        val whiteLum = Color.White.luminance().toDouble()
        for (id in knownIds) {
            val accent = sportStyle(id)!!.accent
            val accentLum = accent.luminance().toDouble()
            val ratio = (maxOf(whiteLum, accentLum) + 0.05) / (minOf(whiteLum, accentLum) + 0.05)
            assertTrue("Contrast for $id was $ratio (< 4.5)", ratio >= 4.5)
        }
    }

    @Test
    fun allSixAccentsDiffer() {
        val accents = knownIds.map { sportStyle(it)!!.accent }
        assertEquals(knownIds.size, accents.toSet().size)
    }
}
