package com.code7.fandeck.ui.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The search field against a term that comes back from its owner late, or from outside (task 2566). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SearchFieldTest {
    @get:Rule
    val rule = createComposeRule()

    private var term by mutableStateOf("")
    private val reported = mutableListOf<String>()

    /** Not snapshot state: only a rebuilt screen sees it, as with the new ViewModel after process death. */
    private var newOwnersTerm: String? = null

    private fun show() {
        rule.setContent { Content() }
        rule.waitForIdle()
    }

    @androidx.compose.runtime.Composable
    private fun Content() {
        FanDeckTheme { SearchContent(SearchUiState(newOwnersTerm ?: term), { reported += it }, {}, {}) }
    }

    private fun type(text: String) {
        text.forEach {
            rule.onNodeWithTag("search-field").performTextInput(it.toString())
            rule.waitForIdle()
        }
    }

    private fun arrive(incoming: String) {
        term = incoming
        rule.waitForIdle()
    }

    private fun assertField(expected: String) {
        val node = rule.onNodeWithTag("search-field").fetchSemanticsNode()
        assertEquals(expected, node.config[SemanticsProperties.EditableText].text)
    }

    @Test
    fun `no letter is lost when the term comes back late`() {
        show()
        var echoed = 0
        "ronaldo".forEachIndexed { index, letter ->
            type(letter.toString())
            // The owner is one report behind: it echoes only what the field really told it.
            if (index > 0) arrive(reported[echoed++])
        }
        // Then the rest arrive; bounded, as a field that reports its own echo would never end.
        while (echoed < reported.size && echoed < 30) arrive(reported[echoed++])
        assertField("ronaldo")
        assertEquals("ronaldo", term)
    }

    @Test
    fun `no letter is lost when echoes are skipped`() {
        show()
        type("ron")
        arrive(reported[1])
        type("al")
        arrive(reported[3])
        type("do")
        arrive(reported.last())
        assertField("ronaldo")
    }

    @Test
    fun `clear empties the field, and late echoes do not bring the text back`() {
        show()
        type("me")
        arrive("me")
        type("ssi")
        rule.onNodeWithTag("search-clear-button").performClick()
        rule.waitForIdle()
        arrive("mes")
        arrive("messi")
        arrive("")
        assertField("")
        assertEquals("", reported.last())
    }

    @Test
    fun `a term set from outside is shown and not reported back`() {
        show()
        type("me")
        arrive("me")
        reported.clear()
        arrive("kohli")
        assertField("kohli")
        assertEquals(emptyList<String>(), reported)
        // A term the field reported long ago is an outside one again.
        arrive("me")
        assertField("me")
    }

    @Test
    fun `the text survives a rotation`() {
        val restoration = StateRestorationTester(rule)
        restoration.setContent { Content() }
        type("messi")
        arrive("messi")
        reported.clear()
        restoration.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        assertField("messi")
        assertEquals(emptyList<String>(), reported)
    }

    @Test
    fun `after a process restore the text is kept and reported to the new owner`() {
        val restoration = StateRestorationTester(rule)
        restoration.setContent { Content() }
        type("messi")
        arrive("messi")
        reported.clear()
        // The process died: the new ViewModel starts with an empty term.
        newOwnersTerm = ""
        restoration.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        assertField("messi")
        assertEquals(listOf("messi"), reported)
    }

    /** A refocused field brings the keyboard back up over the lifted card (task 3477). */
    @Test
    @Config(sdk = [26])
    fun `on Android 8 the field does not take the focus back under a lifted card`() {
        var focus by mutableStateOf(true)
        rule.setContent { FanDeckTheme { SearchContent(SearchUiState(""), {}, {}, {}, focus = focus) } }
        rule.waitForIdle()
        rule.onNodeWithTag("search-field").assertIsFocused()

        focus = false
        rule.waitForIdle()

        rule.onNodeWithTag("search-field").assertIsNotFocused()
    }
}
