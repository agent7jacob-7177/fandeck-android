package com.code7.fandeck.ui.table

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpRect
import com.code7.fandeck.data.user.TableSpot
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.ui.theme.FanDeckTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.max
import kotlin.math.min

/**
 * Task 3478, the R17 failure: four pins dragged into one corner, and the one under the top of the pile
 * is searched, opened and closed. It is on the table already, so it stays where it was left, hidden by
 * the pin over it. A screen reader is not given it there, which is why R17 must not search for a pin.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "sw402dp-w402dp-h874dp")
class TablePutDownCoveredPinTest {
    @get:Rule
    val compose = createComposeRule()

    private var state by mutableStateOf<TableUiState.Dealt?>(null)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun bounds(index: Int): DpRect = compose.onNodeWithTag("table-card-$index").getUnclippedBoundsInRoot()

    private fun covered(
        under: DpRect,
        over: DpRect,
    ): Float {
        val across = min(under.right.value, over.right.value) - max(under.left.value, over.left.value)
        val down = min(under.bottom.value, over.bottom.value) - max(under.top.value, over.top.value)
        val area = (under.right - under.left).value * (under.bottom - under.top).value
        return max(across, 0f) * max(down, 0f) / area
    }

    @Test
    fun `a searched pin under the pile lands where it lies, for any deal`() {
        compose.setContent {
            FanDeckTheme(darkTheme = true) {
                state?.let {
                    TableContent(
                        state = it,
                        onSearch = {},
                        onDealAgain = {},
                        onCardClick = {},
                        onDismissNotice = {},
                        reduceMotion = true,
                    )
                }
            }
        }
        repeat(SEEDS) { seed ->
            val pins = FakeUserDao()
            val setup = TableHarness(TableHarness.content(), LIMIT, WINDOW, pins = pins)
            runBlocking {
                TableHarness.pool.take(PINS).forEach {
                    setup.user.pin(it, notify = true)
                    setup.user.setSpot(it.id, CORNER)
                }
            }
            setup.close()
            val table = TableHarness(TableHarness.content(), LIMIT, WINDOW, seed.toLong(), pins)
            val before = table.dealt()
            // The pins are dealt first, in pack order: the searched one is next to the top.
            val searched = TableHarness.pool[PINS - 2]
            assertEquals(searched.key, before.cards[PINS - 2].athlete.key)

            table.viewModel.putDown(searched)
            state = table.dealt()
            compose.waitForIdle()

            val after = checkNotNull(state)
            assertEquals(before.cards.map { it.athlete.key }, after.cards.map { it.athlete.key })
            assertEquals(1, after.cards[PINS - 2].landings)
            assertEquals(CORNER, after.cards[PINS - 2].spot)
            val share = covered(bounds(PINS - 2), bounds(PINS - 1))
            assertTrue("seed $seed: $share covered", share > MOSTLY)
            table.close()
        }
    }

    private companion object {
        const val SEEDS = 20
        const val LIMIT = 16
        const val PINS = 4
        const val MOSTLY = 0.8f
        val CORNER = TableSpot(0.01f, 0.99f)
        val WINDOW = TableWindow(402f, 778f)
    }
}
