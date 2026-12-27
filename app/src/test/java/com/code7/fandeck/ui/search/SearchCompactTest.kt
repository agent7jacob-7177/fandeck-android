package com.code7.fandeck.ui.search

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.wikidata.SearchHit
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The search with little height left above the keyboard (task 2889): a flip phone's cover screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w474dp-h524dp")
class SearchCompactTest {
    @get:Rule
    val rule = createComposeRule()

    private var height by mutableStateOf(COVER_WITH_KEYBOARD)
    private var opened: String? = null

    private fun show(state: SearchUiState) {
        rule.setContent {
            FanDeckTheme {
                SearchContent(state, {}, {}, { opened = it }, Modifier.size(474.dp, height), focus = true)
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun `the first featured result shows name, sport and country and opens on a tap`() {
        show(featured())
        text("First Athlete").assertFullyInside()
        text("CRICKET").assertFullyInside()
        text("India").assertFullyInside()
        rule.onNodeWithTag("search-result-0").assertHeightIsAtLeast(48.dp)
        text("First Athlete").performClick()
        assertEquals("cricket/Q1", opened)
    }

    @Test
    fun `a landscape phone with the keyboard up shows the first result too`() {
        height = 150.dp
        show(featured())
        text("First Athlete").assertFullyInside()
    }

    /** The keyboard slides up: the layout turns compact while there is still nothing to scroll. */
    @Test
    fun `a keyboard that rises in steps ends on the first result`() {
        height = 500.dp
        show(featured())
        listOf(420.dp, 330.dp, 250.dp, COVER_WITH_KEYBOARD).forEach {
            height = it
            rule.waitForIdle()
        }
        // The whole row, so all of it can be tapped.
        rule.onNodeWithTag("search-result-0").assertFullyInside()
    }

    @Test
    fun `the chips and the section label are a scroll away`() {
        show(featured())
        rule.onNodeWithTag("search-results-list").performScrollToIndex(0)
        rule.onNodeWithTag("search-sport-all").assertFullyInside()
        text("FEATURED · 2").assertFullyInside()
    }

    @Test
    fun `a single featured result is in view`() {
        show(featured(count = 1))
        text("First Athlete").assertFullyInside()
    }

    @Test
    fun `a live result is readable and opens on a tap`() {
        val hits =
            listOf(
                SearchHit("Q3", "Live Athlete", "Indian cricketer", sport = "cricket"),
                SearchHit("Q4", "Other Athlete", "a footballer", sport = "soccer"),
            )
        show(SearchUiState("a", SearchUiState.Status.Results(hits, emptySet())))
        text("Live Athlete").assertFullyInside()
        text("Indian cricketer").assertFullyInside()
        text("CRICKET").assertFullyInside()
        text("Live Athlete").performClick()
        assertEquals("Q3", opened)
    }

    @Test
    fun `offline shows the note and the first result`() {
        show(featured(offline = true))
        text("Live results need a connection").assertFullyInside()
        text("First Athlete").assertFullyInside()
        text("First Athlete").performClick()
        assertEquals("cricket/Q1", opened)
    }

    @Test
    fun `no matches is in view`() {
        show(SearchUiState("a", SearchUiState.Status.Empty))
        text("No athletes found").assertFullyInside()
    }

    @Test
    fun `a sport with no hits says so under its chips`() {
        show(featured().copy(selectedSport = "tennis"))
        text("No athletes found").assertFullyInside()
    }

    @Test
    fun `an error shows its message and Retry`() {
        show(SearchUiState("a", SearchUiState.Status.Error))
        text("Search failed", substring = true).assertFullyInside()
        rule.onNodeWithTag("search-retry-button").assertFullyInside()
    }

    @Test
    fun `closing the keyboard brings back the cards, with text, focus and results`() {
        show(featured())
        height = 500.dp
        rule.waitForIdle()
        rule.onNodeWithTag("search-field").assertIsFocused()
        text("ath").assertFullyInside()
        rule.onNodeWithTag("search-sport-all").assertFullyInside()
        text("FEATURED · 2").assertFullyInside()
        // A card, not a row.
        rule.onNodeWithTag("search-result-0").assertHeightIsAtLeast(150.dp)
        height = COVER_WITH_KEYBOARD
        rule.waitForIdle()
        rule.onNodeWithTag("search-field").assertIsFocused()
        text("First Athlete").assertFullyInside()
    }

    private fun text(
        text: String,
        substring: Boolean = false,
    ) = rule.onNodeWithText(text, substring = substring, useUnmergedTree = true)

    /** Below the field and above the keyboard, with nothing cut off. */
    private fun SemanticsNodeInteraction.assertFullyInside() {
        val bounds = getUnclippedBoundsInRoot()
        val bottom: Dp = height
        assertTrue("$bounds is not inside 0..$bottom", bounds.top >= 0.dp && bounds.bottom <= bottom)
    }

    private fun featured(
        count: Int = 2,
        offline: Boolean = false,
    ): SearchUiState {
        val athletes =
            listOf(
                Athlete(
                    id = "Q1",
                    name = "First Athlete",
                    sport = "cricket",
                    countries = listOf("India"),
                    reviewed = true,
                ),
                Athlete(id = "Q2", name = "Second Athlete", sport = "soccer", reviewed = true),
            ).take(count)
        val hits = athletes.map { SearchHit(it.id, it.name, null, sport = it.sport, pack = true) }
        val byKey = hits.zip(athletes).associate { (hit, athlete) -> hit.key to athlete }
        val results = SearchUiState.Status.Results(hits, byKey.keys, byKey, offline)
        return SearchUiState("ath", results)
    }

    private companion object {
        val COVER_WITH_KEYBOARD = 165.dp
    }
}
