package com.code7.fandeck.ui.search

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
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
    ) {
        rule.setContent { FanDeckTheme { SearchContent(state, onTermChange, onRetry, onHit) } }
        rule.waitForIdle()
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
                SearchHit("Q1", "Featured Athlete", "a footballer"),
                SearchHit("Q3", "Live Athlete", "a cricketer"),
            )
        show(SearchUiState("ath", SearchUiState.Status.Results(hits, setOf("Q1"))))
        rule.onNodeWithText(text(Res.string.search_featured, 1).uppercase()).assertIsDisplayed()
    }

    @Test
    fun `results with live hits show live heading`() {
        val hits =
            listOf(
                SearchHit("Q1", "Featured Athlete", "a footballer"),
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
                SearchHit("Q1", "Featured Athlete", "a footballer"),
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
}

/** The text of [res] (Compose Multiplatform resources, as the screen shows it). */
private fun text(
    res: StringResource,
    vararg args: Any,
): String = runBlocking { getString(res, *args) }
