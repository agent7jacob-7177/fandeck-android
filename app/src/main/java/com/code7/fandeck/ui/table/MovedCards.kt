package com.code7.fandeck.ui.table

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The cards moved by hand since the deal (task 421): where each one was dragged to (its top left
 * corner in the table area, in dp) and the order they were last picked up in, so the one dragged
 * last lies on top. The next deal starts with none (decision, agent07: dragged spots last until
 * the next deal). TalkBack is not offered a move: dragging changes where a card lies, never what
 * the table does, and the cards keep their deal order in the list.
 */
@Stable
internal class MovedCards {
    private val spots = mutableStateMapOf<String, Offset>()
    private val raised = mutableStateListOf<String>()

    /** Where card [id] lies: where it was dragged to, else its [box] from the deal, kept inside the table. */
    fun shown(
        id: String,
        box: CardBox,
        cardWidth: Float,
        area: TableArea,
    ): CardBox {
        val spot = spots[id] ?: return box
        val (x, y) = TableGeometry.keepInside(spot.x, spot.y, box.rotation, cardWidth, area)
        return box.copy(x = x, y = y)
    }

    /** Puts card [id] on top of every other card. */
    fun raise(id: String) {
        raised.remove(id)
        raised += id
    }

    /** Moves card [id] to ([x], [y]), which the caller has kept inside the table. */
    fun move(
        id: String,
        x: Float,
        y: Float,
    ) {
        spots[id] = Offset(x, y)
    }

    /**
     * The card's stacking order: 0 for one never dragged, then higher the later it was picked up.
     * Steps of two leave room for the hold ring's +1 (zIndex modifiers add up).
     */
    fun z(id: String): Float = (raised.indexOf(id) + 1) * Z_STEP

    companion object {
        private const val Z_STEP = 2f

        /** Saved as `[id, x, y]` per moved card, in the order they were raised. */
        val Saver =
            listSaver<MovedCards, Any>(
                save = { moved ->
                    val order = moved.raised + moved.spots.keys.filter { it !in moved.raised }
                    order.flatMap { id -> moved.spots.getValue(id).let { listOf(id, it.x, it.y) } }
                },
                restore = { saved ->
                    MovedCards().apply {
                        saved.chunked(SAVED_FIELDS).forEach { (id, x, y) ->
                            move(id as String, x as Float, y as Float)
                            raise(id)
                        }
                    }
                },
            )
        private const val SAVED_FIELDS = 3
    }
}

/** The moved cards of deal [number]: kept across recomposition, search and rotation, forgotten at the next deal. */
@Composable
internal fun rememberMovedCards(number: Int): MovedCards =
    rememberSaveable(number, saver = MovedCards.Saver) { MovedCards() }

/**
 * Lets card [id], dealt to [box], be dragged anywhere on the table. Picking it up puts it on top;
 * it stays inside the table's edges. A drag starts only past the touch slop, so a tap still picks
 * the card up and a still hold still pins it: put this before the card's clickable.
 */
@Composable
internal fun Modifier.dragAround(
    id: String,
    box: CardBox,
    cardWidth: Float,
    area: TableArea,
    moved: MovedCards,
): Modifier {
    val current by rememberUpdatedState(Triple(box, cardWidth, area))
    return zIndex(moved.z(id)).pointerInput(id, moved) {
        fun moveBy(amount: Offset) {
            val (dealtBox, width, table) = current
            // Read from the moved spots, not the last composition, so no step of a fast drag is lost.
            val from = moved.shown(id, dealtBox, width, table)
            val (x, y) =
                TableGeometry.keepInside(
                    from.x + amount.x / density,
                    from.y + amount.y / density,
                    from.rotation,
                    width,
                    table,
                )
            moved.move(id, x, y)
        }
        awaitEachGesture {
            // The card's clickable sees the press first, so the down may be consumed already.
            val down = awaitFirstDown(requireUnconsumed = false)
            val pickedUp = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
            if (pickedUp != null) {
                moved.raise(id)
                // The card follows the finger from where it went down, the touch slop included.
                moveBy(pickedUp.position - down.position)
                drag(pickedUp.id) { change ->
                    moveBy(change.positionChange())
                    change.consume()
                }
            }
        }
    }
}

/** Half the width and half the height of a [width] by [height] card turned by [rotation] degrees. */
internal fun turnedHalfSize(
    width: Float,
    height: Float,
    rotation: Float,
): Pair<Float, Float> {
    val angle = Math.toRadians(rotation.toDouble())
    val c = abs(cos(angle))
    val s = abs(sin(angle))
    return (width / 2 * c + height / 2 * s).toFloat() to (height / 2 * c + width / 2 * s).toFloat()
}
