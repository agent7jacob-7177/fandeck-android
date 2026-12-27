package com.code7.fandeck.ui.table

import com.code7.fandeck.data.user.TableSpot
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Task 2979: pins dragged on a foldable's inner screen leave a quarter of every card in sight on
 * its cover, as drawn (tilt included), on every deal.
 */
class TableRoomDealsTest {
    private val count = 24
    private val pins = 4
    private val inner = table(851f, 882f)

    private val cards: List<TableCardUi> =
        TableSamples.cards(count = 16).let { samples ->
            samples +
                samples.takeLast(count - samples.size).map { card ->
                    card.copy(athlete = card.athlete.copy(id = "${card.athlete.id}-2"))
                }
        }

    @Test
    fun aQuarterOfEveryCardShowsOnTheCover() = everyDeal(table(443f, 994f))

    /** The cover less the bars: the table a phone really lays out. */
    @Test
    fun aQuarterOfEveryCardShowsOnTheCoverWithBars() = everyDeal(table(443f, 870f))

    private fun everyDeal(cover: TableArea) {
        var drawn = 1f
        var flat = 1f
        var worstSeed = 0
        var under = 0
        for (seed in 0 until DEALS) {
            val layout = fold(seed, cover)
            val shares = layout.indices.map { drawnShare(it, layout, cover) }
            val boxes = layout.indices.map { flatShare(it, layout, cover) }
            if (shares.min() < drawn) {
                drawn = shares.min()
                worstSeed = seed
            }
            flat = minOf(flat, boxes.min())
            if (minOf(shares.min(), boxes.min()) < QUARTER) under++
        }
        println(
            "cover ${cover.width}x${cover.height}: $DEALS deals, lowest share as drawn ${percent(drawn)} " +
                "(seed $worstSeed), as the dump counts it ${percent(flat)}, deals under a quarter: $under",
        )
        assertTrue("lowest share as drawn ${percent(drawn)} on seed $worstSeed", drawn >= QUARTER)
        assertTrue("lowest share as the dump counts it ${percent(flat)}", flat >= QUARTER)
    }

    private fun percent(share: Float) = "${(share * 1000).toInt() / 10f}%"

    /** The cards as the cover draws them, after four pins were dragged about the inner screen. */
    private fun fold(
        seed: Int,
        cover: TableArea,
    ): List<Lying> {
        val random = Random(seed)
        val pinned = (0 until count).shuffled(random).take(pins)
        val spots = pinned.associateWith { TableSpot(random.nextFloat(), random.nextFloat()) }
        // Every other deal is the walk's own drop points.
        val walk = listOf(TableSpot(.08f, .72f), TableSpot(.36f, .46f), TableSpot(.63f, .74f), TableSpot(.91f, .47f))
        val dealt =
            cards.mapIndexed { index, card ->
                val spot = spots[index]?.let { if (seed % 2 == 0) walk[pinned.indexOf(index)] else it }
                // The spot as a drop on the inner screen saves it: of a card wholly on the table.
                val saved =
                    spot?.let {
                        val width = TableGeometry.cardWidth(count, inner)
                        val (x, y) = TableGeometry.fromSpot(it, 0f, width, inner)
                        TableGeometry.toSpot(x, y, width, inner)
                    }
                card.copy(pinned = saved != null, spot = saved)
            }
        val width = TableGeometry.cardWidth(count, cover)
        val boxes = TableGeometry.boxes(dealt, seed.toLong(), cover, emptyMap())
        val lying =
            dealt.zip(boxes).mapIndexed { index, (card, box) ->
                val spot = card.spot
                if (spot == null) {
                    Lying(box, 0f, Claim.DEALT, here = false)
                } else {
                    val (x, y) = TableGeometry.fromSpot(spot, box.rotation, width, cover)
                    Lying(box.copy(x = x, y = y), (pinned.indexOf(index) + 1) * 2f, Claim.MOVED_PIN, here = false)
                }
            }
        val moves = makeRoom(lying, width, cover)
        return lying.mapIndexed { index, card -> card.copy(box = moves[index] ?: card.box) }
    }

    /** The cards drawn over card [index]: higher, or as high and later in the list. */
    private fun above(
        index: Int,
        layout: List<Lying>,
    ) = layout.filterIndexed { other, card ->
        card.z > layout[index].z || (card.z == layout[index].z && other > index)
    }

    /** The part of card [index], turned as drawn, that no card drawn over it, turned too, covers. */
    private fun drawnShare(
        index: Int,
        layout: List<Lying>,
        area: TableArea,
    ): Float {
        val width = TableGeometry.cardWidth(count, area)
        val height = width * TableSpec.CARD_ASPECT
        val box = layout[index].box
        val over = above(index, layout).map { it.box }
        return grid { across, down ->
            val (c, s) = turn(box)
            val dx = across * width - width / 2
            val dy = down * height - height / 2
            val x = box.x + width / 2 + dx * c - dy * s
            val y = box.y + height / 2 + dx * s + dy * c
            over.none { inside(x, y, it, width, height) }
        }
    }

    /** As the walk script counts it: the flat box, less the upright bounds of the turned cards over it. */
    private fun flatShare(
        index: Int,
        layout: List<Lying>,
        area: TableArea,
    ): Float {
        val width = TableGeometry.cardWidth(count, area)
        val height = width * TableSpec.CARD_ASPECT
        val box = layout[index].box
        val over = above(index, layout).map { it.box }
        return grid { across, down ->
            val x = box.x + across * width
            val y = box.y + down * height
            over.none {
                val (halfWidth, halfHeight) = turnedHalfSize(width, height, it.rotation)
                abs(x - it.x - width / 2) <= halfWidth && abs(y - it.y - height / 2) <= halfHeight
            }
        }
    }

    private fun inside(
        x: Float,
        y: Float,
        box: CardBox,
        width: Float,
        height: Float,
    ): Boolean {
        val (c, s) = turn(box)
        val dx = x - box.x - width / 2
        val dy = y - box.y - height / 2
        return abs(dx * c + dy * s) <= width / 2 && abs(dy * c - dx * s) <= height / 2
    }

    private fun turn(box: CardBox): Pair<Float, Float> {
        val angle = box.rotation * Angles.RADIANS_PER_DEGREE
        return cos(angle).toFloat() to sin(angle).toFloat()
    }

    private fun grid(free: (Float, Float) -> Boolean): Float {
        var shown = 0
        for (across in 0 until FINE) {
            for (down in 0 until FINE) {
                if (free((across + 0.5f) / FINE, (down + 0.5f) / FINE)) shown++
            }
        }
        return shown.toFloat() / (FINE * FINE)
    }

    private fun table(
        width: Float,
        height: Float,
    ) = TableArea(width, height, TableGeometry.columns(width, height, count))

    private companion object {
        const val DEALS = 400
        const val FINE = 40
        const val QUARTER = 0.25f
    }
}
