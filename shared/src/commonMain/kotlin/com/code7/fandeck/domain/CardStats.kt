package com.code7.fandeck.domain

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.StatKey
import com.code7.fandeck.data.model.TeamKind

fun cardStats(
    athlete: Athlete,
    sport: SportConfig?,
): List<CareerStat> {
    val cardStatKeys = sport?.cardStatKeys?.takeIf { it.isNotEmpty() } ?: return emptyList()
    val statKeyMap = sport.teamStatKeys.associateBy { it.key }
    val club = athlete.teams.filter { it.kind == TeamKind.CLUB && isSeniorTeam(it.teamName) }
    val country = athlete.teams.filter { it.kind == TeamKind.NATIONAL }
    return cardStatKeys.mapNotNull { key ->
        val clubSum = sumOrNull(club, key)
        val countrySum = sumOrNull(country, key)
        if (clubSum == null && countrySum == null) {
            null
        } else {
            CareerStat(statKeyMap[key] ?: StatKey(key, key), (clubSum ?: 0) + (countrySum ?: 0), clubSum, countrySum)
        }
    }
}

private fun sumOrNull(
    spells: List<com.code7.fandeck.data.model.TeamSpell>,
    key: String,
): Int? = if (spells.any { it.stats.containsKey(key) }) spells.sumOf { it.stats[key] ?: 0 } else null
