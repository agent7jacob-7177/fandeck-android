package com.code7.fandeck.domain

import com.code7.fandeck.data.model.Award
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell

/**
 * A single stat line for a team spell in the year face.
 */
data class YearFaceSpell(
    val teamName: String,
    val startYear: Int,
    val endYear: Int?,
    val stats: Map<String, Int>,
)

/**
 * The year face model for a given athlete and year.
 */
data class YearFace(
    val clubSpell: YearFaceSpell?,
    val nationalSpell: YearFaceSpell?,
    val awards: List<Award>,
    val ageTurned: Int,
)

/**
 * Builds the year face model for an athlete in a given year.
 *
 * - [clubSpell] is the club spell containing the year; with several, the one with the most
 *   appearances (`P1350`, the `appearances` stat key of DATA_FORMAT.md), then the first listed.
 * - [nationalSpell] is the national spell containing the year.
 * - [awards] are awards dated that year.
 * - [ageTurned] is the age the athlete turned that year.
 * - Stats keys come from [sport]'s [SportConfig.teamStatKeys] and are empty for sports without stats,
 *   or for a sport the config does not list (a live athlete of sport `other`): such a year still
 *   shows the teams the athlete played for that year.
 */
fun yearFace(
    athlete: com.code7.fandeck.data.model.Athlete,
    sport: SportConfig?,
    year: Int,
): YearFace {
    val statKeys = sport?.teamStatKeys.orEmpty().mapTo(mutableSetOf()) { it.key }
    val clubSpell =
        athlete.teams
            .filter { it.kind == TeamKind.CLUB && containsYear(it, year) }
            // maxBy keeps the first of equal spells, so the order of the data breaks ties.
            .maxByOrNull { it.stats[APPEARANCES] ?: 0 }
            ?.let { buildSpell(it, statKeys) }
    val nationalSpell =
        athlete.teams
            .lastOrNull { it.kind == TeamKind.NATIONAL && containsYear(it, year) }
            ?.let { buildSpell(it, statKeys) }
    val awards = awardsForYear(athlete.awards, year)
    val ageTurned = calculateAgeTurned(athlete.birthDate, year)

    return YearFace(clubSpell, nationalSpell, awards, ageTurned)
}

/** The stat key for appearances (`P1350`) in DATA_FORMAT.md; the same for every sport that has stats. */
private const val APPEARANCES = "appearances"

private fun buildSpell(
    spell: TeamSpell,
    statKeys: Set<String>,
): YearFaceSpell =
    YearFaceSpell(
        teamName = spell.teamName,
        startYear = spell.start?.year ?: 0,
        endYear = spell.end?.year,
        stats = spell.stats.filterKeys { it in statKeys },
    )

private fun awardsForYear(
    awards: List<Award>,
    year: Int,
): List<Award> =
    awards.filter { award ->
        award.year != null && award.year.year == year
    }

private fun calculateAgeTurned(
    birthDate: PartialDate?,
    year: Int,
): Int {
    if (birthDate == null) return 0
    return year - birthDate.year
}

private fun containsYear(
    spell: TeamSpell,
    year: Int,
): Boolean {
    val start = spell.start?.year ?: return false
    val end = spell.end?.year
    return if (end != null) {
        year in start..end
    } else {
        year >= start
    }
}
