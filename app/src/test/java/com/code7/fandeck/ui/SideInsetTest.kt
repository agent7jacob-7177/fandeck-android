package com.code7.fandeck.ui

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.code7.fandeck.ui.about.AboutScreen
import com.code7.fandeck.ui.search.SearchContent
import com.code7.fandeck.ui.search.SearchUiState
import com.code7.fandeck.ui.settings.SportsSettingsScreen
import com.code7.fandeck.ui.table.TableContent
import com.code7.fandeck.ui.table.TableSamples
import com.code7.fandeck.ui.table.TableUiState
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val COLUMN = 60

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

    private fun assertClear(vararg tags: String) {
        val edge = rule.onRoot().getUnclippedBoundsInRoot().width - COLUMN.dp
        tags.forEach { tag ->
            val bounds = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
            assertTrue("$tag ends at ${bounds.right}, the column starts at $edge", bounds.right <= edge)
        }
    }

    @Composable
    private fun Table() =
        TableContent(
            state = TableUiState.Dealt(number = 1, seed = 7L, cards = TableSamples.cards(), notice = null),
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
