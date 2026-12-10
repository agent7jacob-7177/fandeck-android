package com.code7.fandeck.domain

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.StatKey
import com.code7.fandeck.data.model.TeamKind

fun cardStats(
    athlete: Athlete,
    sport: SportConfig?,
): List<Pair<StatKey, Int>> {
    val cardStatKeys = sport?.cardStatKeys ?: return emptyList()
    return sport?.let { s ->
        if (cardStatKeys.isEmpty()) {
            emptyList()
        } else {
            buildStats(s, athlete, cardStatKeys)
        }
    } ?: emptyList()
}

private fun buildStats(
    sport: SportConfig,
    athlete: Athlete,
    cardStatKeys: List<String>,
): List<Pair<StatKey, Int>> {
    val statKeyMap = sport.teamStatKeys.associateBy { it.key }
    val clubSpells = athlete.teams.filter { it.kind == TeamKind.CLUB }
    return cardStatKeys
        .mapNotNull { key ->
            val statKey = statKeyMap[key] ?: StatKey(key, key)
            val hasValue = clubSpells.any { it.stats.containsKey(key) }
            if (hasValue) {
                val sum = clubSpells.sumOf { it.stats[key] ?: 0 }
                statKey to sum
            } else {
                null
            }
        }.toList()
}
