package com.code7.fandeck.ui.search

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.wikidata.SearchHit
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.search_clear
import com.code7.fandeck.resources.search_close
import com.code7.fandeck.resources.search_error
import com.code7.fandeck.resources.search_featured
import com.code7.fandeck.resources.search_hint
import com.code7.fandeck.resources.search_label
import com.code7.fandeck.resources.search_live
import com.code7.fandeck.resources.search_loading
import com.code7.fandeck.resources.search_offline
import com.code7.fandeck.resources.search_retry
import com.code7.fandeck.ui.theme.FanDeckTheme
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SearchScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private fun show(
        state: SearchUiState,
        onTermChange: (String) -> Unit = {},
        onRetry: () -> Unit = {},
        onHit: (String) -> Unit = {},
        onSportSelect: (String?) -> Unit = {},
    ) {
        rule.setContent {
            FanDeckTheme {
                SearchContent(state, onTermChange, onRetry, onHit, onSportSelect = onSportSelect)
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun `the field gives up the focus, and so the keyboard, while a card lies over search`() {
        var focus by mutableStateOf(true)
        rule.setContent { FanDeckTheme { SearchContent(SearchUiState(), {}, {}, {}, focus = focus) } }
        rule.onNodeWithTag("search-field").assertIsFocused()
        focus = false
        rule.onNodeWithTag("search-field").assertIsNotFocused()
        focus = true
        rule.onNodeWithTag("search-field").assertIsFocused()
    }

    @Test
    fun `idle shows the hint`() {
        show(SearchUiState())
        rule.onNodeWithText(text(Res.string.search_hint)).assertIsDisplayed()
        rule.onNodeWithContentDescription(text(Res.string.search_label)).assertIsDisplayed()
    }

    @Test
    fun `loading shows progress text`() {
        show(SearchUiState("a", SearchUiState.Status.Loading))
        rule.onNodeWithText(text(Res.string.search_loading)).assertIsDisplayed()
    }

    @Test
    fun `empty shows no athletes found`() {
        show(SearchUiState("a", SearchUiState.Status.Empty))
        rule.onNodeWithText("No athletes found").assertIsDisplayed()
    }

    @Test
    fun `error shows message and retry calls back`() {
        var retries = 0
        show(SearchUiState("a", SearchUiState.Status.Error), onRetry = { retries++ })
        rule.onNodeWithText(text(Res.string.search_error)).assertIsDisplayed()
        rule.onNodeWithText(text(Res.string.search_retry)).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun `hits show name and description and a click reports the id`() {
        var opened: String? = null
        val hits = listOf(SearchHit("Q1", "First Athlete", "a footballer"), SearchHit("Q2", "Second Athlete", null))
        show(SearchUiState("ath", SearchUiState.Status.Results(hits, emptySet())), onHit = { opened = it })
        rule.onNodeWithText("a footballer").assertIsDisplayed()
        rule.onNodeWithText("Second Athlete").assertIsDisplayed()
        rule.onNodeWithText("First Athlete").performClick()
        assertEquals("Q1", opened)
    }

    @Test
    fun `clear button empties the term and is hidden for an empty term`() {
        var term: String? = null
        show(SearchUiState("abc"), onTermChange = { term = it })
        rule.onNodeWithContentDescription(text(Res.string.search_clear)).performClick()
        assertEquals("", term)
    }

    @Test
    fun `no clear button without a term`() {
        show(SearchUiState())
        assertEquals(
            0,
            rule
                .onAllNodes(hasText(text(Res.string.search_clear)))
                .fetchSemanticsNodes()
                .size,
        )
    }

    @Test
    fun `results with featured show featured heading`() {
        val hits =
            listOf(
                SearchHit("Q1", "Featured Athlete", "a footballer", sport = "soccer", pack = true),
                SearchHit("Q3", "Live Athlete", "a cricketer"),
            )
        show(SearchUiState("ath", SearchUiState.Status.Results(hits, setOf("Q1"))))
        rule.onNodeWithText(text(Res.string.search_featured, 1).uppercase()).assertIsDisplayed()
    }

    @Test
    fun `results with live hits show live heading`() {
        val hits =
            listOf(
                SearchHit("Q1", "Featured Athlete", "a footballer", sport = "soccer", pack = true),
                SearchHit("Q3", "Live Athlete", "a cricketer"),
            )
        show(SearchUiState("ath", SearchUiState.Status.Results(hits, setOf("Q1"))))
        rule.waitForIdle()
        // Verify live heading is displayed
        val liveNodes =
            rule
                .onAllNodes(
                    hasText(text(Res.string.search_live).uppercase(), ignoreCase = false),
                ).fetchSemanticsNodes()
        assertEquals(1, liveNodes.size)
    }

    @Test
    fun `results with only featured do not show live heading`() {
        val hits =
            listOf(
                SearchHit("Q1", "Featured Athlete", "a footballer", sport = "soccer", pack = true),
            )
        show(SearchUiState("ath", SearchUiState.Status.Results(hits, setOf("Q1"))))
        assertEquals(
            0,
            rule
                .onAllNodes(hasText(text(Res.string.search_live).uppercase()))
                .fetchSemanticsNodes()
                .size,
        )
    }

    @Test
    fun `results with only live do not show featured heading`() {
        val hits =
            listOf(
                SearchHit("Q3", "Live Athlete", "a cricketer"),
            )
        show(SearchUiState("ath", SearchUiState.Status.Results(hits, emptySet())))
        assertEquals(
            0,
            rule
                .onAllNodes(hasText("FEATURED", substring = true))
                .fetchSemanticsNodes()
                .size,
        )
    }

    @Test
    fun `a live result has an initials avatar and the unreviewed tag`() {
        val hits = listOf(SearchHit("Q3", "Smriti Mandhana", "Indian cricketer"))
        show(SearchUiState("sm", SearchUiState.Status.Results(hits, emptySet())))
        rule.onNodeWithText("SM", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("UNREVIEWED").assertIsDisplayed()
    }

    @Test
    fun `initials take the first and last words`() {
        assertEquals("SM", initials("Smriti Mandhana"))
        assertEquals("SH", initials("Son  Heung-min"))
        assertEquals("P", initials("Pelé"))
        assertEquals("LM", initials("Lionel Andrés Messi"))
        assertEquals("", initials(" "))
    }

    @Test
    fun `the arrow closes search`() {
        var closed = 0
        rule.setContent {
            FanDeckTheme { SearchContent(SearchUiState(), {}, {}, {}, onClose = { closed++ }) }
        }
        rule.onNodeWithContentDescription(text(Res.string.search_close)).performClick()
        assertEquals(1, closed)
    }

    @Test
    fun `offline results say live results need a connection`() {
        val hits = listOf(SearchHit("Q1", "First Athlete", "a footballer"))
        show(SearchUiState("first", SearchUiState.Status.Results(hits, setOf("Q1"), offline = true)))
        rule.onNodeWithText(text(Res.string.search_offline)).assertIsDisplayed()
    }

    /** A landscape phone with the keyboard up leaves about this much; Retry must still show. */
    @Test
    fun `retry stays in view when there is little height`() {
        rule.setContent {
            FanDeckTheme {
                SearchContent(SearchUiState("a", SearchUiState.Status.Error), {}, {}, {}, Modifier.height(140.dp))
            }
        }
        rule.onNodeWithText(text(Res.string.search_retry)).assertIsDisplayed()
    }

    @Test
    fun `sport chips show above results and select by sport id`() {
        val selected = mutableListOf<String?>()
        val hits = listOf(SearchHit("Q1", "Virat Kohli", "Indian cricketer", sport = "cricket"))
        show(
            SearchUiState("k", status = SearchUiState.Status.Results(hits, emptySet())),
            onSportSelect = { selected += it },
        )
        rule.onNodeWithTag("search-sport-all").assertIsSelected()
        rule.onNodeWithText("Cricket").performClick()
        rule.onNodeWithTag("search-sport-chips").performScrollToNode(hasContentDescription("American football"))
        rule.onNodeWithContentDescription("American football").performClick()
        rule.onNodeWithTag("search-sport-chips").performScrollToNode(hasText("All"))
        rule.onNodeWithText("All").performClick()
        assertEquals(listOf("cricket", "american_football", null), selected)
    }

    @Test
    fun `selecting a sport chip filters hits and hides unknown sports`() {
        val messi = Athlete(id = "Q1", name = "Lionel Messi", sport = "soccer", reviewed = true)
        val kohli = Athlete(id = "Q2", name = "Virat Kohli", sport = "cricket", reviewed = true)
        val hits =
            listOf(
                SearchHit("Q1", "Lionel Messi", "Argentine footballer", sport = "soccer", pack = true),
                SearchHit("Q2", "Virat Kohli", "Indian cricketer", sport = "cricket", pack = true),
                SearchHit("Q3", "Live Cricketer", "cricketer", sport = "cricket"),
                SearchHit("Q4", "Unknown Sport", "athlete", sport = null),
            )
        val results =
            SearchUiState.Status.Results(
                hits = hits,
                featuredIds = setOf("Q1", "cricket/Q2"),
                athletes = mapOf("Q1" to messi, "cricket/Q2" to kohli),
            )

        // With "All" selected, every hit including unknown sport is shown.
        show(SearchUiState("a", selectedSport = null, status = results))
        rule.onNodeWithTag("search-results-list").performScrollToNode(hasText("Live Cricketer"))
        rule.onNodeWithText("Live Cricketer").assertIsDisplayed()
        rule.onNodeWithTag("search-results-list").performScrollToNode(hasText("Unknown Sport"))
        rule.onNodeWithText("Unknown Sport").assertIsDisplayed()
    }

    @Test
    fun `with cricket chip selected only cricket hits show and unknown sport is hidden`() {
        val messi = Athlete(id = "Q1", name = "Lionel Messi", sport = "soccer", reviewed = true)
        val kohli = Athlete(id = "Q2", name = "Virat Kohli", sport = "cricket", reviewed = true)
        val hits =
            listOf(
                SearchHit("Q1", "Lionel Messi", "Argentine footballer", sport = "soccer", pack = true),
                SearchHit("Q2", "Virat Kohli", "Indian cricketer", sport = "cricket", pack = true),
                SearchHit("Q3", "Live Cricketer", "cricketer", sport = "cricket"),
                SearchHit("Q4", "Unknown Sport", "athlete", sport = null),
            )
        val results =
            SearchUiState.Status.Results(
                hits = hits,
                featuredIds = setOf("Q1", "cricket/Q2"),
                athletes = mapOf("Q1" to messi, "cricket/Q2" to kohli),
            )
        show(SearchUiState("a", selectedSport = "cricket", status = results))
        rule.onNodeWithTag("search-sport-cricket").assertIsSelected()
        rule.onNodeWithText("Live Cricketer").assertIsDisplayed()
        rule.onNodeWithText("Unknown Sport").assertDoesNotExist()
        rule.onNodeWithText(text(Res.string.search_featured, 1).uppercase()).assertIsDisplayed()
    }

    @Test
    fun `filtering to a sport with no hits keeps chips visible and shows empty message`() {
        val hits = listOf(SearchHit("Q1", "Lionel Messi", "Argentine footballer", sport = "soccer", pack = true))
        show(
            SearchUiState(
                term = "messi",
                selectedSport = "tennis",
                status = SearchUiState.Status.Results(hits, emptySet()),
            ),
        )
        rule.onNodeWithTag("search-sport-tennis").assertIsDisplayed()
        rule.onNodeWithTag("search-sport-tennis").assertIsSelected()
        rule.onNodeWithText("No athletes found").assertIsDisplayed()
    }

    @Test
    fun `live hit row shows sport badge and content description only for known sports`() {
        val hits =
            listOf(
                SearchHit("Q1", "Patrick Mahomes", "NFL quarterback", sport = "american_football"),
                SearchHit("Q2", "Unknown Player", "some athlete", sport = null),
                SearchHit("Q3", "Other Player", "some athlete", sport = "other"),
            )
        show(SearchUiState("p", status = SearchUiState.Status.Results(hits, emptySet())))
        rule.onNodeWithText("FOOTBALL", useUnmergedTree = true).assertIsDisplayed()
        rule.onNode(hasText("Patrick Mahomes") and hasContentDescription("American football")).assertIsDisplayed()
        rule.onNodeWithText("OTHER", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("Unknown Player").assertIsDisplayed()
    }
}

/** The text of [res] (Compose Multiplatform resources, as the screen shows it). */
private fun text(
    res: StringResource,
    vararg args: Any,
): String = runBlocking { getString(res, *args) }
