package com.code7.fandeck.domain

import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell

/**
 * A single row in the career rail, representing one year.
 */
data class RailRow(
    val year: Int,
    val label: String,
    val awardCount: Int = 0,
    val teamKind: TeamKind? = null,
    val loan: Boolean = false,
)

/**
 * Context for building a label.
 */
data class LabelContext(
    val joinCounts: Map<String, Int>,
    val loanTeams: Set<String>,
)

/**
 * Builds one rail row per year from timeline entries.
 *
 * Label priority (in order):
 * 1. Birth place (from BIRTH kind)
 * 2. First senior team joined (CLUB or NATIONAL) with +n for additional joins and loan flag
 * 3. Award name when exactly one award exists that year
 * 4. "n awards" when multiple awards exist that year
 * 5. "Left X" when leaving a team
 */
fun railRows(entries: List<TimelineEntry>): List<RailRow> {
    val byYear = entries.groupBy { it.date.year }
    val years = byYear.keys.sorted()

    // Pre-compute join counts across ALL years for each subject
    val allJoined = entries.filter { it.kind == TimelineKind.JOINED }
    val joinCounts: Map<String, Int> =
        allJoined
            .mapNotNull { it.subject }
            .groupBy { it }
            .mapValues { it.value.size }

    // Pre-compute loan flags: any spell for a team is a loan
    val loanTeams =
        allJoined
            .filter { it.loan }
            .mapNotNull { it.subject }
            .toSet()

    val ctx = LabelContext(joinCounts, loanTeams)

    return years.map { year ->
        val yearEntries = byYear.getValue(year)
        val awards = yearEntries.filter { it.kind == TimelineKind.AWARD }
        val births = yearEntries.filter { it.kind == TimelineKind.BIRTH }
        val joined = yearEntries.filter { it.kind == TimelineKind.JOINED }
        val left = yearEntries.filter { it.kind == TimelineKind.LEFT }

        val label = buildLabel(births, joined, awards, left, ctx)

        RailRow(
            year = year,
            label = label,
            awardCount = awards.size,
            teamKind = joined.firstNotNullOfOrNull { it.teamKind },
            loan = joined.any { it.loan } || joined.any { it.subject in loanTeams },
        )
    }
}

private fun buildLabel(
    births: List<TimelineEntry>,
    joined: List<TimelineEntry>,
    awards: List<TimelineEntry>,
    left: List<TimelineEntry>,
    ctx: LabelContext,
): String {
    val label =
        birthsLabel(births)
            ?: seniorTeamLabel(joined, ctx)
            ?: awardLabel(awards)
            ?: leftLabel(left)
    return label ?: ""
}

private fun birthsLabel(births: List<TimelineEntry>): String? {
    if (births.isEmpty()) return null
    val place = births.first().subject ?: "Born"
    return "Born · $place"
}

private fun seniorTeamLabel(
    joined: List<TimelineEntry>,
    ctx: LabelContext,
): String? {
    val seniorJoined =
        joined
            .filter { it.teamKind in listOf(TeamKind.CLUB, TeamKind.NATIONAL) }
    return if (seniorJoined.isEmpty()) {
        null
    } else {
        val first = seniorJoined.first()
        val subject = first.subject ?: return null
        val totalCount = ctx.joinCounts[subject] ?: 0
        val extra = if (totalCount > 1) " +${totalCount - 1}" else ""
        // Check if any joined entry for the same subject across all years is a loan
        val loanTag = if (subject in ctx.loanTeams) " (loan)" else ""
        "$subject$extra$loanTag"
    }
}

private fun awardLabel(awards: List<TimelineEntry>): String? {
    if (awards.isEmpty()) return null
    return if (awards.size == 1) {
        awards.first().subject!!
    } else {
        "${awards.size} awards"
    }
}

private fun leftLabel(left: List<TimelineEntry>): String? {
    if (left.isEmpty()) return null
    return "Left ${left.first().subject!!}"
}
