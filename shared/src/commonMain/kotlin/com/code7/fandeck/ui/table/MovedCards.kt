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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.zIndex
import com.code7.fandeck.data.user.TableSpot
import com.code7.fandeck.ui.feedback.FeedbackEvent
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The cards moved by hand since the deal (task 421): where each one was dragged to (its top left
 * corner in the table area, in dp) and the order they were last picked up in, so the one dragged
 * last lies on top. The next deal starts with none; a pinned card then lies where it was last
 * dropped, from its saved [TableSpot] (task 555). TalkBack is not offered a move: dragging
 * changes where a card lies, never what the table does, and the cards keep their deal order in
 * the list.
 */
@Stable
internal class MovedCards {
    private val spots = mutableStateMapOf<String, Dropped>()
    private val raised = mutableStateListOf<String>()

    /** The size of the window the table is on now, noted with each drop. */
    var window: Size = Size.Zero

    /**
     * Where card [id] lies: where it was dragged to in this deal, else where it was [saved] (a
     * pinned card's last drop), else its [box] from the deal; kept inside the table.
     */
    fun shown(
        id: String,
        box: CardBox,
        cardWidth: Float,
        area: TableArea,
        saved: TableSpot? = null,
    ): CardBox {
        val (x, y) =
            spots[id]?.at?.let { TableGeometry.keepInside(it.x, it.y, box.rotation, cardWidth, area) }
                ?: saved?.let { TableGeometry.fromSpot(it, box.rotation, cardWidth, area) }
                ?: return box
        return box.copy(x = x, y = y)
    }

    /** Whether card [id] was dragged in this deal. */
    fun isMoved(id: String): Boolean = id in spots

    /** Whether card [id] was last dragged on a table of [area]'s size, not before a fold or a rotation. */
    fun isMovedOn(
        id: String,
        area: TableArea,
    ): Boolean = spots[id]?.table == Size(area.width, area.height)

    /** Whether card [id] was last dragged on the window of this size, not before a fold or a rotation. */
    fun isMovedHere(id: String): Boolean = spots[id]?.window == window

    /** Puts card [id] on top of every other card. */
    fun raise(id: String) {
        raised.remove(id)
        raised += id
    }

    /** Moves card [id] to ([x], [y]), which the caller has kept inside the table [area]. */
    fun move(
        id: String,
        x: Float,
        y: Float,
        area: TableArea,
    ) {
        spots[id] = Dropped(Offset(x, y), Size(area.width, area.height), window)
    }

    /**
     * The card's stacking order: 0 for one never dragged, then higher the later it was picked up.
     * Steps of two leave room for the hold ring's +1 (zIndex modifiers add up).
     */
    fun z(id: String): Float = (raised.indexOf(id) + 1) * Z_STEP

    companion object {
        private const val Z_STEP = 2f

        /**
         * Saved as `[id, x, y, table width, table height, window width, window height]` per moved
         * card, in the order they were raised.
         */
        val Saver =
            listSaver<MovedCards, Any>(
                save = { moved ->
                    val order = moved.raised + moved.spots.keys.filter { it !in moved.raised }
                    order.flatMap { id ->
                        moved.spots.getValue(id).let { (at, table, window) ->
                            listOf(id, at.x, at.y, table.width, table.height, window.width, window.height)
                        }
                    }
                },
                restore = { saved ->
                    MovedCards().apply {
                        saved.chunked(SAVED_FIELDS).forEach { fields ->
                            // State an older version saved had no table size; such a card is left out.
                            val id = fields.first() as? String
                            val numbers = fields.filterIsInstance<Float>()
                            if (id != null && numbers.size == SAVED_FIELDS - 1) {
                                val (at, table, window) = numbers.chunked(2)
                                spots[id] =
                                    Dropped(
                                        Offset(at.first(), at.last()),
                                        Size(table.first(), table.last()),
                                        Size(window.first(), window.last()),
                                    )
                                raise(id)
                            }
                        }
                    }
                },
            )
        private const val SAVED_FIELDS = 7
    }

    /** Where a card was let go, and the size of the table and window it was dragged on. */
    private data class Dropped(
        val at: Offset,
        val table: Size,
        val window: Size,
    )
}

/** The moved cards of deal [number]: kept across recomposition, search and rotation, forgotten at the next deal. */
@Composable
internal fun rememberMovedCards(number: Int): MovedCards =
    rememberSaveable(number, saver = MovedCards.Saver) { MovedCards() }

/**
 * Where a card dealt to [box] is dragged from and to: the deal's box, the card size, the table, a
 * saved spot. With [refit], a drag from before the table changed its size no longer counts: it was
 * measured on the other table, and would pile cards up at this one's edge (task 2882).
 */
internal data class DragFrame(
    val box: CardBox,
    val cardWidth: Float,
    val area: TableArea,
    val saved: TableSpot? = null,
    val refit: Boolean = false,
) {
    /** Where card [id] lies now: moved in this deal, else at [saved], else in [box]. */
    fun shown(
        id: String,
        moved: MovedCards,
    ): CardBox {
        // Without the old drag, the card lies at its saved spot or in its box.
        val drags = if (!refit || moved.isMovedOn(id, area)) moved else MovedCards()
        return drags.shown(id, box, cardWidth, area, saved)
    }
}

/**
 * Lets card [id] be dragged anywhere on the table from where [frame] puts it. Picking it up puts
 * it on top; it stays inside the table's edges, and where it is let go is passed to [onDrop]
 * (task 555). A drag starts only past the touch slop, so a tap still picks the card up and a
 * still hold still pins it: put this before the card's clickable.
 */
@Composable
internal fun Modifier.dragAround(
    id: String,
    frame: DragFrame,
    moved: MovedCards,
    onDrop: (TableSpot) -> Unit = {},
): Modifier {
    val current by rememberUpdatedState(frame)
    val drop by rememberUpdatedState(onDrop)
    val feedback by rememberUpdatedState(LocalCardFeedback.current)
    return zIndex(moved.z(id)).pointerInput(id, moved) {
        fun moveBy(amount: Offset) {
            val frame = current
            val (width, table) = frame.cardWidth to frame.area
            // Read from the moved spots, not the last composition, so no step of a fast drag is lost.
            val from = frame.shown(id, moved)
            val (x, y) =
                TableGeometry.keepInside(
                    from.x + amount.x / density,
                    from.y + amount.y / density,
                    from.rotation,
                    width,
                    table,
                )
            moved.move(id, x, y, table)
        }
        awaitEachGesture {
            // The card's clickable sees the press first, so the down may be consumed already.
            val down = awaitFirstDown(requireUnconsumed = false)
            val pickedUp = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
            if (pickedUp != null) {
                feedback.play(FeedbackEvent.PICK_UP)
                moved.raise(id)
                // The card follows the finger from where it went down, the touch slop included.
                moveBy(pickedUp.position - down.position)
                drag(pickedUp.id) { change ->
                    moveBy(change.positionChange())
                    change.consume()
                }
                feedback.play(FeedbackEvent.PUT_DOWN)
                val left = current.shown(id, moved)
                drop(TableGeometry.toSpot(left.x, left.y, current.cardWidth, current.area))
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
    val angle = (rotation.toDouble() * Angles.RADIANS_PER_DEGREE)
    val c = abs(cos(angle))
    val s = abs(sin(angle))
    return (width / 2 * c + height / 2 * s).toFloat() to (height / 2 * c + width / 2 * s).toFloat()
}

internal object Angles {
    /** Degrees to radians, the factor `Math.toRadians` multiplies by. */
    const val RADIANS_PER_DEGREE = PI / 180.0
}
