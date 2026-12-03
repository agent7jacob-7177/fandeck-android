package com.code7.fandeck.domain

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.data.user.Interest

/** A scored interest for one athlete. */
data class InterestScore(
    val kind: com.code7.fandeck.data.user.InterestKind,
    val key: String,
    val weight: Double,
)

/**
 * Score an athlete by summing weights for each matching interest dimension.
 *
 * For each interest row, checks whether the athlete has a matching sport, team name,
 * country, or position. If it matches, the interest weight is added to the score
 * for that kind.
 *
 * Senior (club or national) spells are used for team matching.
 */
fun score(
    athlete: Athlete,
    weights: List<Interest>,
): List<InterestScore> {
    val scores = mutableListOf<InterestScore>()

    val seniorTeams = athlete.teams.filter { it.kind == TeamKind.CLUB || it.kind == TeamKind.NATIONAL }

    for (w in weights) {
        val matches =
            when (w.kind) {
                com.code7.fandeck.data.user.InterestKind.SPORT -> {
                    athlete.sport == w.key
                }

                com.code7.fandeck.data.user.InterestKind.TEAM -> {
                    seniorTeams.any { it.teamName == w.key }
                }

                com.code7.fandeck.data.user.InterestKind.COUNTRY -> {
                    athlete.countries.contains(w.key)
                }

                com.code7.fandeck.data.user.InterestKind.POSITION -> {
                    athlete.positions.contains(w.key)
                }

                else -> {
                    false
                }
            }

        if (matches) {
            scores += InterestScore(w.kind, w.key, w.weight)
        }
    }

    return scores.sortedBy { it.key }
}
