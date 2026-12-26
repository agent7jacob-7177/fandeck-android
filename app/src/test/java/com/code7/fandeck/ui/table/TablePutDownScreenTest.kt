package com.code7.fandeck.ui.table

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.width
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

/** Task 2783: a searched card put down on a full table with moved pins, as TestFlight 1.1.1 crashed. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "sw411dp-w411dp-h891dp")
class TablePutDownScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var table: TableHarness

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val pins = FakeUserDao()
        // Six pins moved onto a pile before the first deal.
        val seeded = TableHarness(TableHarness.content(), LIMIT, WINDOW, pins = pins)
        runBlocking {
            MovedPinsSamples.pile(PINS).forEachIndexed { i, spot ->
                seeded.user.pin(TableHarness.pool[i], notify = false)
                seeded.user.setSpot(TableHarness.pool[i].id, spot)
            }
        }
        seeded.close()
        table = TableHarness(TableHarness.content(), LIMIT, WINDOW, pins = pins)
    }

    @After
    fun tearDown() {
        table.close()
        Dispatchers.resetMain()
    }

    private fun show() {
        compose.setContent {
            val state by table.viewModel.state.collectAsState()
            FanDeckTheme(darkTheme = true) {
                TableContent(
                    state = state,
                    onSearch = {},
                    onDealAgain = {},
                    onCardClick = {},
                    onDismissNotice = {},
                    reduceMotion = true,
                    onKeepSlot = table.viewModel::keepSlot,
                    onKeepSpot = table.viewModel::keepSpot,
                )
            }
        }
        compose.waitForIdle()
    }

    private fun bounds(index: Int): DpRect = compose.onNodeWithTag("table-card-$index").getUnclippedBoundsInRoot()

    @Test
    fun `cards put down on a full table with moved pins lie on it, as big as the others`() {
        show()
        val first = table.dealt()
        assertEquals(LIMIT, first.places)
        assertTrue(first.cards.size > LIMIT)
        val onTable = first.cards.mapTo(mutableSetOf()) { it.athlete.key }
        val searched = TableHarness.pool.filter { it.key !in onTable }.take(2)

        searched.forEach {
            table.viewModel.putDown(it)
            compose.waitForIdle()
        }

        val cards = table.dealt().cards
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        searched.forEach { athlete ->
            val index = cards.indexOfFirst { it.athlete.key == athlete.key }
            val landed = bounds(index)
            assertEquals(bounds(cards.lastIndex - searched.size).width.value, landed.width.value, TILT_SLACK)
            assertTrue("$landed", landed.left >= root.left && landed.right <= root.right)
            assertTrue("$landed", landed.top >= root.top && landed.bottom <= root.bottom)
        }
    }

    private companion object {
        const val LIMIT = 16
        const val PINS = 6
        const val TILT_SLACK = 0.5f
        val WINDOW = TableWindow(411f, 891f)
    }
}
