package com.code7.fandeck.work

import com.code7.fandeck.data.model.Award
import com.code7.fandeck.data.model.CareerStats
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.data.user.PinSnapshot

/** One stat of a spell now; [delta] is null when the old snapshot had no value. */
data class StatValue(
    val key: String,
    val value: Int,
    val delta: Int?,
) {
    val changed: Boolean get() = delta != 0
}

sealed interface StatsChange {
    data class TeamAdded(
        val teamName: String,
    ) : StatsChange

    data class StatsChanged(
        val teamName: String,
        val stats: List<StatValue>,
    ) : StatsChange

    data class AwardAdded(
        val award: Award,
    ) : StatsChange

    data class CareerStatChanged(
        val scope: String,
        val key: String,
        val old: String,
        val new: String,
    ) : StatsChange

    /** A new club from stats.json (decision 18). */
    data class ClubAdded(
        val teamName: String,
    ) : StatsChange

    /** A rise in goals or appearances from stats.json (decision 18). */
    data class StatsRise(
        val teamName: String,
        val key: String,
        val old: Int,
        val new: Int,
        val threshold: Int,
    ) : StatsChange
}

/**
 * What is new in a snapshot. Pure.
 *
 * Only additions and new stat values count. Removed teams, awards and stats, and corrected dates, are
 * Wikidata housekeeping and are not reported.
 */
object StatsDiff {
    fun diff(
        old: PinSnapshot,
        new: PinSnapshot,
    ): List<StatsChange> {
        // A snapshot from older rules lacks teams/awards (e.g. mul labels or extra years) that are not news;
        // it only becomes the new baseline, while known-team stat updates and career stats still report.
        val sameVersion = old.awardsVersion == new.awardsVersion
        val awards = if (sameVersion) awardChanges(old.awards, new.awards) else emptyList()
        return teamChanges(old.teams, new.teams, includeAdded = sameVersion) +
            careerStatChanges(old.careerStats, new.careerStats) +
            awards
    }

    private fun careerStatChanges(
        old: List<CareerStats>,
        new: List<CareerStats>,
    ): List<StatsChange> {
        val before = old.associateBy { it.scope }
        return new.flatMap { block ->
            val previous = before[block.scope] ?: return@flatMap emptyList()
            block.stats.mapNotNull { (key, newValue) ->
                val oldValue = previous.stats[key]
                if (oldValue != null && oldValue != newValue) {
                    StatsChange.CareerStatChanged(block.scope, key, oldValue, newValue)
                } else {
                    null
                }
            }
        }
    }

    private fun teamChanges(
        old: List<TeamSpell>,
        new: List<TeamSpell>,
        includeAdded: Boolean,
    ): List<StatsChange> {
        val before = old.groupBy { it.teamId }
        return new.groupBy { it.teamId }.flatMap { (teamId, spells) ->
            pair(before[teamId].orEmpty(), spells).mapNotNull { (was, now) ->
                if (was == null) {
                    if (includeAdded) StatsChange.TeamAdded(now.teamName) else null
                } else {
                    statChange(was, now)
                }
            }
        }
    }

    // Spells of one team: same start date first, then the rest in order (a corrected start is the same spell).
    private fun pair(
        old: List<TeamSpell>,
        new: List<TeamSpell>,
    ): List<Pair<TeamSpell?, TeamSpell>> {
        val left = old.toMutableList()
        val sameStart =
            new.map { spell ->
                left.firstOrNull { it.start == spell.start }?.also { left.remove(it) }
            }
        return new.mapIndexed { i, spell -> (sameStart[i] ?: left.removeFirstOrNull()) to spell }
    }

    private fun statChange(
        old: TeamSpell,
        new: TeamSpell,
    ): StatsChange? {
        val stats = new.stats.map { (key, value) -> StatValue(key, value, old.stats[key]?.let { value - it }) }
        return if (stats.any { it.changed }) StatsChange.StatsChanged(new.teamName, stats) else null
    }

    // Counted by name, so a year added to or corrected on a known award is not a new award.
    private fun awardChanges(
        old: List<Award>,
        new: List<Award>,
    ): List<StatsChange> {
        val before = old.groupBy { it.name }
        return new.groupBy { it.name }.flatMap { (name, awards) ->
            val known = before[name].orEmpty()
            val extra = (awards.size - known.size).coerceAtLeast(0)
            // Name the ones whose year was not there before.
            awards
                .sortedBy { award -> known.any { it.year == award.year } }
                .take(extra)
                .map { StatsChange.AwardAdded(it) }
        }
    }
}
