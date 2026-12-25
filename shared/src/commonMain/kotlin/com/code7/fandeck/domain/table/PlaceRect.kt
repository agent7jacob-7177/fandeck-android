package com.code7.fandeck.domain.table

/** A card's rectangle on the table, in dp. Tilt and jitter are left out. */
data class PlaceRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height

    /** Whether the point ([x], [y]) lies inside. */
    fun contains(
        x: Float,
        y: Float,
    ): Boolean = x > left && x < right && y > top && y < bottom

    companion object {
        /** The most of a place that pinned cards may hide while it still counts as free (task 2517). */
        const val MAX_HIDDEN = 0.25f
    }
}
