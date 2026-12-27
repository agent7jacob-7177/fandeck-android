package com.code7.fandeck.ui.table

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.data.user.TableSpot
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.ui.settings.SportPicker
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Task 2882: the table on a foldable's cover and inner screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "sw316dp-w316dp-h349dp-xhdpi")
class TableSmallWindowTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val baseline = TableViewModel.PHONE_CARDS

    private fun deal(
        cards: List<TableCardUi>,
        notice: TableNotice? = TableNotice.TIP,
    ) = TableUiState.Dealt(number = 1, seed = 7L, cards = cards, notice = notice)

    @Test
    fun aLowTableHoldsFewerCardsAndAllReadable() {
        // The cover at its strictest, with its bars gone, with and without the sport chips.
        for (height in listOf(301f, 249f)) {
            val count = TableGeometry.capacity(316f, height, baseline)
            assertTrue("$height: $count", count in 1..baseline)
            assertTrue(TableGeometry.readable(count, 316f, height))
        }
        assertEquals(baseline, TableGeometry.capacity(474f, 472f, baseline))
    }

    @Test
    fun rowsThatDoNotFitOverlapAboveTheDeck() {
        for (count in listOf(10, 16, 24)) {
            val area = TableArea(316f, 249f, TableGeometry.columns(316f, 249f, count))
            val width = TableGeometry.cardWidth(count, area)
            assertTrue("$count: $width", width >= TableSpec.READABLE_CARD_WIDTH)
            TableGeometry.boxes(TableSamples.cards(count = count), 7L, area, emptyMap()).forEach { box ->
                assertTrue("$count: ${box.y}", box.y >= TableSpec.TOP_BAR)
                assertTrue("$count: ${box.y}", box.y + width * TableSpec.CARD_ASPECT <= area.height - area.bottom + 1f)
            }
        }
    }

    @Test
    fun aFirstDealOnTheSmallestCover() {
        val count = TableGeometry.capacity(316f, 349f, baseline)
        show(deal(TableSamples.cards(count = count)))
        assertCardsReadable(count, 349)
        composeTestRule.onNodeWithTag("table-deck").assertExists()
    }

    @Test
    fun theSmallestCoverTellsWhatFitsUnderTheChips() {
        var plain = 0
        var chipped: Int? = null
        composeTestRule.setContent {
            FanDeckTheme(darkTheme = false) {
                TableContent(
                    TableUiState.Loading,
                    {},
                    {},
                    {},
                    {},
                    onCapacity = { plain = it },
                    onChipsCapacity = { chipped = it },
                )
            }
        }
        composeTestRule.waitForIdle()

        assertEquals(TableGeometry.capacity(316f, 349f, baseline), plain)
        assertEquals(TableGeometry.capacity(316f, 349f - TableSpec.SPORT_CHIPS, baseline), chipped)
    }

    @Test
    fun aLargerDealShownSmallKeepsItsCards() {
        show(deal(TableSamples.cards(count = 16), notice = null))
        assertCardsReadable(16, 349)
    }

    @Test
    @Config(qualifiers = "sw474dp-w474dp-h524dp-xhdpi")
    fun theCoverAsItIs() {
        show(deal(TableSamples.cards()))
        assertCardsReadable(10, 524)
    }

    @Test
    @Config(qualifiers = "sw466dp-w466dp-h678dp-xhdpi")
    fun theWideFold() {
        show(deal(TableSamples.cards()))
        assertCardsReadable(10, 678)
    }

    @Test
    @Config(qualifiers = "sw474dp-w474dp-h524dp-xhdpi")
    fun movedPinsThatCoverEachOtherAreSpread() {
        val cards =
            TableSamples.cards(count = 12, pinned = TableSamples.cards(count = 12).map { it.athlete.id }.toSet())
        val piled = cards.mapIndexed { i, card -> card.copy(spot = TableSpot(0.4f + i % 4 * 0.05f, 0.5f)) }
        show(deal(piled, notice = null))
        assertAllApart(piled.size)
    }

    @Test
    @Config(qualifiers = "sw750dp-w750dp-h832dp-xhdpi")
    fun pinsDraggedOnTheInnerScreenAreSpreadOnTheCover() {
        val ids = TableSamples.cards(count = 12).map { it.athlete.id }.toSet()
        var state by mutableStateOf(deal(TableSamples.cards(count = 12, pinned = ids), notice = null))
        var window by mutableStateOf(DpSize(750.dp, 832.dp))
        var saves = 0
        composeTestRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                FanDeckTheme(darkTheme = false) {
                    Box(Modifier.requiredSize(window)) {
                        TableContent(state, {}, {}, {}, {}, reduceMotion = true, onKeepSpot = { id, spot ->
                            saves++
                            state =
                                state.copy(
                                    cards = state.cards.map { if (it.athlete.key == id) it.copy(spot = spot) else it },
                                )
                        })
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        // Three cards of the first row, dropped side by side at the right edge.
        repeat(3) { i ->
            val from = bounds(i)
            composeTestRule.onNodeWithTag("table-card-$i").performTouchInput {
                val by = Offset((640 - 70 * i).dp.toPx() - from.left.toPx(), 400.dp.toPx() - from.top.toPx())
                swipe(center, center + by, 300L)
            }
            composeTestRule.waitForIdle()
        }
        val open = (0 until 3).map(::bounds)
        val spots = state.cards.map { it.spot }
        assertEquals(3, spots.count { it != null })
        val saved = saves

        window = DpSize(474.dp, 524.dp)
        composeTestRule.waitForIdle()

        assertAllApart(state.cards.size)
        assertEquals(spots, state.cards.map { it.spot })

        window = DpSize(750.dp, 832.dp)
        composeTestRule.waitForIdle()

        // Unfolded again, each lies where it was dropped.
        assertEquals(open, (0 until 3).map(::bounds))
        assertEquals(saved, saves)
    }

    @Test
    fun thePickerShowsAFullRowOfSports() {
        composeTestRule.setContent {
            FanDeckTheme(darkTheme = false) { SportPicker(Sports.ALL.toSet(), {}, {}) }
        }
        val button = composeTestRule.onNodeWithTag("sport-picker-start").getUnclippedBoundsInRoot()
        Sports.ALL.take(2).forEach {
            val tile = composeTestRule.onNodeWithTag("sport-tile-$it").getUnclippedBoundsInRoot()
            assertTrue("$it $tile $button", tile.top >= 0.dp && tile.bottom <= button.top)
        }
    }

    @Test
    fun pinsThatCoverNothingStayWhereTheyWereLeft() {
        val area = TableArea(474f, 472f, 4)
        val cards = TableSamples.cards(count = 2, pinned = TableSamples.cards(count = 2).map { it.athlete.id }.toSet())
        val apart = listOf(cards[0].copy(spot = TableSpot(0.2f, 0.4f)), cards[1].copy(spot = TableSpot(0.8f, 0.6f)))
        val boxes = TableGeometry.boxes(apart, 1L, area, emptyMap())

        assertNull(spreadCovered(apart, boxes, 70f, area))
    }

    private fun assertAllApart(count: Int) {
        val bounds = (0 until count).map(::bounds)
        bounds.forEachIndexed { i, first ->
            bounds.drop(i + 1).forEach { second -> assertTrue("$first $second", first.apart(second)) }
        }
    }

    private fun DpRect.apart(other: DpRect) =
        right <= other.left || other.right <= left || bottom <= other.top || other.bottom <= top

    private fun bounds(index: Int) = composeTestRule.onNodeWithTag("table-card-$index").getUnclippedBoundsInRoot()

    private fun assertCardsReadable(
        count: Int,
        height: Int,
    ) {
        repeat(count) {
            val card = bounds(it)
            assertTrue("$it $card", card.right - card.left >= 48.dp && card.bottom - card.top >= 64.dp)
            assertTrue("$it $card", card.top >= TableSpec.TOP_BAR.dp && card.bottom <= height.dp)
        }
        composeTestRule.onNodeWithTag("table-card-$count").assertDoesNotExist()
    }

    private fun show(state: TableUiState.Dealt) {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                FanDeckTheme(darkTheme = false) { TableContent(state, {}, {}, {}, {}, reduceMotion = true) }
            }
        }
        composeTestRule.waitForIdle()
    }
}
