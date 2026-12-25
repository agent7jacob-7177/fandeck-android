package com.code7.fandeck.domain.table

/** The share of [place], 0 to 1, that lies under any of [covers]: their union, so overlaps count once. */
fun hiddenShare(
    place: PlaceRect,
    covers: List<PlaceRect>,
): Float {
    val right = place.left + place.width
    val bottom = place.top + place.height
    val cut =
        covers.mapNotNull {
            val left = maxOf(it.left, place.left)
            val top = maxOf(it.top, place.top)
            val width = minOf(it.left + it.width, right) - left
            val height = minOf(it.top + it.height, bottom) - top
            if (width > 0f && height > 0f) PlaceRect(left, top, width, height) else null
        }
    // Sweep the columns between the covers' left and right edges, merging the covered spans of each.
    val edges = cut.flatMap { listOf(it.left, it.left + it.width) }.distinct().sorted()
    var area = 0f
    for ((from, to) in edges.zipWithNext()) {
        val middle = (from + to) / 2
        var reached = place.top
        var covered = 0f
        cut
            .filter { middle > it.left && middle < it.left + it.width }
            .sortedBy { it.top }
            .forEach {
                val end = it.top + it.height
                if (end > reached) {
                    covered += end - maxOf(reached, it.top)
                    reached = end
                }
            }
        area += covered * (to - from)
    }
    return area / (place.width * place.height)
}

/**
 * The indices, in grid order, of the [places] new cards are dealt into (task 2515): every place
 * [covers] hide at most [PlaceRect.MAX_HIDDEN] of. Never fewer than [atLeast]: when too few are free, the
 * least hidden ones make up the number. Never more than [atMost].
 */
fun freePlaces(
    places: List<PlaceRect>,
    covers: List<PlaceRect>,
    atLeast: Int,
    atMost: Int = places.size,
): List<Int> {
    val hidden = places.map { hiddenShare(it, covers) }
    val free = hidden.count { it <= PlaceRect.MAX_HIDDEN }
    val count = maxOf(free, atLeast).coerceAtMost(atMost).coerceIn(0, places.size)
    return places.indices
        .sortedBy { hidden[it] }
        .take(count)
        .sorted()
}
