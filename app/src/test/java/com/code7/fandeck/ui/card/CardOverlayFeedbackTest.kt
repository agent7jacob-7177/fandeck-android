package com.code7.fandeck.ui.card

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.domain.RailRow
import com.code7.fandeck.ui.feedback.CardFeedback
import com.code7.fandeck.ui.feedback.FeedbackEvent
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.pin.PinState
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class CardOverlayFeedbackTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private class FakeCardFeedback : CardFeedback {
        val events = mutableListOf<FeedbackEvent>()

        override fun play(event: FeedbackEvent) {
            events += event
        }
    }

    private fun sampleAthlete() =
        Athlete(
            id = "test-1",
            name = "Test Player",
            sport = "soccer",
            reviewed = true,
        )

    private fun sampleRows(count: Int = 20): List<RailRow> =
        (0 until count).map { i ->
            RailRow(
                year = 2025 - i,
                label = "Club $i",
            )
        }

    private fun openState(
        year: Int? = null,
        closing: Boolean = false,
    ) = CardOverlayUiState.Open(
        athlete = sampleAthlete(),
        sport = null,
        rows = sampleRows(5),
        year = year,
        pin = PinState.OFF,
        closing = closing,
    )

    @Test
    fun pickUpTurnAndPutDownEachPlayOncePerAction() {
        val feedback = FakeCardFeedback()
        var state by mutableStateOf<CardOverlayUiState>(openState())
        var droppedCalled = false

        composeTestRule.setContent {
            FanDeckTheme {
                CompositionLocalProvider(LocalCardFeedback provides feedback) {
                    CardOverlay(
                        state = state,
                        actions =
                            CardOverlayActions(
                                selectYear = { year ->
                                    state = openState(year = year)
                                },
                                backToToday = {
                                    state = openState(year = null)
                                },
                                close = {
                                    state = openState(year = (state as? CardOverlayUiState.Open)?.year, closing = true)
                                },
                                dropped = {
                                    droppedCalled = true
                                    state = CardOverlayUiState.Closed
                                },
                                pin = {},
                                share = {},
                            ),
                        reduceMotion = false,
                    ) {
                        Box(Modifier)
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        assertEquals(listOf(FeedbackEvent.PICK_UP), feedback.events)

        composeTestRule.onNodeWithTag("card-year-0").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf(FeedbackEvent.PICK_UP, FeedbackEvent.TURN), feedback.events)

        composeTestRule.onNodeWithText("Back to today").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf(FeedbackEvent.PICK_UP, FeedbackEvent.TURN, FeedbackEvent.TURN), feedback.events)

        composeTestRule.runOnUiThread {
            state = openState(closing = true)
        }
        // PUT_DOWN must not play when closing starts, only when it lands.
        assertFalse(droppedCalled)
        assertEquals(listOf(FeedbackEvent.PICK_UP, FeedbackEvent.TURN, FeedbackEvent.TURN), feedback.events)

        composeTestRule.waitForIdle()
        assertTrue(droppedCalled)
        assertEquals(
            listOf(FeedbackEvent.PICK_UP, FeedbackEvent.TURN, FeedbackEvent.TURN, FeedbackEvent.PUT_DOWN),
            feedback.events,
        )
    }

    @Test
    fun closingBeforeLiftEndsPlaysOnePutDown() {
        val feedback = FakeCardFeedback()
        var state by mutableStateOf<CardOverlayUiState>(openState())
        var droppedCalled = false
        composeTestRule.mainClock.autoAdvance = false

        composeTestRule.setContent {
            FanDeckTheme {
                CompositionLocalProvider(LocalCardFeedback provides feedback) {
                    CardOverlay(
                        state = state,
                        actions =
                            CardOverlayActions(
                                selectYear = {},
                                backToToday = {},
                                close = { state = openState(closing = true) },
                                dropped = {
                                    droppedCalled = true
                                    state = CardOverlayUiState.Closed
                                },
                                pin = {},
                                share = {},
                            ),
                        reduceMotion = false,
                    ) {
                        Box(Modifier)
                    }
                }
            }
        }

        // Advance only partway through the lift animation.
        composeTestRule.mainClock.advanceTimeBy(100L)
        assertEquals(listOf(FeedbackEvent.PICK_UP), feedback.events)

        // Close before lift ends.
        composeTestRule.runOnUiThread {
            state = openState(closing = true)
        }
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()

        assertTrue(droppedCalled)
        assertEquals(listOf(FeedbackEvent.PICK_UP, FeedbackEvent.PUT_DOWN), feedback.events)
    }

    @Test
    fun userScrollPlaysYearTickAndAppScrollIsSilent() {
        val feedback = FakeCardFeedback()
        val rows = sampleRows(25)

        composeTestRule.setContent {
            FanDeckTheme(darkTheme = true) {
                CompositionLocalProvider(LocalCardFeedback provides feedback) {
                    Box(Modifier.width(240.dp).height(260.dp)) {
                        CareerRail(
                            rows = rows,
                            selectedYear = 2010,
                            onSelectYear = {},
                            startDelayMillis = 0,
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        // App-made scroll to selectedYear = 2010 must be silent.
        assertEquals(emptyList<FeedbackEvent>(), feedback.events)

        composeTestRule.onNodeWithTag("card-year-15").performTouchInput {
            swipeDown()
        }
        composeTestRule.waitForIdle()

        assertTrue(feedback.events.contains(FeedbackEvent.YEAR_TICK))
        assertTrue(feedback.events.all { it == FeedbackEvent.YEAR_TICK })
    }

    /**
     * Once dragged, the rail stays where the reader left it when its height changes. The opening
     * year is an early one, so where the rail would put it depends on the height (task 2265).
     */
    @Test
    fun aDraggedRailIsNotPulledBackToItsOpeningYear() {
        val feedback = FakeCardFeedback()
        var height by mutableStateOf(260.dp)
        composeTestRule.setContent {
            FanDeckTheme(darkTheme = true) {
                CompositionLocalProvider(LocalCardFeedback provides feedback) {
                    Box(Modifier.testTag("rail").width(240.dp).height(height)) {
                        CareerRail(rows = sampleRows(25), selectedYear = 2001, onSelectYear = {}, startDelayMillis = 0)
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("rail").performTouchInput { swipeDown(startY = centerY, endY = bottom - 1f) }
        composeTestRule.waitForIdle()
        val top =
            composeTestRule
                .onNodeWithTag("card-year-0")
                .fetchSemanticsNode()
                .positionInRoot.y
        val ticks = feedback.events.size

        height = 200.dp
        composeTestRule.waitForIdle()

        val after =
            composeTestRule
                .onNodeWithTag("card-year-0")
                .fetchSemanticsNode()
                .positionInRoot.y
        assertEquals(top, after, 1f)
        assertEquals(ticks, feedback.events.size)
    }
}
