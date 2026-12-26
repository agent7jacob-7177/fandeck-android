package com.code7.fandeck.work

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.CareerStats
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.StatsJson
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.data.model.PlayerEntry
import com.code7.fandeck.data.model.SpellEntry
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.PinSnapshot
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.careerTotals
import kotlinx.coroutines.flow.first
import kotlin.time.Duration.Companion.minutes

/**
 * Merges `stats.json` data with the pack's athlete data and compares pinned players
 * against their snapshots. Produces [StatsChange] for changes detected.
 *
 * The first reading from this file only saves a new snapshot and alerts nothing.
 * The snapshot also has to start holding `all_competitions`.
 */
class StatsJsonCheck(
    private val users: UserRepository,
    private val sports: suspend () -> List<SportConfig>,
    private val packAthlete: (String) -> Athlete?,
    private val notifier: suspend (List<SportConfig>) -> PinNotifier,
    private val followed: suspend () -> Set<String> = { Sports.ALL.toSet() },
    /** Whether to skip posting during quiet hours (22:00-08:00 local time). */
    private val quietHours: () -> Boolean = { false },
) {
    /**
     * Process the merged athlete data against pinned players.
     * Returns true if the work completed successfully.
     */
    suspend fun run(statsJson: StatsJson): Boolean {
        val sportConfigs = sports()
        val followedSet = followed()
        val pinsList = users.pins.first()
        val pins = pinsList
            .filter { it.notify && it.sport in followedSet }
            .associateBy { it.athleteId }

        if (pins.isEmpty()) return true

        val merged = mergeAll(statsJson, sportConfigs, pins.keys)
        val notifierInstance = notifier(sportConfigs)

        merged.forEach { (id, athlete) ->
            pins[id]?.let { pin ->
                checkWithStatsJson(pin, athlete, merged, notifierInstance)
            }
        }
        return true
    }

    /**
     * Merge the stats.json entry with the pack's athlete data for the given athlete IDs.
     * Per the contract: the file's entry is used when its `revid` is higher than the pack's.
     */
    private fun mergeAll(
        statsJson: StatsJson,
        sportConfigs: List<SportConfig>,
        athleteIds: Set<String>,
    ): Map<String, Athlete> {
        val result = mutableMapOf<String, Athlete>()
        for (id in athleteIds) {
            val pack = packAthlete(id) ?: continue
            val fileEntry = statsJson.players[id]
            if (fileEntry == null) {
                // Player missing from the file: keep the pack's numbers.
                result[id] = pack
                continue
            }
            val merged = mergeOne(pack, fileEntry, statsJson.teams, sportConfigs)
            result[id] = merged
        }
        return result
    }

    /**
     * Merge one athlete: use the file's entry when its `revid` is higher than the pack's,
     * else keep the pack's. Youth spells, awards, text and photos always come from the pack.
     */
    private fun mergeOne(
        pack: Athlete,
        fileEntry: PlayerEntry,
        teams: Map<String, String>,
        sportConfigs: List<SportConfig>,
    ): Athlete {
        val packRevid = pack.allCompetitions?.revid ?: 0L
        val fileRevid = fileEntry.revid ?: 0L

        // The file's entry is used when its `revid` is higher than the pack's.
        val useFile = fileRevid > packRevid

        val mergedTeams = if (useFile) {
            // Build teams from the file's spells, using pack names for unknown QIDs.
            fileEntry.teams.map { spell: SpellEntry ->
                val name = teams[spell.id] ?: pack.teams.find { it.teamId == spell.id }?.teamName ?: spell.id
                TeamSpell(
                    teamId = spell.id,
                    teamName = name,
                    kind = spell.kind,
                    start = spell.startPd,
                    end = spell.endPd,
                    loan = spell.loan != null,
                    stats = buildMap<String, Int> {
                        spell.appearances?.let { put("appearances", it) }
                        spell.goals?.let { put("goals", it) }
                    },
                )
            }
        } else {
            pack.teams
        }

        val mergedAllCompetitions = if (useFile && fileEntry.allCompetitions != null) {
            fileEntry.allCompetitions
        } else {
            pack.allCompetitions
        }

        // Build careerStats from the merged data for comparison.
        val mergedCareerStats = buildCareerStats(mergedTeams, mergedAllCompetitions, pack.sport)

        return pack.copy(
            teams = mergedTeams,
            allCompetitions = mergedAllCompetitions,
            careerStats = mergedCareerStats,
        )
    }

    /**
     * Build a careerStats list from merged team spells and all_competitions.
     * This mirrors what the card uses for display, so the diff is consistent.
     */
    private fun buildCareerStats(
        teams: List<TeamSpell>,
        allCompetitions: com.code7.fandeck.data.model.AllCompetitions?,
        sport: String,
    ): List<CareerStats> {
        if (allCompetitions != null) {
            val asOfStr = allCompetitions.asOf?.year?.toString()
            val revid = allCompetitions.revid
            return listOf(
                CareerStats(
                    scope = "All competitions",
                    stats = buildMap<String, String> {
                        allCompetitions.goals?.let { put("goals", it.toString()) }
                        allCompetitions.appearances?.let { put("appearances", it.toString()) }
                        allCompetitions.leagueGoals?.let { put("league_goals", it.toString()) }
                        allCompetitions.leagueAppearances?.let { put("league_appearances", it.toString()) }
                        allCompetitions.countryGoals?.let { put("country_goals", it.toString()) }
                        allCompetitions.countryAppearances?.let { put("country_appearances", it.toString()) }
                    },
                    asOf = allCompetitions.asOf,
                    through = asOfStr,
                    revid = revid,
                ),
            )
        }
        // Fallback: build from team spells.
        return emptyList()
    }

    /**
     * Check one pinned athlete against its merged data.
     * The first reading only saves a new snapshot and alerts nothing.
     */
    private suspend fun checkWithStatsJson(
        pin: Pin,
        merged: Athlete,
        allMerged: Map<String, Athlete>,
        notifier: PinNotifier,
    ) {
        val oldSnapshot = pin.snapshot
        if (oldSnapshot == null) {
            // First reading: save the snapshot, alert nothing.
            users.setSnapshot(pin.athleteId, buildSnapshot(merged))
            return
        }

        val newSnapshot = buildSnapshot(merged)
        val changes = StatsDiff.diff(oldSnapshot, newSnapshot)

        if (changes.isNotEmpty()) {
            // Check quiet hours: if during quiet hours, don't post but still update snapshot.
            if (!quietHours()) {
                notifier.post(pin, changes)
                users.recordChanges(pin.athleteId, changes.filter { notifier.announces(pin, it) })
                val badge = notifier.badge(changes)
                if (badge.isNotEmpty()) {
                    users.setBadge(pin.athleteId, badge)
                }
            }
            // Always update the snapshot, even during quiet hours.
            users.setSnapshot(pin.athleteId, newSnapshot)
        }
    }

    /** Build a PinSnapshot from a merged athlete. */
    private fun buildSnapshot(athlete: Athlete): PinSnapshot {
        val teams = athlete.teams.filter { it.kind != TeamKind.YOUTH }
        return PinSnapshot(
            teams = teams,
            awards = athlete.awards,
            awardsVersion = PinSnapshot.AWARDS_VERSION,
            careerStats = athlete.careerStats,
        )
    }
}
