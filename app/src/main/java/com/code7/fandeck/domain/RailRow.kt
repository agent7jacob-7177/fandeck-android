package com.code7.fandeck.domain

import com.code7.fandeck.data.model.TeamKind

/**
 * The semantic type of a career-rail row, driving the dot/star glyph and CSS class.
 */
enum class RailRowType {
    BIRTH,
    CLUB,
    NATIONAL,
    YOUTH,
    AWARD,
    LEFT,
}

/**
 * A single row in the career rail, representing one year.
 *
 * [type] is the explicit row kind, used by the rail to pick the correct glyph.
 * [label] is the raw team/award/birth text; the UI layer appends the +n count and
 * loan tag from string resources.
 */
data class RailRow(
    val year: Int,
    val label: String,
    val awardCount: Int = 0,
    val type: RailRowType = RailRowType.CLUB,
    val loan: Boolean = false,
    /** Other distinct teams joined in the same year, shown as "+n". */
    val extraTeams: Int = 0,
)

/**
 * Context for building a row label.
 */
data class RowContext(
    val loanTeams: Set<String>,
)

/**
 * Result of building a row label.
 */
data class RowLabelResult(
    val label: String,
    val type: RailRowType,
    val loan: Boolean,
)

/**
 * Builds one rail row per year from timeline entries, the most recent year first (task 417: the
 * rail reads from today back to the start of the career; the timeline itself stays oldest first).
 *
 * Label priority (in order):
 * 1. Birth place (from BIRTH kind)
 * 2. First senior team joined (CLUB or NATIONAL) with +n for additional joins and loan flag
 * 3. Youth team name if only youth teams joined that year
 * 4. Award name when exactly one award exists that year
 * 5. Empty label with awardCount when several awards exist that year (the UI formats it)
 * 6. The team left, as a LEFT row (the UI adds "Left")
 */
fun railRows(entries: List<TimelineEntry>): List<RailRow> {
    val byYear = entries.groupBy { it.date.year }
    val years = byYear.keys.sortedDescending()

    return years.map { year ->
        val yearEntries = byYear.getValue(year)
        val awards = yearEntries.filter { it.kind == TimelineKind.AWARD }
        val births = yearEntries.filter { it.kind == TimelineKind.BIRTH }
        val joined = yearEntries.filter { it.kind == TimelineKind.JOINED }
        val left = yearEntries.filter { it.kind == TimelineKind.LEFT }
        val youthJoined = joined.filter { it.teamKind == TeamKind.YOUTH }
        val clubJoined = joined.filter { it.teamKind == TeamKind.CLUB }
        val nationalJoined = joined.filter { it.teamKind == TeamKind.NATIONAL }

        // Count distinct teams joined this year (for +n): all teams including youth
        val distinctTeams = joined.mapNotNull { it.subject }.toSet()
        val extraCount = distinctTeams.size - 1 // beyond the first shown

        // Per-year loan teams: any team spell in this year with loan=true
        val loanTeams =
            yearEntries
                .filter { it.loan }
                .mapNotNull { it.subject }
                .toSet()

        val ctx = RowContext(loanTeams)

        val result =
            buildRowLabel(
                RowInput(
                    births = births,
                    clubJoined = clubJoined,
                    nationalJoined = nationalJoined,
                    youthJoined = youthJoined,
                    awards = awards,
                    left = left,
                    extraCount = extraCount,
                    ctx = ctx,
                ),
            )

        RailRow(
            year = year,
            label = result.label,
            awardCount = awards.size,
            type = result.type,
            loan = result.loan,
            extraTeams =
                if (result.type == RailRowType.CLUB ||
                    result.type == RailRowType.NATIONAL
                ) {
                    maxOf(extraCount, 0)
                } else {
                    0
                },
        )
    }
}

private data class RowInput(
    val births: List<TimelineEntry>,
    val clubJoined: List<TimelineEntry>,
    val nationalJoined: List<TimelineEntry>,
    val youthJoined: List<TimelineEntry>,
    val awards: List<TimelineEntry>,
    val left: List<TimelineEntry>,
    val extraCount: Int,
    val ctx: RowContext,
)

private fun buildRowLabel(input: RowInput): RowLabelResult {
    val result =
        when {
            input.births.isNotEmpty() -> buildBirthRow(input)
            input.nationalJoined.isNotEmpty() -> buildNationalRow(input)
            input.clubJoined.isNotEmpty() -> buildClubRow(input)
            input.youthJoined.isNotEmpty() -> buildYouthRow(input)
            input.awards.isNotEmpty() -> buildAwardRow(input)
            input.left.isNotEmpty() -> buildLeftRow(input)
            else -> RowLabelResult("", RailRowType.CLUB, false)
        }
    return result
}

private fun buildBirthRow(input: RowInput): RowLabelResult {
    val place = input.births.first().subject ?: ""
    return RowLabelResult(place, RailRowType.BIRTH, false)
}

private fun buildClubRow(input: RowInput): RowLabelResult {
    val first = input.clubJoined.first()
    val subject = first.subject ?: return RowLabelResult("", RailRowType.CLUB, false)
    val isLoan = subject in input.ctx.loanTeams || first.loan
    return RowLabelResult(subject, RailRowType.CLUB, isLoan)
}

private fun buildNationalRow(input: RowInput): RowLabelResult {
    val first = input.nationalJoined.first()
    val subject = first.subject ?: return RowLabelResult("", RailRowType.NATIONAL, false)
    val isLoan = subject in input.ctx.loanTeams || first.loan
    return RowLabelResult(subject, RailRowType.NATIONAL, isLoan)
}

private fun buildYouthRow(input: RowInput): RowLabelResult {
    val first = input.youthJoined.first()
    val subject = first.subject ?: return RowLabelResult("", RailRowType.YOUTH, false)
    return RowLabelResult(subject, RailRowType.YOUTH, first.loan)
}

private fun buildAwardRow(input: RowInput): RowLabelResult {
    // One award shows its name; for several the UI formats awardCount (label stays empty).
    val label =
        if (input.awards.size == 1) {
            input.awards
                .first()
                .subject
                .orEmpty()
        } else {
            ""
        }
    return RowLabelResult(label, RailRowType.AWARD, false)
}

private fun buildLeftRow(input: RowInput): RowLabelResult {
    val subject = input.left.first().subject ?: ""
    return RowLabelResult(subject, RailRowType.LEFT, false)
}
