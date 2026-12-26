package com.code7.fandeck.data.content

import com.code7.fandeck.data.model.AllCompetitions
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Event
import com.code7.fandeck.data.model.Fact
import com.code7.fandeck.data.model.Links
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.Photo
import com.code7.fandeck.data.model.StatsJson
import com.code7.fandeck.data.model.StatsPlayerEntry
import com.code7.fandeck.data.model.StatsSpell
import com.code7.fandeck.data.model.TeamKind
import kotlin.math.max
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.data.model.Text

/**
 * Merge a pack athlete with a stats.json entry.
 *
 * Spelling and all_competitions are one unit from one side, never a mix.
 * The file wins only with a higher revid than max(all_competitions.revid, stats_revid),
 * 0 without either. Youth spells, awards, text and photos stay the pack's.
 * A player missing from the file, or {}, is the pack's. Soccer only.
 * A teams id without a name in the file falls back to the pack's name for it.
 */
object StatsJsonMerger {
    /**
     * Merge a pack athlete with a stats.json entry.
     *
     * @param packAthlete the athlete from the pack (featured, extra, or sport pack).
     * @param statsJson the full stats.json file (for team name lookup).
     * @return the merged athlete, or the pack athlete if no merge happened.
     */
    fun merge(
        packAthlete: Athlete,
        statsJson: StatsJson,
    ): Athlete {
        val entry = statsJson.players[packAthlete.id] ?: return packAthlete
        if (entry.isEmpty) return packAthlete

        val packRevid = packAthlete.allCompetitions?.revid ?: 0L
        val statsRevid = packAthlete.statsRevid ?: 0L
        val packThreshold = max(packRevid, statsRevid)

        // The file's entry is used when its revid is higher than the pack's.
        if (entry.revid == null || entry.revid <= packThreshold) {
            return packAthlete
        }

        // File wins: build merged athlete.
        val mergedTeams = mergeTeams(entry, packAthlete, statsJson.teams)
        val mergedAllComps = entry.allCompetitions

        // Build the merged athlete with file's teams and all_competitions,
        // but pack's youth spells, awards, text, photos, etc.
        val merged = packAthlete.copy(
            teams = mergedTeams,
            allCompetitions = mergedAllComps,
        )

        // Add stats_revid to the merged athlete (from the pack, if present).
        // The stats_revid is carried from the pack athlete.
        return merged
    }

    /**
     * Merge team spells from stats.json with the pack's spells.
     *
     * Stats spells are senior club and national spells. Youth spells stay from the pack.
     * A team id without a name in the file falls back to the pack's name.
     */
    internal fun mergeTeams(
        entry: StatsPlayerEntry,
        packAthlete: Athlete,
        teamNames: Map<String, String>,
    ): List<TeamSpell> {
        if (entry.teams.isEmpty()) return packAthlete.teams

        // Build pack spells by team_id and kind (senior only: club, national).
        val packSeniorSpells = packAthlete.teams.filter { it.kind in setOf(TeamKind.CLUB, TeamKind.NATIONAL) }
            .groupBy { it.teamId to it.kind }

        // Build stats spells by team_id and kind.
        val statsSpells = entry.teams.map { statsSpell ->
            val kind = if (statsSpell.isNational) TeamKind.NATIONAL else TeamKind.CLUB
            val name = teamNames[statsSpell.id] ?: packSeniorSpells[statsSpell.id to kind]?.firstOrNull()?.teamName
                ?: statsSpell.id

            TeamSpell(
                teamId = statsSpell.id,
                teamName = name,
                kind = kind,
                start = statsSpell.start?.let(::PartialDate),
                end = statsSpell.end?.let(::PartialDate),
                loan = statsSpell.loan,
                stats = buildMap {
                    statsSpell.appearances?.let { put("appearances", it) }
                    statsSpell.goals?.let { put("goals", it) }
                },
            )
        }.groupBy { it.teamId to it.kind }

        // Merge: stats spells override pack senior spells.
        val merged = mutableMapOf<Pair<String, TeamKind>, TeamSpell>()

        // First, add all pack senior spells.
        for ((key, spells) in packSeniorSpells) {
            merged[key] = spells.first()
        }

        // Override with stats spells.
        for ((key, spells) in statsSpells) {
            merged[key] = spells.first()
        }

        // Add back youth spells from the pack.
        for (spell in packAthlete.teams) {
            if (spell.kind == TeamKind.YOUTH) {
                val key = spell.teamId to spell.kind
                if (!merged.containsKey(key)) {
                    merged[key] = spell
                }
            }
        }

        return merged.values.toList()
    }

    /**
     * Get the merged athlete for a pack athlete. Returns null if no stats.json entry exists
     * or if the entry is empty.
     */
    fun mergeOrNull(
        packAthlete: Athlete,
        statsJson: StatsJson?,
    ): Athlete? {
        if (statsJson == null) return null
        val entry = statsJson.players[packAthlete.id] ?: return null
        if (entry.isEmpty) return null

        val packRevid = packAthlete.allCompetitions?.revid ?: 0L
        val statsRevid = packAthlete.statsRevid ?: 0L
        val packThreshold = max(packRevid, statsRevid)

        if (entry.revid == null || entry.revid <= packThreshold) {
            return null
        }

        val mergedTeams = mergeTeams(entry, packAthlete, statsJson.teams)
        val mergedAllComps = entry.allCompetitions

        return packAthlete.copy(
            teams = mergedTeams,
            allCompetitions = mergedAllComps,
        )
    }

    /**
     * Create a merged athlete for display. If the file wins, returns the merged athlete;
     * otherwise returns the pack athlete.
     */
    fun mergeForDisplay(
        packAthlete: Athlete,
        statsJson: StatsJson?,
    ): Athlete {
        val merged = mergeOrNull(packAthlete, statsJson)
        return merged ?: packAthlete
    }
}
