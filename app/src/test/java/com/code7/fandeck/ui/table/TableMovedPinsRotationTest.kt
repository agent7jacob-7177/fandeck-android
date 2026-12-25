package com.code7.fandeck.ui.table

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

/** Task 2518: a deal with moved pins, turned on its side. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "sw411dp-w891dp-h891dp")
class TableMovedPinsRotationTest {
    @get:Rule
    val compose = createComposeRule()

    private var size by mutableStateOf(DpSize(411.dp, 891.dp))
    private var reported: TableWindow? = null

    @Test
    fun `every card stays on the table, apart from the others, and the new size is reported`() {
        // Six cards in the pile and nineteen dealt, with one never moved kept in its slot.
        val dealt = MovedPinsSamples.deal(20, TableWindow(411f, 891f), MovedPinsSamples.pile(6))
        val held = TableCardUi(MovedPinsSamples.athlete(90), false, pinned = true, null, slot = 13)
        val cards = dealt.cards.dropLast(1) + held
        compose.setContent {
            FanDeckTheme(darkTheme = true) {
                Box(Modifier.wrapContentSize(Alignment.TopStart).requiredSize(size)) {
                    TableContent(
                        state = dealt.copy(cards = cards, dealtCount = cards.size),
                        onSearch = {},
                        onDealAgain = {},
                        onCardClick = {},
                        onDismissNotice = {},
                        reduceMotion = true,
                        onTableWindow = { reported = it },
                    )
                }
            }
        }
        compose.waitForIdle()

        size = DpSize(891.dp, 411.dp)
        compose.waitForIdle()

        assertTrue(reported?.width == 891f && reported?.height == 411f)
        val boxes = cards.indices.map { compose.onNodeWithTag("table-card-$it").getUnclippedBoundsInRoot() }
        boxes.forEach {
            assertTrue("$it", it.left.value >= 0f && it.right.value <= 891f)
            assertTrue("$it", it.top.value >= 0f && it.bottom.value <= 411f)
        }
        // No two dealt or kept cards share a place.
        val placed = boxes.drop(6)
        placed.forEachIndexed { i, a ->
            placed.drop(i + 1).forEach { b ->
                assertTrue("$a $b", abs((a.left - b.left).value) > 20 || abs((a.top - b.top).value) > 20)
            }
        }
    }
}
