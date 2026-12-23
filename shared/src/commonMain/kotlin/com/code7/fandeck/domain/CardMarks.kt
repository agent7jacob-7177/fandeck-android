package com.code7.fandeck.domain

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.user.RecordedChange

/** What the open card names about one change: a number with its new value, a team or an award. */
sealed interface ChangeNote {
    /** A number that changed: "54 hundreds", and how much it [rise]s. */
    data class Number(
        val value: String,
        val label: String,
        val rise: String?,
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
 * also one that has no place on the card.
 */
data class CardMarks(
    val numbers: List<MarkedNumber> = emptyList(),
    val totals: List<MarkedTotal> = emptyList(),
    val rowYears: List<Int> = emptyList(),
    val notes: List<ChangeNote> = emptyList(),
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
 * an award finds the row of the rail ([rows], built by [railRows] from [entries]) that shows it.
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
    val career =
        changes
            .filter { it.kind == RecordedChange.KIND_CAREER && it.scope != null && it.key != null && it.new != null }
            .map { NumberChange(it.scope.orEmpty(), it.key.orEmpty(), it.old, it.new.orEmpty()) }
    val stats =
        changes
            .filter { it.kind == RecordedChange.KIND_STAT && it.key != null && it.new != null }
            .map { NumberChange("", it.key.orEmpty(), it.old, it.new.orEmpty()) }
    val numbers = if (profiled) markedSportNumbers(athlete, sport, career) else emptyList()
    val totals = if (profiled) emptyList() else markedTotals(careerTotals(athlete, sport), stats)
    val notes = mutableListOf<ChangeNote>()
    numbers.mapTo(notes) { ChangeNote.Number(it.value, it.label, it.rise) }
    totals.mapTo(notes) { ChangeNote.Number(it.value, it.label, it.rise) }
    val placed = numbers.flatMap { it.changes }.toSet() + totals.flatMap { it.changes }.toSet()
    (career + stats).filter { it !in placed }.mapTo(notes) { it.unplaced() }
    val years = rows.map { it.year }.toSet()
    val rowYears = mutableSetOf<Int>()
    for (change in changes) {
        val note = rowNote(change, entries, years, rowYears)
        if (note != null) notes += note
    }
    return CardMarks(numbers, totals.map { MarkedTotal(it.key, it.rise) }, rowYears.sortedDescending(), notes)
}

private class TotalHit(
    val key: String,
    val label: String,
    val value: String,
    val rise: String?,
    val changes: List<NumberChange>,
)

/** The totals of a soccer card that team stat [stats] touch, by key. */
private fun markedTotals(
    totals: List<CareerTotal>,
    stats: List<NumberChange>,
): List<TotalHit> =
    totals.mapNotNull { total ->
        val hits = stats.filter { it.key == total.key.key }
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

/** The note of a team or an award [change], and the row of the rail that shows it, added to [rowYears]. */
private fun rowNote(
    change: RecordedChange,
    entries: List<TimelineEntry>,
    years: Set<Int>,
    rowYears: MutableSet<Int>,
): ChangeNote? {
    val year =
        when (change.kind) {
            RecordedChange.KIND_TEAM -> {
                entries
                    .filter { it.kind == TimelineKind.JOINED && it.subject == change.team }
                    .maxOfOrNull { it.date.year }
            }

            RecordedChange.KIND_AWARD -> {
                entries
                    .filter { it.kind == TimelineKind.AWARD && it.subject == change.name }
                    .filter { change.year == null || it.date.year == change.year }
                    .maxOfOrNull { it.date.year }
            }

            else -> {
                null
            }
        }
    if (year != null && year in years) rowYears += year
    return when (change.kind) {
        RecordedChange.KIND_TEAM -> ChangeNote.Team(change.team.orEmpty())
        RecordedChange.KIND_AWARD -> ChangeNote.Award(change.name.orEmpty())
        else -> null
    }
}

/** A change with no place on the card, named by its key and new value. */
private fun NumberChange.unplaced() =
    ChangeNote.Number(sportNumberText(key, new), key.replace('_', ' '), sportRise(old, new))
