package com.code7.fandeck.ui.table

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class TableScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var searches = 0
    private var deals = 0
    private var dismissed = 0
    private val clicked = mutableListOf<String>()
    private val held = mutableListOf<String>()
    private val kept = mutableListOf<Pair<String, Int>>()

    private fun show(
        state: TableUiState,
        reduceMotion: Boolean = true,
    ) {
        composeTestRule.setContent {
            FanDeckTheme(darkTheme = true) {
                TableContent(
                    state = state,
                    onSearch = { searches++ },
                    onDealAgain = { deals++ },
                    onCardClick = { clicked += it },
                    onDismissNotice = { dismissed++ },
                    onKeepSlot = { id, slot -> kept += id to slot },
                    reduceMotion = reduceMotion,
                    onCardHold = { held += it },
                )
            }
        }
    }

    private fun dealt(
        cards: List<TableCardUi> = TableSamples.cards(),
        notice: TableNotice? = null,
    ) = TableUiState.Dealt(number = 1, seed = 5L, cards = cards, notice = notice)

    @Test
    fun `cards are a list in deal order`() {
        val cards = TableSamples.cards(pinned = setOf("Q5"))
        show(dealt(cards))
        val list =
            composeTestRule
                .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionInfo))
                .fetchSemanticsNode()
        assertEquals(cards.size, list.config[SemanticsProperties.CollectionInfo].rowCount)
        val items =
            composeTestRule
                .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionItemInfo))
                .fetchSemanticsNodes()
                .sortedBy { it.config[SemanticsProperties.CollectionItemInfo].rowIndex }
        val names = items.map { it.config[SemanticsProperties.ContentDescription].single() }
        assertEquals("Erling Haaland, forward, Norway", names.first())
        assertEquals("Sam Kerr, forward, Australia, pinned", names[4])
        assertEquals(cards.size, names.size)
        assertEquals(
            items.indices.map { it.toFloat() },
            items.map { it.config[SemanticsProperties.TraversalIndex] },
        )
    }

    @Test
    fun `the list has a deal again action, and so does the deck`() {
        show(dealt())
        val list = composeTestRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionInfo))
        val action =
            list
                .fetchSemanticsNode()
                .config
                .getOrNull(SemanticsActions.CustomActions)
                .orEmpty()
                .single()
        assertEquals("Deal again", action.label)
        action.action()
        composeTestRule.onNode(hasContentDescription("Deal again") and hasClickAction()).performClick()
        assertEquals(2, deals)
    }

    @Test
    fun `tapping a card picks it up and search opens search`() {
        show(dealt())
        composeTestRule.onNodeWithContentDescription("Megan Rapinoe, wing half, United States").performClick()
        composeTestRule.onNodeWithContentDescription("Search athletes").performClick()
        assertEquals(listOf("Q2"), clicked)
        assertEquals(1, searches)
    }

    @Test
    fun `a card is held for 600 ms to pin it, and a shorter press picks it up`() {
        show(dealt())
        val card = composeTestRule.onNodeWithContentDescription("Megan Rapinoe, wing half, United States")
        composeTestRule.mainClock.autoAdvance = false
        card.performTouchInput { down(center) }
        composeTestRule.mainClock.advanceTimeBy(500L)
        card.performTouchInput { up() }
        composeTestRule.mainClock.advanceTimeBy(500L)
        assertEquals(listOf("Q2"), clicked)
        assertEquals(emptyList<String>(), held)

        card.performTouchInput { down(center) }
        composeTestRule.mainClock.advanceTimeBy(700L)
        assertEquals(listOf("Q2"), held)
        card.performTouchInput { up() }
        composeTestRule.mainClock.advanceTimeBy(500L)
        assertEquals(listOf("Q2"), clicked)
    }

    @Test
    fun `cold deal shows the toast once the cards land and hides it later`() {
        composeTestRule.mainClock.autoAdvance = false
        show(dealt(notice = TableNotice.RANDOM_DEAL), reduceMotion = false)
        composeTestRule.mainClock.advanceTimeBy(1_000L)
        composeTestRule.onAllNodesWithText("Dealt 10 cards at random").assertCountEquals(0)
        composeTestRule.mainClock.advanceTimeBy(3_000L)
        composeTestRule.onNodeWithText("Dealt 10 cards at random").assertIsDisplayed()
        composeTestRule.onNodeWithText("Tap one to pick it up").assertIsDisplayed()
        composeTestRule.mainClock.advanceTimeBy(5_000L)
        assertEquals(1, dismissed)
    }

    /**
     * Back from search the table is composed again from its saved state: the deal lies at rest
     * at once, with its tip, instead of flying from the deck again (agent07, T17 review).
     */
    @Test
    fun `coming back to the table does not deal the cards again`() {
        val tip = "Tap to pick up · hold to pin · deck deals again"
        composeTestRule.mainClock.autoAdvance = false
        val restoration = StateRestorationTester(composeTestRule)
        restoration.setContent {
            FanDeckTheme(darkTheme = true) {
                TableContent(
                    state = dealt(notice = TableNotice.TIP),
                    onSearch = {},
                    onDealAgain = {},
                    onCardClick = {},
                    onDismissNotice = {},
                    reduceMotion = false,
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(FRAME)
        // A fresh deal: the tip waits for the cards to land.
        composeTestRule.onAllNodesWithText(tip).assertCountEquals(0)
        composeTestRule.mainClock.advanceTimeBy(5_000L)
        composeTestRule.onNodeWithText(tip).assertExists()

        restoration.emulateSavedInstanceStateRestore()
        composeTestRule.mainClock.advanceTimeBy(FRAME)
        composeTestRule.onNodeWithText(tip).assertExists()
    }

    @Test
    fun `the tip shows for a returning user and hides on tap`() {
        show(dealt(notice = TableNotice.TIP))
        composeTestRule.onNodeWithText("Tap to pick up · hold to pin · deck deals again").performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun `a pinned card without a slot gets one saved`() {
        show(dealt(TableSamples.cards(pinned = setOf("Q1"))))
        composeTestRule.waitForIdle()
        assertEquals(listOf("Q1"), kept.map { it.first })
    }

    @Test
    fun `empty table says so`() {
        show(TableUiState.Empty)
        composeTestRule.onNodeWithText("No cards to deal yet").assertIsDisplayed()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountEquals(n: Int) =
        assertEquals(n, fetchSemanticsNodes().size)

    private companion object {
        const val FRAME = 16L
    }
}
