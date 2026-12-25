package com.code7.fandeck.domain.table

/** A card's rectangle on the table, in dp. Tilt and jitter are left out. */
data class PlaceRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    companion object {
        /** The most of a place pins may hide while it still counts as free (task 2515). */
        const val MAX_HIDDEN = 0.25f
    }
}
