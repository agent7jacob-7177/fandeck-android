package com.code7.fandeck.ui.table

import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.TableSpot
import com.code7.fandeck.domain.table.key
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Task 2565: over many random tables, laid out as the screen draws them (tilt and jitter), no deal
 * buries a moved pin. The coverage is measured here on its own, on a finer grid than the rule's.
 */
class TablePinsInSightTest {
    private val sizes =
        listOf(
            360f to 592f to TableViewModel.PHONE_CARDS,
            411f to 819f to TableViewModel.PHONE_CARDS,
            800f to 1232f to TableViewModel.TABLET_CARDS,
            1366f to 952f to TableViewModel.TABLET_CARDS,
        )

    @Test
    fun `a first deal keeps every moved pin in sight, for at most two cards`() = check(keptTilt = false)

    @Test
    fun `so does a later one, where a pin keeps the tilt it had`() = check(keptTilt = true)

    private fun check(keptTilt: Boolean) {
        val buried = mutableListOf<String>()
        var worst = 0f
        var mostGivenUp = 0
        sizes.forEach { (size, baseline) ->
            val (width, height) = size
            val window = TableWindow(width, height)
            val limit = TableGeometry.capacity(width, height, baseline)
            listOf(1, 3, 6, 12).forEach { pins ->
                val random = Random(pins * 1000 + width.toInt())
                repeat(TABLES) { table ->
                    val spots = List(pins) { TableSpot(random.nextFloat(), random.nextFloat()) }
                    val seed = random.nextLong()
                    val kept = if (keptTilt) restingPins(limit, window, spots, random.nextLong()) else emptyMap()
                    val plan = placePlan(limit, window, pinsAt(spots), seed, kept.mapValues { it.value.rotation })
                    mostGivenUp = maxOf(mostGivenUp, plan.givenUp.size)
                    val area = window.area(limit)
                    val covered = mostCovered(limit, area, pinCards(spots) + newCards(plan.open), seed, kept)
                    worst = maxOf(worst, covered)
                    if (covered > HALF + TOLERANCE) buried += "${width.toInt()} x$pins #$table: $covered"
                }
            }
        }
        assertTrue("${buried.size} buried, worst $worst: ${buried.take(5)}", buried.isEmpty())
        assertTrue("$mostGivenUp cards given up", mostGivenUp <= 2)
    }

    private fun pinsAt(spots: List<TableSpot>) =
        spots.mapIndexed { i, spot ->
            Pin("Q$i", "Athlete $i", "soccer", 0L, false, null, slot = null, badge = null, spot = spot)
        }

    private fun pinCards(spots: List<TableSpot>) =
        spots.mapIndexed { i, spot ->
            TableCardUi(MovedPinsSamples.athlete(i), false, true, null, slot = null, spot = spot, offGrid = spot)
        }

    /** The boxes the pins rested in after an earlier deal, whose tilts they keep. */
    private fun restingPins(
        limit: Int,
        window: TableWindow,
        spots: List<TableSpot>,
        seed: Long,
    ): Map<String, CardBox> {
        val pins = pinCards(spots)
        val boxes = TableGeometry.boxes(pins, seed, window.area(limit), emptyMap(), limit, limit)
        return pins.map { it.athlete.key }.zip(boxes).toMap()
    }

    private fun newCards(open: List<Int>) =
        open.mapIndexed { i, place ->
            TableCardUi(MovedPinsSamples.athlete(100 + i), false, false, null, slot = null, place = place)
        }

    /** The largest share of a moved pin's showing part that new cards cover; buried piles are skipped. */
    private fun mostCovered(
        limit: Int,
        area: TableArea,
        cards: List<TableCardUi>,
        seed: Long,
        kept: Map<String, CardBox>,
    ): Float {
        val boxes = TableGeometry.boxes(cards, seed, area, kept, limit, limit)
        val width = TableGeometry.cardWidth(limit, area)
        val height = width * TableSpec.CARD_ASPECT
        val pins = cards.count { it.pinned }
        return (0 until pins).maxOf { index ->
            var showing = 0
            var covered = 0
            val box = boxes[index]
            val angle = box.rotation * Angles.RADIANS_PER_DEGREE
            for (column in 0 until ACROSS) {
                for (row in 0 until DOWN) {
                    val u = ((column + 0.5f) / ACROSS - 0.5f) * width
                    val v = ((row + 0.5f) / DOWN - 0.5f) * height
                    val x = (box.x + width / 2 + u * cos(angle) - v * sin(angle)).toFloat()
                    val y = (box.y + height / 2 + u * sin(angle) + v * cos(angle)).toFloat()
                    if ((index + 1 until pins).any { on(x, y, boxes[it], width) }) continue
                    showing++
                    if ((pins until boxes.size).any { on(x, y, boxes[it], width) }) covered++
                }
            }
            if (showing < ACROSS * DOWN / 4) 0f else covered.toFloat() / showing
        }
    }

    /** Whether ([x], [y]) lies on the card drawn at [box]. */
    private fun on(
        x: Float,
        y: Float,
        box: CardBox,
        width: Float,
    ): Boolean {
        val height = width * TableSpec.CARD_ASPECT
        val angle = box.rotation * Angles.RADIANS_PER_DEGREE
        val dx = x - (box.x + width / 2)
        val dy = y - (box.y + height / 2)
        return abs(dx * cos(angle) + dy * sin(angle)) <= width / 2 &&
            abs(dy * cos(angle) - dx * sin(angle)) <= height / 2
    }

    private companion object {
        const val TABLES = 150
        const val HALF = 0.5f

        // The rule samples a coarser grid than this test: they differ by up to 3 points.
        const val TOLERANCE = 0.03f
        const val ACROSS = 40
        const val DOWN = 56
    }
}
