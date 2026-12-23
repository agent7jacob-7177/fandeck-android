package com.code7.fandeck.domain

import com.code7.fandeck.data.model.TeamKind

/**
 * The semantic type of a career-rail row, driving the dot/star glyph and CSS class.
 */
enum class RailRowType {
    CLUB,
    NATIONAL,
    YOUTH,
    AWARD,
    LEFT,

    /** A year whose only entries are career events (task 427): the events are the row's text. */
    EVENT,

    /** The year of death, when nothing else happened that year (the UI writes "Died"). */
    DEATH,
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
    /** The text of every event that year, whatever its kind, in date order (task 427). */
    val events: List<String> = emptyList(),
    /**
     * The name of every award that year, one per line, for a sport that lists its honours
     * (tennis: titles by year). Empty for soccer, which shows an award count.
     */
    val awards: List<String> = emptyList(),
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
 * The birth is not a rail row (task 427): the card face already says where and when the athlete
 * was born, and the rail is the career.
 *
 * Every event's text is kept in [RailRow.events], whatever the event's kind, so no event is
 * dropped and no row is drawn without text.
 *
 * Label priority (in order):
 * 1. First senior team joined (NATIONAL, then CLUB) with +n for additional joins and loan flag
 * 2. Youth team name if only youth teams joined that year
 * 3. Award name when exactly one award exists that year
 * 4. Empty label with awardCount when several awards exist that year (the UI formats it)
 * 5. The team left, as a LEFT row (the UI adds "Left")
 * 6. An EVENT row with an empty label when the year has only events (the UI shows [RailRow.events])
 * 7. A DEATH row (the UI writes "Died")
 *
 * With [listAwards] (a sport without per-team numbers) each row also keeps the name of every
 * award of its year in [RailRow.awards], so the rail names them instead of counting them.
 */
fun railRows(
    entries: List<TimelineEntry>,
    listAwards: Boolean = false,
): List<RailRow> {
    val byYear = entries.filter { it.kind != TimelineKind.BIRTH }.groupBy { it.date.year }
    val years = byYear.keys.sortedDescending()

    return years.map { year ->
        val yearEntries = byYear.getValue(year)
        val awards = yearEntries.filter { it.kind == TimelineKind.AWARD }
        val events = yearEntries.filter { it.kind == TimelineKind.EVENT }.mapNotNull { it.subject }
        val died = yearEntries.any { it.kind == TimelineKind.DEATH }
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
                    events = events,
                    died = died,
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
            events = events,
            awards = if (listAwards) awards.mapNotNull { it.subject } else emptyList(),
        )
    }
}

private data class RowInput(
    val events: List<String>,
    val died: Boolean,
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
            input.nationalJoined.isNotEmpty() -> buildNationalRow(input)
            input.clubJoined.isNotEmpty() -> buildClubRow(input)
            input.youthJoined.isNotEmpty() -> buildYouthRow(input)
            input.awards.isNotEmpty() -> buildAwardRow(input)
            input.left.isNotEmpty() -> buildLeftRow(input)
            input.events.isNotEmpty() -> RowLabelResult("", RailRowType.EVENT, false)
            input.died -> RowLabelResult("", RailRowType.DEATH, false)
            else -> RowLabelResult("", RailRowType.CLUB, false)
        }
    return result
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
