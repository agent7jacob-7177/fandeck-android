package com.code7.fandeck.domain.table

import com.code7.fandeck.data.settings.DeckChoice

/**
 * The cards dealt so far in the current round of each deck (task 556), so the next deal shows the
 * rest first. One list per deck: the featured deck, an extra pack, and each team of a pack.
 */
interface SeenCards {
    suspend fun get(deck: DeckChoice): Set<String>

    suspend fun set(
        deck: DeckChoice,
        ids: Set<String>,
    )
}

/** [SeenCards] kept in memory only: for tests, and the default when nothing stores them. */
class InMemorySeenCards : SeenCards {
    private val byDeck = mutableMapOf<DeckChoice, Set<String>>()

    override suspend fun get(deck: DeckChoice): Set<String> = byDeck[deck].orEmpty()

    override suspend fun set(
        deck: DeckChoice,
        ids: Set<String>,
    ) {
        byDeck[deck] = ids
    }
}
