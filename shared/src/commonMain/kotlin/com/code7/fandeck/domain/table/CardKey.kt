package com.code7.fandeck.domain.table

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.data.user.Pin

/**
 * What names one card on the table, in the deal and in lists: the sport and the QID. One person can
 * be a card in two sports with the same QID, so the id alone is not enough.
 *
 * Soccer's key is its bare QID, as it always was (saved seen lists, links and notifications keep
 * working); another sport's is `<sport>/<qid>`.
 */
object CardKey {
    const val SEPARATOR = '/'

    fun of(
        sport: String,
        id: String,
    ): String = if (sport == Sports.SOCCER) id else "$sport$SEPARATOR$id"

    /** The QID in [key]. */
    fun idOf(key: String): String = key.substringAfter(SEPARATOR)

    /** The sport in [key]; soccer for a bare QID. */
    fun sportOf(key: String): String = if (SEPARATOR in key) key.substringBefore(SEPARATOR) else Sports.SOCCER
}

/** This card's [CardKey]. */
val Athlete.key: String get() = CardKey.of(sport, id)

/** The [CardKey] of the card this pin holds. */
val Pin.key: String get() = CardKey.of(sport, athleteId)
