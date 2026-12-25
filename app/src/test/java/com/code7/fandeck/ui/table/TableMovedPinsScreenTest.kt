package com.code7.fandeck.ui.table

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpRect
import com.code7.fandeck.data.user.TableSpot
import com.code7.fandeck.domain.table.evenSlots
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

/** Task 2518: where the cards of a deal with moved pins are drawn. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "sw411dp-w411dp-h891dp")
class TableMovedPinsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val window = TableWindow(411f, 891f)
    private var state by mutableStateOf<TableUiState.Dealt?>(null)
    private var shown by mutableStateOf(true)
    private val keptSlots = mutableListOf<Pair<String, Int>>()
    private var tilts = emptyMap<String, Float>()
    private val keptSpots = mutableListOf<Pair<String, TableSpot>>()

    private fun show(dealt: TableUiState.Dealt) {
        state = dealt
        compose.setContent {
            FanDeckTheme(darkTheme = true) {
                if (shown) {
                    TableContent(
                        state = checkNotNull(state),
                        onSearch = {},
                        onDealAgain = {},
                        onCardClick = {},
                        onDismissNotice = {},
                        reduceMotion = true,
                        onKeepSlot = { id, slot -> keptSlots += id to slot },
                        onKeepSpot = { id, spot -> keptSpots += id to spot },
                        onPinTilts = { tilts = it },
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun bounds(index: Int): DpRect = compose.onNodeWithTag("table-card-$index").getUnclippedBoundsInRoot()

    private fun width(index: Int) = bounds(index).let { (it.right - it.left).value }

    private fun update(change: (List<TableCardUi>) -> List<TableCardUi>) {
        state = checkNotNull(state).let { it.copy(cards = change(it.cards)) }
        compose.waitForIdle()
    }

    private fun withPile() = MovedPinsSamples.deal(20, window, MovedPinsSamples.pile(6))

    @Test
    fun `the tilts the pins rest at are reported for the next deal`() {
        show(withPile())
        val pinned = checkNotNull(state).cards.filter { it.pinned }.map { it.athlete.key }

        assertEquals(pinned.toSet(), tilts.keys)
    }

    @Test
    fun `the places set the card size, not the number of cards`() {
        val plain = List(20) { TableCardUi(MovedPinsSamples.athlete(it + 1), false, false, null, null) }
        show(TableUiState.Dealt(number = 1, seed = 7L, cards = plain, notice = null))
        val usual = width(0)

        state = withPile().copy(number = 2)
        compose.waitForIdle()

        assertEquals(25, checkNotNull(state).cards.size)
        assertEquals(usual, width(0), 0.5f)
        assertEquals(usual, width(24), 0.5f)
    }

    @Test
    fun `an unpinned moved card stays where it lies, also after the table was left`() {
        show(withPile())
        val before = bounds(0)

        update { cards -> cards.mapIndexed { i, c -> if (i == 0) c.copy(pinned = false, spot = null) else c } }
        assertEquals(before, bounds(0))

        shown = false
        compose.waitForIdle()
        shown = true
        compose.waitForIdle()
        assertEquals(before, bounds(0))
    }

    @Test
    fun `a moved card pinned again where it lies saves its spot, not a slot`() {
        val dealt = MovedPinsSamples.deal(20, window, listOf(TableSpot(0.4f, 0.6f)))
        val spot = checkNotNull(dealt.cards[0].offGrid)
        show(dealt.copy(cards = dealt.cards.mapIndexed { i, c -> if (i == 0) c.copy(spot = null) else c }))

        val (id, kept) = keptSpots.single()
        assertEquals(dealt.cards[0].athlete.key, id)
        assertEquals(spot.x, kept.x, 0.02f)
        assertEquals(spot.y, kept.y, 0.02f)
        assertTrue(keptSlots.none { it.first == id })
    }

    @Test
    fun `a pin dealt into another place saves the slot of that place`() {
        val dealt = withPile()
        val index = dealt.cards.lastIndex
        val place = checkNotNull(dealt.cards[index].place)
        // Its old slot was lost to another screen size.
        val cards = dealt.cards.mapIndexed { i, c -> if (i == index) c.copy(pinned = true, slot = 99) else c }
        show(dealt.copy(cards = cards))

        val (column, row) = evenSlots(20, 4)[place]
        assertEquals(listOf(dealt.cards[index].athlete.key to row * 4 + column), keptSlots)
    }

    @Test
    fun `a slot that falls on a dealt place after a rotation does not stack the two cards`() {
        val dealt = withPile()
        val taken = checkNotNull(dealt.cards[6].place)
        val (column, row) = evenSlots(20, 4)[taken]
        val pinned = TableCardUi(MovedPinsSamples.athlete(90), false, pinned = true, null, slot = row * 4 + column)
        show(dealt.copy(cards = dealt.cards + pinned, dealtCount = dealt.cards.size + 1))

        val other = bounds(6)
        val kept = bounds(dealt.cards.size)
        // Jitter alone never puts two cards of different cells this close.
        assertTrue(abs((other.left - kept.left).value) > 40 || abs((other.top - kept.top).value) > 40)
    }
}
