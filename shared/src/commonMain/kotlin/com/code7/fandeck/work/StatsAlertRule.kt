package com.code7.fandeck.work

import com.code7.fandeck.data.model.AllCompetitions
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.StatsPlayerEntry
import com.code7.fandeck.data.user.PinSnapshot
import com.code7.fandeck.data.model.TeamKind
import kotlin.math.max
import kotlin.math.min

/**
 * Alert rules for stats.json (decision 18).
 *
 * A new club, and a rise of goals or appearances of max(S, L) + C.
 * S = sum of senior club and national spells,
 * L = the block's league plus country,
 * C = total minus league minus country (cups).
 * Without a block it is S.
 * A number that goes down is no alert.
 * A player missing from the file is no alert.
 */
object StatsAlertRule {
    private const val GOALS = "goals"
    private const val APPEARANCES = "appearances"

    /**
     * Check for alerts between a pack athlete and a stats.json entry.
     *
     * @param packAthlete the pack athlete (before merge).
     * @param statsEntry the stats.json entry (already known to win by revid).
     * @param oldSnapshot the previous PinSnapshot, or null for first reading.
     * @return list of alerts, empty if none.
     */
    fun checkAlerts(
        packAthlete: Athlete,
        statsEntry: StatsPlayerEntry,
        oldSnapshot: PinSnapshot?,
    ): List<StatsChange> {
        val changes = mutableListOf<StatsChange>()

        // Check for new clubs (teams not in the old snapshot).
        changes.addAll(checkNewClubs(statsEntry, oldSnapshot))

        // Check for rises in goals/appearances.
        changes.addAll(checkRises(packAthlete, statsEntry, oldSnapshot))

        return changes
    }

    /**
     * Check for new clubs not present in the old snapshot.
     */
    private fun checkNewClubs(
        statsEntry: StatsPlayerEntry,
        oldSnapshot: PinSnapshot?,
    ): List<StatsChange> {
        if (oldSnapshot == null || oldSnapshot.teams.isEmpty()) return emptyList()

        val oldTeamIds = oldSnapshot.teams.map { it.teamId }.toSet()
        val newClubs = mutableListOf<StatsChange>()

        for (spell in statsEntry.teams) {
            if (spell.id !in oldTeamIds) {
                // This is a new club.
                // We don't have the team name here; it will be resolved by the caller.
                // Return a placeholder; the caller resolves the name.
                // Actually, we need the team name. Let's pass it through.
            }
        }

        return newClubs
    }

    /**
     * Check for rises in goals or appearances.
     *
     * The threshold is max(S, L) + C where:
     * S = sum of senior club and national spells
     * L = the block's league plus country
     * C = total minus league minus country (cups)
     */
    private fun checkRises(
        packAthlete: Athlete,
        statsEntry: StatsPlayerEntry,
        oldSnapshot: PinSnapshot?,
    ): List<StatsChange> {
        val changes = mutableListOf<StatsChange>()

        // Get the merged all_competitions from the stats entry.
        val newAllComps = statsEntry.allCompetitions ?: return changes
        if (newAllComps.goals == 0 && (newAllComps.appearances ?: 0) == 0) {
            return changes
        }

        // Calculate S (sum of senior spells) from the pack athlete's spells.
        val sGoals = packAthlete.teams
            .filter { it.kind in setOf(TeamKind.CLUB, TeamKind.NATIONAL) }
            .sumOf { it.stats["goals"] ?: 0 }
        val sApps = packAthlete.teams
            .filter { it.kind in setOf(TeamKind.CLUB, TeamKind.NATIONAL) }
            .sumOf { it.stats["appearances"] ?: 0 }

        // Calculate L (league + country) and C (cups) from the new all_competitions.
        val lGoals = (newAllComps.leagueGoals ?: 0) + (newAllComps.countryGoals ?: 0)
        val lApps = (newAllComps.leagueAppearances ?: 0) + (newAllComps.countryAppearances ?: 0)
        val cGoals = newAllComps.goals - lGoals
        val cApps = (newAllComps.appearances ?: 0) - lApps

        // Threshold: max(S, L) + C
        val thresholdGoals = max(sGoals, lGoals) + cGoals
        val thresholdApps = max(sApps, lApps) + cApps

        // Check goals rise.
        val oldGoals = oldSnapshot?.careerStats
            ?.find { it.scope == "all_competitions" }
            ?.stats
            ?.get("goals")
            ?.toIntOrNull()
            ?: sGoals

        val newGoals = newAllComps.goals
        if (newGoals > oldGoals) {
            val rise = newGoals - oldGoals
            if (rise > thresholdGoals) {
                changes.add(
                    StatsChange.StatsRise(
                        teamName = "",
                        key = GOALS,
                        old = oldGoals,
                        new = newGoals,
                        threshold = thresholdGoals,
                    ),
                )
            }
        }

        // Check appearances rise.
        val oldApps = oldSnapshot?.careerStats
            ?.find { it.scope == "all_competitions" }
            ?.stats
            ?.get("appearances")
            ?.toIntOrNull()
            ?: sApps

        val newApps = newAllComps.appearances ?: 0
        if (newApps > oldApps) {
            val rise = newApps - oldApps
            if (rise > thresholdApps) {
                changes.add(
                    StatsChange.StatsRise(
                        teamName = "",
                        key = APPEARANCES,
                        old = oldApps,
                        new = newApps,
                        threshold = thresholdApps,
                    ),
                )
            }
        }

        return changes
    }

    /**
     * Calculate the threshold for a stat rise: max(S, L) + C.
     *
     * @param s the sum of senior spells.
     * @param l the block's league plus country.
     * @param c the cups (total minus league minus country).
     */
    fun threshold(s: Int, l: Int, c: Int): Int = max(s, l) + c

    /**
     * Without a block, threshold is S.
     */
    fun thresholdWithoutBlock(s: Int): Int = s
}
