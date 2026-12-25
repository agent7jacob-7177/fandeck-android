package com.code7.fandeck.ui.table

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Photo
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.TableSpot

/** Pins moved about the table and the deals they lead to (tasks 2517, 2518). */
object MovedPinsSamples {
    private const val SEED = 7L

    fun athlete(n: Int) =
        Athlete(
            id = "Q$n",
            name = "Athlete $n",
            sport = "soccer",
            reviewed = true,
            positions = listOf(if (n % 2 == 0) "forward" else "defender"),
            countries = listOf("Norway"),
            photo = Photo(url = "test://photo", pageUrl = "test://page", credit = "Test", licence = "CC0"),
        )

    /** A tight pile in the bottom left corner. */
    fun pile(n: Int) = List(n) { TableSpot(0.10f + 0.012f * it, 0.90f - 0.007f * it) }

    /** A fan down the right edge. */
    fun fan(n: Int) = List(n) { TableSpot(0.858f - 0.047f * it / (n - 1), 0.151f + 0.17f * it / (n - 1)) }

    /** Four pins left between grid places, where each of several new cards would cover a part. */
    fun scattered() =
        listOf(TableSpot(0.27f, 0.27f), TableSpot(0.73f, 0.37f), TableSpot(0.50f, 0.57f), TableSpot(0.27f, 0.74f))

    /** The table a deal of [limit] places shows on [window], with athletes 1, 2, ... pinned at [spots]. */
    internal fun deal(
        limit: Int,
        window: TableWindow,
        spots: List<TableSpot>,
    ): TableUiState.Dealt {
        val pins =
            spots.mapIndexed { i, spot ->
                Pin("Q${i + 1}", "Athlete ${i + 1}", "soccer", 0L, false, null, slot = null, badge = null, spot = spot)
            }
        val plan = placePlan(limit, window, pins, SEED)
        val moved =
            spots.mapIndexed { i, spot ->
                TableCardUi(athlete(i + 1), false, pinned = true, null, slot = null, spot = spot, offGrid = spot)
            }
        val new =
            plan.open.mapIndexed { i, place ->
                TableCardUi(athlete(spots.size + i + 1), false, pinned = false, null, slot = null, place = place)
            }
        return TableUiState.Dealt(
            number = 1,
            seed = SEED,
            cards = moved + new,
            notice = null,
            places = limit,
            givenUp = plan.givenUp,
        )
    }
}
