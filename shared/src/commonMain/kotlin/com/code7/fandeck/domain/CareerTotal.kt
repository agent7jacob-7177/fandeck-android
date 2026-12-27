package com.code7.fandeck.domain

import com.code7.fandeck.data.model.AllCompetitions
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.StatKey
import com.code7.fandeck.data.model.TeamSpell

/**
 * One big number of the card and what it is made of (task 1832).
 *
 * [cups] is every club match outside the league: domestic cups, continental games, super cups. It is null
 * when only league and country numbers are known, and [total] then leaves cups out.
 */
data class CareerTotal(
    val key: StatKey,
    val total: Int,
    val league: Int?,
    val cups: Int?,
    val country: Int?,
)

private const val GOALS = "goals"
private const val APPEARANCES = "appearances"

/**
 * The card's totals, goals first: all competitions when the pack has them with their parts, otherwise
 * league and country ([cardStats]). One card never mixes the two.
 */
fun careerTotals(
    athlete: Athlete,
    sport: SportConfig?,
): List<CareerTotal> = careerTotals(athlete.teams, athlete.allCompetitions, sport)

/** [careerTotals] of spells and a block that are not on an [Athlete], as a pin's snapshot keeps them. */
fun careerTotals(
    teams: List<TeamSpell>,
    allCompetitions: AllCompetitions?,
    sport: SportConfig?,
): List<CareerTotal> {
    val keys = sport?.cardStatKeys.orEmpty()
    val labels = sport?.teamStatKeys.orEmpty().associateBy { it.key }
    val all =
        allCompetitions?.let { block ->
            keys.mapNotNull { key -> block.total(labels[key] ?: StatKey(key, key)) }.takeIf { it.size == keys.size }
        }
    val totals =
        all?.takeIf { it.isNotEmpty() }
            ?: cardStats(teams, sport).map { CareerTotal(it.key, it.career, it.club, null, it.country) }
    return totals.sortedBy { it.key.key != GOALS }
}

private fun AllCompetitions.total(key: StatKey): CareerTotal? =
    when (key.key) {
        GOALS -> total(key, goals, leagueGoals, countryGoals)
        APPEARANCES -> total(key, appearances, leagueAppearances, countryAppearances)
        else -> null
    }

private fun total(
    key: StatKey,
    total: Int?,
    league: Int?,
    country: Int?,
): CareerTotal? {
    if (total == null || league == null || country == null) return null
    val cups = total - league - country
    return if (cups < 0) null else CareerTotal(key, total, league, cups, country)
}
