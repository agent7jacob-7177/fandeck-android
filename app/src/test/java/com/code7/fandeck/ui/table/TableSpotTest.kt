package com.code7.fandeck.ui.table

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.code7.fandeck.data.user.TableSpot
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Task 555: a card dropped by hand keeps its spot, saved normalised to the table. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class TableSpotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val dropped = mutableListOf<Pair<String, TableSpot>>()

    private var cards by mutableStateOf(emptyList<TableCardUi>())

    private fun show(shown: List<TableCardUi>) {
        cards = shown
        composeTestRule.setContent {
            FanDeckTheme(darkTheme = true) {
                TableContent(
                    state = TableUiState.Dealt(number = 1, seed = 5L, cards = cards, notice = null),
                    onSearch = {},
                    onDealAgain = {},
                    onCardClick = {},
                    onDismissNotice = {},
                    reduceMotion = true,
                    onKeepSpot = { id, spot -> dropped += id to spot },
                )
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun card(name: String) = composeTestRule.onNode(hasContentDescription(name, substring = true))

    private fun centre(name: String): Offset {
        val bounds = card(name).getUnclippedBoundsInRoot()
        return Offset(((bounds.left + bounds.right) / 2).value, ((bounds.top + bounds.bottom) / 2).value)
    }

    @Test
    fun `a pinned card lies where it was last dropped, after a restart or a new deal`() {
        val samples = TableSamples.cards(pinned = setOf("Q5"))
        val pinned = samples.first { it.pinned }
        show(samples.map { if (it.pinned) it.copy(spot = TableSpot(0.5f, 0.5f), slot = 0) else it })

        val root = composeTestRule.onRoot().getUnclippedBoundsInRoot()
        val at = centre(pinned.athlete.name)
        assertEquals(root.right.value / 2, at.x, 1f)
        assertEquals(root.bottom.value / 2, at.y, 1f)
    }

    @Test
    fun `a moved card that is unpinned stays where it lies until the next deal`() {
        val samples = TableSamples.cards(pinned = setOf("Q5"))
        show(samples.map { if (it.pinned) it.copy(spot = TableSpot(0.5f, 0.5f), slot = 0) else it })
        val name = samples.first { it.pinned }.athlete.name
        val lay = centre(name)
        cards = samples.map { it.copy(pinned = false) }
        composeTestRule.waitForIdle()
        assertEquals(lay, centre(name))
    }

    @Test
    fun `an unpinned card ignores a spot`() {
        val samples = TableSamples.cards()
        show(samples)
        val first = samples.first().athlete.name
        val dealtAt = centre(first)
        cards = samples.map { if (it.athlete.name == first) it.copy(spot = TableSpot(0.9f, 0.9f)) else it }
        composeTestRule.waitForIdle()
        assertEquals(dealtAt, centre(first))
    }

    @Test
    fun `letting go of a card reports where it lies, as fractions of the table`() {
        val samples = TableSamples.cards()
        show(samples)
        val name = samples.first().athlete.name
        card(name).performTouchInput { swipe(center, center + Offset(120f, 200f), 300L) }
        composeTestRule.waitForIdle()

        val (id, spot) = dropped.single()
        assertEquals(samples.first().athlete.id, id)
        val root = composeTestRule.onRoot().getUnclippedBoundsInRoot()
        val at = centre(name)
        assertEquals(at.x / root.right.value, spot.x, 0.01f)
        assertEquals(at.y / root.bottom.value, spot.y, 0.01f)
        assertTrue(spot.x in 0f..1f && spot.y in 0f..1f)
    }
}
