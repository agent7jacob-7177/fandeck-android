package com.code7.fandeck.ui.table

import android.graphics.Rect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.DpRect
import com.code7.fandeck.ui.feedback.CardFeedback
import com.code7.fandeck.ui.feedback.FeedbackEvent
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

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
    private val heard = mutableListOf<FeedbackEvent>()
    private val feedback =
        object : CardFeedback {
            override fun play(event: FeedbackEvent) {
                heard += event
            }
        }

    private fun show(
        state: TableUiState,
        reduceMotion: Boolean = true,
    ) {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalCardFeedback provides feedback) {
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
        assertEquals("Erling Haaland, forward, Norway, Soccer", names.first())
        assertEquals("Sam Kerr, forward, Australia, Soccer, pinned", names[4])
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
        // The first deal, made by the app, was silent; the user's own are heard, whichever way.
        composeTestRule.waitForIdle()
        assertEquals(emptyList<FeedbackEvent>(), heard)
        action.action()
        composeTestRule.onNode(hasContentDescription("Deal again") and hasClickAction()).performClick()
        assertEquals(2, deals)
        assertEquals(listOf(FeedbackEvent.DEAL, FeedbackEvent.DEAL), heard)
    }

    /**
     * Compose gives the accessibility tree only the part of a node that nothing drawn above it
     * covers, and the card list once covered the whole deck (task 2558). The test window has no
     * navigation bar, so the deck then had no part left at all.
     */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // The pruning needs a real android.graphics.Region.
    fun `the card list leaves the whole deck to the screen reader`() {
        show(dealt())
        val deck = composeTestRule.onNodeWithTag("table-deck").fetchSemanticsNode()
        val root = deck.root as ViewRootForTest
        val view = root.view
        val heard = Rect()
        composeTestRule.runOnIdle {
            val info = view.accessibilityNodeProvider.createAccessibilityNodeInfo(deck.id)
            checkNotNull(info) { "the deck is not in the accessibility tree" }.getBoundsInScreen(heard)
        }
        // All of the deck that is on the screen: it reaches below the bottom edge.
        val screen = root.semanticsOwner.rootSemanticsNode.boundsInRoot
        val shown = deck.boundsInRoot.intersect(screen)
        assertEquals(shown.height.roundToInt(), heard.height())
        assertEquals(shown.width.roundToInt(), heard.width())
    }

    @Test
    fun `tapping a card picks it up and search opens search`() {
        show(dealt())
        composeTestRule.onNodeWithContentDescription("Megan Rapinoe, wing half, United States, Soccer").performClick()
        composeTestRule.onNodeWithContentDescription("Search athletes").performClick()
        assertEquals(listOf("Q2"), clicked)
        assertEquals(1, searches)
    }

    @Test
    fun `a card is held for 600 ms to pin it, and a shorter press picks it up`() {
        show(dealt())
        val card = composeTestRule.onNodeWithContentDescription("Megan Rapinoe, wing half, United States, Soccer")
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

    @Test
    fun `the toast waits for the sports picker to go and then has its full time`() {
        var covered by mutableStateOf(true)
        val state = dealt(notice = TableNotice.RANDOM_DEAL)
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            CompositionLocalProvider(LocalTableCovered provides covered) {
                FanDeckTheme(darkTheme = true) {
                    TableContent(
                        state = state,
                        onSearch = {},
                        onDealAgain = {},
                        onCardClick = {},
                        onDismissNotice = { dismissed++ },
                        onKeepSlot = { _, _ -> },
                        reduceMotion = false,
                        onCardHold = {},
                    )
                }
            }
        }
        composeTestRule.mainClock.advanceTimeBy(20_000L)
        composeTestRule.onAllNodesWithText("Dealt 10 cards at random").assertCountEquals(0)
        assertEquals(0, dismissed)
        composeTestRule.runOnIdle { covered = false }
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(4_000L)
        composeTestRule.onNodeWithText("Dealt 10 cards at random").assertIsDisplayed()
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
    fun `a card dragged across the table stays where it is left, on top, and is not picked up (task 421)`() {
        show(dealt())
        val rapinoe = composeTestRule.onNodeWithContentDescription("Megan Rapinoe, wing half, United States, Soccer")
        val kane = composeTestRule.onNodeWithContentDescription("Harry Kane, forward, England, Soccer")
        val target = kane.getUnclippedBoundsInRoot()
        val start = rapinoe.getUnclippedBoundsInRoot()
        rapinoe.performTouchInput {
            swipe(center, center + Offset((target.left - start.left).toPx(), (target.top - start.top).toPx()), 400L)
        }
        composeTestRule.waitForIdle()
        val moved = rapinoe.getUnclippedBoundsInRoot()
        assertEquals(target.left.value, moved.left.value, 2f)
        assertEquals(target.top.value, moved.top.value, 2f)
        assertEquals(emptyList<String>(), clicked)
        assertEquals(emptyList<String>(), held)
        // Rapinoe now lies over Kane: a tap there picks her up, and a tap still works after a drag.
        composeTestRule.onRoot().performTouchInput { click(moved.center()) }
        assertEquals(listOf("Q2"), clicked)
    }

    @Test
    fun `a card dragged off the table stops at its edge (task 421)`() {
        show(dealt())
        val card = composeTestRule.onNodeWithContentDescription("Megan Rapinoe, wing half, United States, Soccer")
        card.performTouchInput { swipe(center, center + Offset(-5_000f, -5_000f), 300L) }
        composeTestRule.waitForIdle()
        val bounds = card.getUnclippedBoundsInRoot()
        assertTrue("left ${bounds.left}", bounds.left.value >= -1f)
        val root = composeTestRule.onRoot().getUnclippedBoundsInRoot()
        card.performTouchInput { swipe(center, center + Offset(5_000f, 5_000f), 300L) }
        composeTestRule.waitForIdle()
        val far = card.getUnclippedBoundsInRoot()
        assertTrue("right ${far.right}", far.right.value <= root.right.value + 1f)
        assertTrue("bottom ${far.bottom}", far.bottom.value <= root.bottom.value - TableSpec.DECK_STRIP + 1f)
    }

    @Test
    fun `dragged cards go back to their places at the next deal, and keep them until then (task 421)`() {
        var state by mutableStateOf<TableUiState>(dealt())
        val restoration = StateRestorationTester(composeTestRule)
        restoration.setContent {
            FanDeckTheme(darkTheme = true) {
                TableContent(state, {}, {}, {}, {}, reduceMotion = true)
            }
        }
        val card = composeTestRule.onNodeWithContentDescription("Megan Rapinoe, wing half, United States, Soccer")
        val dealtAt = card.getUnclippedBoundsInRoot()
        card.performTouchInput { swipe(center, center + Offset(0f, 200f), 300L) }
        composeTestRule.waitForIdle()
        val movedTo = card.getUnclippedBoundsInRoot()
        assertTrue(movedTo.top > dealtAt.top)

        restoration.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()
        assertEquals(movedTo, card.getUnclippedBoundsInRoot())

        state = (state as TableUiState.Dealt).copy(number = 2)
        composeTestRule.waitForIdle()
        assertEquals(dealtAt, card.getUnclippedBoundsInRoot())
    }

    @Test
    fun `cards keep their deal order for TalkBack after a drag (task 421)`() {
        show(dealt())
        composeTestRule
            .onNodeWithContentDescription("Erling Haaland, forward, Norway, Soccer")
            .performTouchInput { swipe(center, center + Offset(150f, 300f), 300L) }
        composeTestRule.waitForIdle()
        val first =
            composeTestRule
                .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionItemInfo))
                .fetchSemanticsNodes()
                .minBy { it.config[SemanticsProperties.TraversalIndex] }
        assertEquals(
            "Erling Haaland, forward, Norway, Soccer",
            first.config[SemanticsProperties.ContentDescription].single(),
        )
    }

    @Test
    fun `empty table says so`() {
        show(TableUiState.Empty)
        composeTestRule.onNodeWithText("No cards to deal yet").assertIsDisplayed()
    }

    /** The centre of a rect in dp, in px for touch input. */
    private fun DpRect.center(): Offset {
        val density = composeTestRule.density.density
        return Offset((left.value + right.value) / 2 * density, (top.value + bottom.value) / 2 * density)
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountEquals(n: Int) =
        assertEquals(n, fetchSemanticsNodes().size)

    private companion object {
        const val FRAME = 16L
    }
}
