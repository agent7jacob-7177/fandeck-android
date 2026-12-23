package com.code7.fandeck.ui.table

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import com.code7.fandeck.data.settings.DeckChoice
import com.code7.fandeck.domain.table.DeckOptions
import com.code7.fandeck.domain.table.DeckPack
import com.code7.fandeck.ui.feedback.CardFeedback
import com.code7.fandeck.ui.feedback.FeedbackEvent
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class FakeCardFeedback : CardFeedback {
    val events = mutableListOf<FeedbackEvent>()

    override fun play(event: FeedbackEvent) {
        events += event
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TableFeedbackTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun dragTableCard_playsPickUpThenPutDownOnce() {
        val feedback = FakeCardFeedback()
        val area = TableArea(400f, 600f, columns = 2)
        val box = CardBox(x = 40f, y = 40f, rotation = 0f, column = 0, row = 0)
        val frame = DragFrame(box, cardWidth = 100f, area = area)

        rule.setContent {
            FanDeckTheme {
                CompositionLocalProvider(LocalCardFeedback provides feedback) {
                    val moved = rememberMovedCards(1)
                    Box(
                        Modifier
                            .size(100.dp, 140.dp)
                            .dragAround("card-1", frame, moved)
                            .testTag("drag-card"),
                    )
                }
            }
        }

        rule.onNodeWithTag("drag-card").performTouchInput { swipeRight() }
        rule.waitForIdle()

        assertEquals(listOf(FeedbackEvent.PICK_UP, FeedbackEvent.PUT_DOWN), feedback.events)
    }

    @Test
    fun sportChip_playsSelectOncePerTap() {
        val feedback = FakeCardFeedback()

        rule.setContent {
            FanDeckTheme {
                CompositionLocalProvider(LocalCardFeedback provides feedback) {
                    SportChip(
                        label = "Cricket",
                        accessibilityLabel = "Cricket",
                        style = null,
                        selected = false,
                        tag = "chip-cricket",
                        onClick = {},
                    )
                }
            }
        }

        rule.onNodeWithTag("chip-cricket").performClick()
        rule.waitForIdle()

        assertEquals(listOf(FeedbackEvent.SELECT), feedback.events)
    }

    @Test
    fun deckSheet_choosingNewDeck_playsSelectOnce() {
        val feedback = FakeCardFeedback()
        val options =
            DeckOptions(
                current = DeckChoice("p1", null),
                packs =
                    listOf(
                        DeckPack(packId = "p1", title = "Pack 1", teams = emptyList(), installed = true),
                        DeckPack(packId = "p2", title = "Pack 2", teams = emptyList(), installed = true),
                    ),
            )

        rule.setContent {
            FanDeckTheme {
                CompositionLocalProvider(LocalCardFeedback provides feedback) {
                    DeckSheetHost(
                        options = options,
                        onChoose = {},
                        onDismiss = {},
                    ) {}
                }
            }
        }

        rule.onNodeWithText("Pack 2").performClick()
        rule.onNodeWithTag("deck-done-button").performClick()
        rule.waitForIdle()

        assertEquals(listOf(FeedbackEvent.SELECT), feedback.events)
    }
}
