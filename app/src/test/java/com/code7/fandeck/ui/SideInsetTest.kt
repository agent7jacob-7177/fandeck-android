package com.code7.fandeck.ui

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.data.wikidata.SearchHit
import com.code7.fandeck.ui.about.AboutScreen
import com.code7.fandeck.ui.search.SearchContent
import com.code7.fandeck.ui.search.SearchUiState
import com.code7.fandeck.ui.settings.SportsSettingsScreen
import com.code7.fandeck.ui.table.SportChips
import com.code7.fandeck.ui.table.TableContent
import com.code7.fandeck.ui.table.TableSamples
import com.code7.fandeck.ui.table.TableUiState
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val COLUMN = 60
private const val FEATURED = 8

/**
 * Task 2881: the iPhone Duo keeps the clock and Wi-Fi in a column at the right edge, so no control
 * may lie in a side inset. mdpi: one px is one dp.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w480dp-h700dp-mdpi")
class SideInsetTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `the table's search and menu lie outside a right-hand cutout`() {
        show(WindowInsetsCompat.Type.displayCutout()) { Table() }
        assertClear("table-search-button", "table-overflow-button")
    }

    @Test
    fun `the table's search and menu lie outside a right-hand system bar`() {
        show(WindowInsetsCompat.Type.navigationBars()) { Table() }
        assertClear("table-search-button", "table-overflow-button")
    }

    @Test
    fun `search lies outside a right-hand cutout`() {
        show(WindowInsetsCompat.Type.displayCutout()) { SearchContent(SearchUiState("a"), {}, {}, {}) }
        assertClear("search-back-button", "search-field", "search-clear-button")
    }

    @Test
    fun `below the chips the featured cards run to the screen edge and the last clears the column`() {
        show(WindowInsetsCompat.Type.displayCutout()) { Search(Sports.ALL) }
        val width = rule.onRoot().getUnclippedBoundsInRoot().width
        assertEquals(width, rule.onNodeWithTag("search-featured-cards").getUnclippedBoundsInRoot().right)
        rule.onNodeWithTag("search-featured-cards").performScrollToIndex(FEATURED - 1)
        assertClear("search-result-${FEATURED - 1}", "search-back-button", "search-field", "search-clear-button")
    }

    @Test
    fun `below the chips a left-hand column is cleared by the first card`() {
        show(WindowInsetsCompat.Type.displayCutout(), left = COLUMN, right = 0) { Search(Sports.ALL) }
        assertEquals(0.dp, rule.onNodeWithTag("search-featured-cards").getUnclippedBoundsInRoot().left)
        assertStartsClear("search-result-0")
        assertStartsClear("search-back-button")
    }

    @Test
    fun `with no chips above them the featured cards stay beside the column`() {
        show(WindowInsetsCompat.Type.displayCutout()) { Search(listOf("soccer")) }
        assertClear("search-featured-cards")
    }

    @Test
    fun `search's chips stay beside the column and the last scrolls into view`() {
        show(WindowInsetsCompat.Type.displayCutout()) { Search(Sports.ALL) }
        assertChipsBesideColumn("search-sport-all", "search-sport-${Sports.ALL.last()}")
    }

    @Test
    fun `the table's chips stay beside the column and the last scrolls into view`() {
        show(WindowInsetsCompat.Type.displayCutout()) { Table(SportChips(Sports.ALL, selected = null)) }
        assertChipsBesideColumn("sport-chip-all", "sport-chip-${Sports.ALL.last()}")
    }

    @Test
    fun `settings lie outside a left-hand cutout`() {
        show(WindowInsetsCompat.Type.displayCutout(), left = COLUMN, right = 0) {
            SportsSettingsScreen(emptySet(), {}, {})
        }
        assertStartsClear("settings-back-button")
    }

    @Test
    fun `about lies outside a left-hand cutout`() {
        show(WindowInsetsCompat.Type.displayCutout(), left = COLUMN, right = 0) { AboutScreen("1.0", {}) }
        assertStartsClear("about-back-button")
    }

    private fun assertStartsClear(tag: String) {
        val start = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot().left
        assertTrue("$tag starts at $start", start >= COLUMN.dp)
    }

    /** At rest no chip is drawn in the column, and the [last] one can be scrolled to, clear of it. */
    private fun assertChipsBesideColumn(
        first: String,
        last: String,
    ) {
        val edge = rule.onRoot().getUnclippedBoundsInRoot().width - COLUMN.dp
        rule.onNodeWithTag(first).assertIsDisplayed()
        (listOf("All") + Sports.ALL).indices.forEach { index ->
            val tag = if (index == 0) first else first.replace("all", Sports.ALL[index - 1])
            // Clipped bounds: what is drawn of the chip.
            val drawn = rule.onNodeWithTag(tag).getBoundsInRoot()
            assertTrue("$tag is drawn to ${drawn.right}, the column starts at $edge", drawn.right <= edge)
        }
        rule.onNodeWithTag(last).performScrollTo().assertIsDisplayed()
        assertClear(last)
    }

    private fun assertClear(vararg tags: String) {
        val edge = rule.onRoot().getUnclippedBoundsInRoot().width - COLUMN.dp
        tags.forEach { tag ->
            val bounds = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
            assertTrue("$tag ends at ${bounds.right}, the column starts at $edge", bounds.right <= edge)
        }
    }

    @Composable
    private fun Search(sports: List<String>) {
        val hits = (1..FEATURED).map { SearchHit("Q$it", "Athlete $it", null, sport = "soccer", pack = true) }
        val results = SearchUiState.Status.Results(hits, hits.mapTo(mutableSetOf()) { it.key })
        SearchContent(SearchUiState("a", results, sports = sports), {}, {}, {})
    }

    @Composable
    private fun Table(chips: SportChips? = null) =
        TableContent(
            state =
                TableUiState.Dealt(
                    number = 1,
                    seed = 7L,
                    cards = TableSamples.cards(),
                    notice = null,
                    sportChips = chips,
                ),
            onSearch = {},
            onDealAgain = {},
            onCardClick = {},
            onDismissNotice = {},
            reduceMotion = true,
        )

    private fun show(
        type: Int,
        left: Int = 0,
        right: Int = COLUMN,
        content: @Composable () -> Unit,
    ) {
        lateinit var view: View
        rule.setContent {
            view = LocalView.current
            FanDeckTheme(content = content)
        }
        rule.waitForIdle()
        rule.runOnUiThread {
            val insets = WindowInsetsCompat.Builder().setInsets(type, Insets.of(left, 0, right, 0)).build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        rule.waitForIdle()
    }
}
