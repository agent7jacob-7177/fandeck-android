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
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.ui.theme.FanDeckTheme
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/** Task 2943: pins dragged on a foldable's inner screen hide no card on its tall cover. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "sw851dp-w851dp-h882dp-xhdpi")
class TableFoldPinsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val inner = DpSize(851.dp, 882.dp)
    private val cover = DpSize(443.dp, 994.dp)
    private val count = 24
    private val pins = 4

    // A full inner screen: more cards than the samples have, so some come twice under another id.
    private val samples: List<TableCardUi> =
        TableSamples.cards(
            count = 16,
            pinned = TableSamples.cards(count = pins).ids(),
        )
    private val cards: List<TableCardUi> =
        samples +
            samples.takeLast(count - samples.size).map { card ->
                card.copy(athlete = card.athlete.copy(id = "${card.athlete.id}-2"))
            }

    private var state by mutableStateOf(TableUiState.Dealt(number = 1, seed = 7L, cards = cards, notice = null))
    private var window by mutableStateOf(inner)
    private var roomContext: CoroutineContext = EmptyCoroutineContext
    private val restoration = StateRestorationTester(composeTestRule)

    @Test
    fun noCardIsHiddenOnTheCoverAndUnfoldingPutsEverythingBack() {
        dragPins()
        val open = all()
        val spots = state.cards.map { it.spot }

        fold(cover)

        assertAllShow()
        assertEquals(spots, state.cards.map { it.spot })

        fold(inner)

        assertEquals(open, all())
    }

    @Test
    fun noCardIsHiddenOnTheCoverAfterTheActivityIsRecreated() {
        dragPins()
        val open = all()
        val spots = state.cards.map { it.spot }

        window = cover
        restoration.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()

        assertAllShow()
        assertEquals(spots, state.cards.map { it.spot })

        window = inner
        restoration.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()

        assertEquals(open, all())
    }

    /** In the app the search for free spots runs off the composition (task 2979): the cards follow. */
    @Test
    fun aSearchInTheBackgroundStillMovesTheCards() {
        roomContext = Dispatchers.Default
        dragPins()
        val open = all()

        fold(cover)

        composeTestRule.waitUntil(TIMEOUT) { runCatching { assertAllShow() }.isSuccess }

        fold(inner)

        composeTestRule.waitUntil(TIMEOUT) { all() == open }
    }

    @Test
    fun aCardBuriedByHandOnThisWindowStaysBuried() {
        dragPins()
        // The first pin, dropped squarely on a dealt card.
        drag(0, bounds(10))
        val buried = all()

        restoration.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()

        assertEquals(buried, all())
    }

    /** Four pins dragged over the lower cards, about where the walk script drops them. */
    private fun dragPins() {
        restoration.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalRoomContext provides roomContext,
            ) {
                FanDeckTheme(darkTheme = false) {
                    Box(Modifier.requiredSize(window)) {
                        TableContent(state, {}, {}, {}, {}, reduceMotion = true, onKeepSpot = { id, spot ->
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
        listOf(8 to 72, 36 to 46, 63 to 74, 91 to 47).forEachIndexed { i, (x, y) ->
            val from = bounds(i)
            val to = DpRect(inner.width * (x / 100f), inner.height * (y / 100f), 0.dp, 0.dp)
            drag(i, to.copy(right = to.left + (from.right - from.left), bottom = to.top + (from.bottom - from.top)))
        }
    }

    /** Drags card [index] so that its middle lands on the middle of [onto]. */
    private fun drag(
        index: Int,
        onto: DpRect,
    ) {
        val from = bounds(index)
        composeTestRule.onNodeWithTag("table-card-$index").performTouchInput {
            val by =
                Offset(
                    ((onto.left + onto.right) / 2 - (from.left + from.right) / 2).toPx(),
                    ((onto.top + onto.bottom) / 2 - (from.top + from.bottom) / 2).toPx(),
                )
            swipe(center, center + by, 300L)
        }
        composeTestRule.waitForIdle()
    }

    private fun fold(to: DpSize) {
        window = to
        composeTestRule.waitForIdle()
    }

    private fun List<TableCardUi>.ids(): Set<String> = map { it.athlete.id }.toSet()

    private fun all() = (0 until count).map(::bounds)

    private fun bounds(index: Int) = composeTestRule.onNodeWithTag("table-card-$index").getUnclippedBoundsInRoot()

    /**
     * A quarter of every card shows. Cards dragged lie on top, in the order they were dragged; the
     * others lie in the list's order.
     */
    private fun assertAllShow() {
        val bounds = all()
        val drawn = (pins until count) + (0 until pins)
        drawn.forEachIndexed { at, index ->
            val card = bounds[index]
            val above = drawn.drop(at + 1).map { bounds[it] }
            var free = 0
            for (across in 0 until 20) {
                for (down in 0 until 20) {
                    val x = card.left + (card.right - card.left) * ((across + 0.5f) / 20)
                    val y = card.top + (card.bottom - card.top) * ((down + 0.5f) / 20)
                    if (above.none { x in it.left..it.right && y in it.top..it.bottom }) free++
                }
            }
            assertTrue("card $index shows ${free / 4}%: $card", free >= 100)
        }
        assertTrue(bounds.all { it.left >= 0.dp && it.top >= 0.dp && it.right <= window.width })
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}
