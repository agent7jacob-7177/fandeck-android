package com.code7.fandeck.ui.table

import com.code7.fandeck.data.user.TableSpot
import com.code7.fandeck.domain.table.key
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
import org.junit.Test
import kotlin.random.Random

/**
 * Task 2783: random things done to the table through the real ViewModel and geometry, with the
 * cards laid out after every step as `DealtCards` in TableScreen.kt does. A failure names the
 * seed, which replays it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TableRandomActionsTest {
    private val content by lazy { TableHarness.content() }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `every card is laid out on the table whatever is done to it`() {
        (0 until SEQUENCES).forEach { seed ->
            val done = mutableListOf<String>()
            try {
                Sequence(seed, done).run()
            } catch (failure: Throwable) {
                throw AssertionError("seed $seed after $done: $failure", failure)
            }
        }
    }

    private inner class Sequence(
        seed: Int,
        private val done: MutableList<String>,
    ) {
        private val random = Random(seed)
        private var size = SIZES.random(random)
        private val screen: Screen
        private val table: TableHarness

        init {
            val baseline = TableViewModel.cardCount(minOf(size.first, size.second).toInt())
            val count = TableGeometry.capacity(size.first, size.second, baseline)
            val pins = FakeUserDao()
            val seeding = TableHarness(content, count, TableWindow(size.first, size.second), pins = pins)
            runBlocking {
                TableHarness.pool.shuffled(random).take(random.nextInt(MAX_PINS + 1)).forEach {
                    seeding.user.pin(it, notify = false)
                    if (random.nextInt(4) > 0) seeding.user.setSpot(it.id, spot())
                }
            }
            seeding.close()
            table = TableHarness(content, count, TableWindow(size.first, size.second), seed.toLong(), pins)
            screen = Screen(table)
        }

        fun run() {
            try {
                screen.check(size)
                repeat(STEPS) {
                    step()
                    screen.check(size)
                }
            } finally {
                table.close()
            }
        }

        private fun spot() = TableSpot(random.nextFloat(), random.nextFloat())

        private fun step() {
            val cards = table.dealt().cards
            val pinned = cards.filter { it.pinned }
            val action = random.nextInt(ACTIONS)
            done += "$action"
            runBlocking {
                when (action) {
                    0 -> {
                        table.viewModel.dealAgain()
                    }

                    1 -> {
                        if (pinned.size < MAX_PINS) table.user.pin(cards.random(random).athlete, notify = false)
                    }

                    2 -> {
                        pinned.randomOrNull(random)?.let { table.user.unpin(it.athlete.id) }
                    }

                    3 -> {
                        pinned.randomOrNull(random)?.let { table.viewModel.keepSpot(it.athlete.key, spot()) }
                    }

                    4 -> {
                        table.viewModel.putDown(cards.random(random).athlete)
                    }

                    5, 6 -> {
                        val onTable = cards.mapTo(mutableSetOf()) { it.athlete.key }
                        TableHarness.pool
                            .filter { it.key !in onTable }
                            .randomOrNull(random)
                            ?.let { table.viewModel.putDown(it) }
                    }

                    else -> {
                        size = if (random.nextBoolean()) size.second to size.first else SIZES.random(random)
                        done += "${size.first}x${size.second}"
                    }
                }
            }
        }
    }

    /** What `DealtCards` remembers between compositions, and what it tells the ViewModel. */
    private class Screen(
        private val table: TableHarness,
    ) {
        private val resting = mutableMapOf<String, CardBox>()
        private var dealKey: Any? = null
        private var deal = emptyList<CardBox>()
        private var landedKey: Any? = null
        private var landed = emptyList<CardBox>()

        fun check(size: Pair<Float, Float>) {
            val (width, height) = size
            val state = table.dealt()
            val bottom = if (state.notice == null) TableSpec.DECK_STRIP else NOTE_BOTTOM
            val gridCount = state.places ?: state.dealtCount
            val columns = TableGeometry.columns(width, height, gridCount, 1f, bottom)
            val area = TableArea(width, height, columns, bottom)
            val baseline = TableViewModel.cardCount(minOf(width, height).toInt())
            table.viewModel.columns = columns
            table.viewModel.cardCount = TableGeometry.capacity(width, height, baseline)
            table.viewModel.tableWindow = TableWindow(width, height, bottom)
            val dealtCards = state.cards.take(state.dealtCount)
            val total =
                state.places?.let { maxOf(it, state.cards.count { c -> c.offGrid == null }) } ?: state.cards.size
            val newDealKey = listOf(state.number, area, TableGeometry.rows(total, area))
            if (newDealKey != dealKey) {
                val pinnedIds = dealtCards.filter { it.pinned }.mapTo(mutableSetOf()) { it.athlete.key }
                val kept = resting.filterKeys { it in pinnedIds }
                deal = TableGeometry.boxes(dealtCards, state.seed, area, kept, total, state.places)
                resting.clear()
                dealKey = newDealKey
                landedKey = null
            }
            val extras = state.cards.drop(state.dealtCount)
            val newLandedKey = extras.map { it.athlete.key }
            if (newLandedKey != landedKey) {
                val covers =
                    state.cards
                        .mapNotNull { card -> card.offGrid?.let { card.spot ?: it } }
                        .map { TableGeometry.spotRect(it, total, area) }
                landed = TableGeometry.landingBoxes(deal, extras, state.seed, area, total, covers, state.givenUp)
                landedKey = newLandedKey
            }
            val boxes = deal + landed
            assertEquals("one box per card", state.cards.size, boxes.size)
            val cardWidth = TableGeometry.cardWidth(total, area)
            state.cards.zip(boxes).forEach { (card, box) ->
                if (card.pinned) resting[card.athlete.key] = box
                val saved = card.spot.takeIf { card.pinned }
                val shown = MovedCards().shown(card.athlete.key, box, cardWidth, area, saved)
                onTable(shown, cardWidth, area)
            }
            table.viewModel.pinTilts = resting.mapValues { it.value.rotation }
        }

        private fun onTable(
            box: CardBox,
            cardWidth: Float,
            area: TableArea,
        ) {
            assertTrue("finite $box", listOf(box.x, box.y, box.rotation, cardWidth).all { it.isFinite() })
            val cardHeight = cardWidth * TableSpec.CARD_ASPECT
            val x = box.x + cardWidth / 2
            val y = box.y + cardHeight / 2
            // Its centre on the table: a tilted card may reach a little over an edge.
            assertTrue("$box off $area", x in 0f..area.width && y in 0f..area.height)
        }
    }

    private companion object {
        const val SEQUENCES = 2_000
        const val STEPS = 15
        const val MAX_PINS = 14
        const val ACTIONS = 8

        /** The band a deal's note takes, about. */
        const val NOTE_BOTTOM = 140f
        val SIZES =
            listOf(360f to 592f, 411f to 819f, 820f to 1106f, 1106f to 746f, 1366f to 952f)
    }
}
