package com.code7.fandeck.domain.table

/** The share of [place], 0 to 1, that lies under any of [covers]: their union, so overlaps count once. */
fun hiddenShare(
    place: PlaceRect,
    covers: List<PlaceRect>,
): Float {
    val cut =
        covers.mapNotNull {
            val left = maxOf(it.left, place.left)
            val top = maxOf(it.top, place.top)
            val width = minOf(it.right, place.right) - left
            val height = minOf(it.bottom, place.bottom) - top
            if (width > 0f && height > 0f) PlaceRect(left, top, width, height) else null
        }
    // The covers' edges cut the place into a grid of cells, each either wholly covered or not at all.
    val columns =
        cut
            .flatMap { listOf(it.left, it.right) }
            .distinct()
            .sorted()
            .zipWithNext()
    val rows =
        cut
            .flatMap { listOf(it.top, it.bottom) }
            .distinct()
            .sorted()
            .zipWithNext()
    var area = 0f
    for ((left, right) in columns) {
        for ((top, bottom) in rows) {
            val x = (left + right) / 2
            val y = (top + bottom) / 2
            if (cut.any { it.contains(x, y) }) {
                area += (right - left) * (bottom - top)
            }
        }
    }
    return area / (place.width * place.height)
}

/**
 * Which of the [candidates] (indices into [places]) new cards are dealt into, in grid order: every
 * one that [covers] hide at most [PlaceRect.MAX_HIDDEN] of. Never fewer than [atLeast]: when too few are free,
 * the least hidden ones make up the number. Never more than [atMost].
 */
fun freePlaces(
    places: List<PlaceRect>,
    covers: List<PlaceRect>,
    atLeast: Int,
    atMost: Int = places.size,
    candidates: List<Int> = places.indices.toList(),
): List<Int> {
    val hidden = candidates.associateWith { hiddenShare(places[it], covers) }
    val free = hidden.values.count { it <= PlaceRect.MAX_HIDDEN }
    return candidates
        .sortedBy { hidden.getValue(it) }
        .take(maxOf(free, atLeast).coerceAtMost(atMost).coerceAtLeast(0))
        .sorted()
}
