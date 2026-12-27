package com.code7.fandeck.work

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.data.stats.StatsFile
import com.code7.fandeck.data.user.NumbersSource
import com.code7.fandeck.data.user.PinSnapshot
import com.code7.fandeck.data.user.SnapshotNumbers
import com.code7.fandeck.domain.CareerTotal
import com.code7.fandeck.domain.cardStats
import com.code7.fandeck.domain.careerTotals
import com.code7.fandeck.domain.isSeniorTeam

/**
 * What alerts for numbers read from the packs and `stats.json` (docs/STATS_JSON.md decision 18): a new
 * club, and a rise of goals or appearances. Pure.
 *
 * The total of a number is `max(S, L) + C`: `S` the senior club and national spells added up, `L` the
 * block's league plus country, `C` its cups. Editors change infobox (`S`) and career table (`L`, `C`) at
 * different times; this way one match is one rise. Without a block it is `S`. A total that goes down is
 * no change.
 *
 * That total only finds the rise. Some players' spells add up to more than league plus country for good
 * (Iñaki Williams: 89 matches), so the change names the card's own number: the one it shows, or its last
 * one plus the rise while the block is behind the infobox.
 */
object NumbersAlert {
    private const val GOALS = "goals"

    /**
     * The numbers to compare and keep for [athlete], a soccer pack athlete as the repository gives it (merged).
     * Null when [file] does not list them: the snapshot then stays as it is and nothing alerts.
     */
    fun reading(
        athlete: Athlete,
        file: StatsFile,
    ): SnapshotNumbers? =
        if (athlete.sport == Sports.SOCCER && athlete.id in file.players) {
            SnapshotNumbers(athlete.teams, athlete.allCompetitions, athlete.careerStats, NumbersSource.PACK)
        } else {
            null
        }

    /**
     * [sport] is soccer's config, for the card's stat keys. The first reading, whose [old] numbers came from
     * another source (Wikidata), is nothing new.
     */
    fun changes(
        old: PinSnapshot,
        new: PinSnapshot,
        sport: SportConfig?,
    ): List<StatsChange> {
        if (old.numbersFrom != NumbersSource.PACK || new.numbersFrom != NumbersSource.PACK) return emptyList()
        return newClubs(old.teams, new.teams) + rises(old, new, sport)
    }

    /**
     * The card's totals of [snapshot] as the alert counts them, by stat key. With [withBlock] false the
     * block is left out, so the total is `S`.
     */
    fun totals(
        snapshot: PinSnapshot,
        sport: SportConfig?,
        withBlock: Boolean = true,
    ): Map<String, Int> {
        val spells = cardStats(snapshot.teams, sport).associate { it.key.key to it.career }
        val card = careerTotals(snapshot.teams, snapshot.allCompetitions.takeIf { withBlock }, sport)
        return card.associate { it.key.key to alertTotal(spells[it.key.key] ?: 0, it) }
    }

    // careerTotals() gives cups only when it used the block; otherwise its total is S already.
    private fun alertTotal(
        spells: Int,
        card: CareerTotal,
    ): Int {
        val cups = card.cups ?: return card.total
        return maxOf(spells, (card.league ?: 0) + (card.country ?: 0)) + cups
    }

    private fun hasBlock(
        snapshot: PinSnapshot,
        sport: SportConfig?,
    ): Boolean = careerTotals(snapshot.teams, snapshot.allCompetitions, sport).any { it.cups != null }

    private fun cardTotals(
        snapshot: PinSnapshot,
        sport: SportConfig?,
    ): Map<String, Int> =
        careerTotals(snapshot.teams, snapshot.allCompetitions, sport).associate { it.key.key to it.total }

    private fun rises(
        old: PinSnapshot,
        new: PinSnapshot,
        sport: SportConfig?,
    ): List<StatsChange> {
        // A block that appears or goes brings or takes all the cup matches at once, which is not a match
        // played: then only the spells are compared.
        val withBlock = hasBlock(old, sport) == hasBlock(new, sport)
        val before = totals(old, sport, withBlock)
        val after = totals(new, sport, withBlock)
        val cardBefore = cardTotals(old, sport)
        val cardNow = cardTotals(new, sport)
        val rises =
            after.mapNotNull { (key, value) ->
                val rise = value - (before[key] ?: return@mapNotNull null)
                val shown = cardNow[key] ?: value
                val total = if (withBlock) maxOf(shown, (cardBefore[key] ?: 0) + rise) else shown
                if (rise > 0) StatsChange.TotalChanged(key, total - rise, total) else null
            }
        // The badge names the last number that rose, so goals go last.
        return rises.sortedBy { it.key == GOALS }
    }

    /**
     * A club with one more spell and one more running spell than before: a first spell there, or a return.
     * A loan made permanent, a finished spell added to the history and a spell opened again are none.
     */
    private fun newClubs(
        old: List<TeamSpell>,
        new: List<TeamSpell>,
    ): List<StatsChange> {
        val before = clubs(old).groupBy { it.teamId }
        return clubs(new)
            .groupBy { it.teamId }
            .filter { (id, spells) ->
                val known = before[id].orEmpty()
                spells.size > known.size && spells.count { it.end == null } > known.count { it.end == null }
            }.map { (_, spells) -> StatsChange.TeamAdded(spells.last().teamName) }
    }

    private fun clubs(teams: List<TeamSpell>) = teams.filter { it.kind == TeamKind.CLUB && isSeniorTeam(it.teamName) }
}
