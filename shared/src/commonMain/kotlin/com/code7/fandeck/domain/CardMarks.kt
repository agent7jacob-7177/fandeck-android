package com.code7.fandeck.domain

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.user.RecordedChange

/** What the open card names about one change: a number with its new value, a team or an award. */
sealed interface ChangeNote {
    /** A number that changed: "54 hundreds", how much it [rise]s and, off the card, [where] (club or competition). */
    data class Number(
        val value: String,
        val label: String,
        val rise: String?,
        val where: String? = null,
    ) : ChangeNote

    data class Team(
        val name: String,
    ) : ChangeNote

    data class Award(
        val name: String,
    ) : ChangeNote
}

/** A total of a soccer card that a change of a team's numbers touches. */
data class MarkedTotal(
    val key: String,
    val rise: String?,
)

/**
 * What the open card marks for the changes recorded with its pin (CARD_FEEL section 3): the numbers
 * and totals, the timeline rows ([rowYears], latest first) and [notes], which name every change,
 * also one that has no place on the card. [offCard] are the notes the card itself does not show: a number
 * it has no place for, or whose pack still has the old value (alerts read live data, a pack card does not).
 */
data class CardMarks(
    val numbers: List<MarkedNumber> = emptyList(),
    val totals: List<MarkedTotal> = emptyList(),
    val rowYears: List<Int> = emptyList(),
    val notes: List<ChangeNote> = emptyList(),
    val offCard: List<ChangeNote> = emptyList(),
) {
    val isEmpty: Boolean get() = notes.isEmpty()

    fun hero(index: Int): MarkedNumber? = numbers.firstOrNull { it.place == NumberPlace.HERO && it.index == index }

    fun tile(index: Int): MarkedNumber? = numbers.firstOrNull { it.place == NumberPlace.TILE && it.index == index }

    fun total(key: String): MarkedTotal? = totals.firstOrNull { it.key == key }

    fun row(year: Int): Boolean = year in rowYears

    companion object {
        val None = CardMarks()
    }
}

/**
 * The marks for [changes] on [athlete]'s card. A number finds its place by scope and key (a sport with
 * card profiles, through [markedSportNumbers]) or by key (a soccer total, through [careerTotals]); a team or
 * an award finds the row of the rail ([rows], built by [railRows] from [entries]) that shows it. A number is
 * marked only when [athlete] already has the new value, so an old number never gets a "+1".
 */
fun cardMarks(
    athlete: Athlete,
    sport: SportConfig?,
    entries: List<TimelineEntry>,
    rows: List<RailRow>,
    changes: List<RecordedChange>,
): CardMarks {
    if (changes.isEmpty()) return CardMarks.None
    val profiled = !sport?.cardProfiles.isNullOrEmpty()
    val career = changes.numbers(RecordedChange.KIND_CAREER) { it.scope }
    val stats = changes.numbers(RecordedChange.KIND_STAT) { it.team.orEmpty() }
    val sums = changes.numbers(RecordedChange.KIND_TOTAL) { "" }
    val shownCareer = career.filter { athlete.hasCareerNumber(it) }
    val shownStats = stats.filter { athlete.hasTeamNumber(it) }
    val numbers = if (profiled) markedSportNumbers(athlete, sport, shownCareer) else emptyList()
    val totals = if (profiled) emptyList() else markedTotals(careerTotals(athlete, sport), shownStats, sums)
    val notes = mutableListOf<ChangeNote>()
    numbers.mapTo(notes) { ChangeNote.Number(it.value, it.label, it.rise) }
    totals.mapTo(notes) { ChangeNote.Number(it.value, it.label, it.rise) }
    val placed = numbers.flatMap { it.changes }.toSet() + totals.flatMap { it.changes }.toSet()
    val offCard = mutableListOf<ChangeNote>()
    (career + stats + sums).filter { it !in placed }.mapTo(offCard) { it.unplaced() }
    notes += offCard
    val years = rows.map { it.year }.toSet()
    val rowYears = mutableSetOf<Int>()
    for (change in changes) {
        val note = change.note() ?: continue
        notes += note
        val year = rowYear(change, entries)?.takeIf { it in years }
        if (year != null) rowYears += year else offCard += note
    }
    return CardMarks(numbers, totals.map { MarkedTotal(it.key, it.rise) }, rowYears.sortedDescending(), notes, offCard)
}

/** The changes of numbers of [kind]; [scope] says where one is, and one without is left out. */
private fun List<RecordedChange>.numbers(
    kind: String,
    scope: (RecordedChange) -> String?,
): List<NumberChange> =
    filter { it.kind == kind }.mapNotNull { change ->
        val where = scope(change)
        val key = change.key
        val new = change.new
        if (where != null && key != null && new != null) NumberChange(where, key, change.old, new) else null
    }

private fun Athlete.hasCareerNumber(change: NumberChange) =
    careerStats.any { it.scope == change.scope && it.stats[change.key] == change.new }

private fun Athlete.hasTeamNumber(change: NumberChange) =
    teams.any { it.teamName == change.scope && it.stats[change.key]?.toString() == change.new }

private class TotalHit(
    val key: String,
    val label: String,
    val value: String,
    val rise: String?,
    val changes: List<NumberChange>,
)

/**
 * The totals of a soccer card that team stat [stats] touch, by key, and those a change of the total
 * itself ([sums]) names with the value the card shows.
 */
private fun markedTotals(
    totals: List<CareerTotal>,
    stats: List<NumberChange>,
    sums: List<NumberChange>,
): List<TotalHit> =
    totals.mapNotNull { total ->
        val own = sums.filter { it.key == total.key.key && it.new == total.total.toString() }
        val hits = own.ifEmpty { stats.filter { it.key == total.key.key } }
        hits.takeIf { it.isNotEmpty() }?.let {
            TotalHit(
                total.key.key,
                total.key.label,
                sportNumberText(total.key.key, total.total.toString()),
                riseOf(it),
                it,
            )
        }
    }

/** The year of the timeline entry that a team or an award [change] is about. */
private fun rowYear(
    change: RecordedChange,
    entries: List<TimelineEntry>,
): Int? =
    entries
        .filter {
            if (change.kind == RecordedChange.KIND_TEAM) {
                it.kind == TimelineKind.JOINED && it.subject == change.team
            } else {
                it.kind == TimelineKind.AWARD &&
                    it.subject == change.name &&
                    (change.year == null || it.date.year == change.year)
            }
        }.maxOfOrNull { it.date.year }

/** The note of a team or an award; null for a number. */
private fun RecordedChange.note(): ChangeNote? =
    when (kind) {
        RecordedChange.KIND_TEAM -> ChangeNote.Team(team.orEmpty())
        RecordedChange.KIND_AWARD -> ChangeNote.Award(name.orEmpty())
        else -> null
    }

/** A change the card does not show, named by its key, its new value and where it was. */
private fun NumberChange.unplaced() =
    ChangeNote.Number(
        sportNumberText(key, new),
        key.replace('_', ' '),
        sportRise(old, new),
        scope.takeIf { it.isNotEmpty() },
    )
