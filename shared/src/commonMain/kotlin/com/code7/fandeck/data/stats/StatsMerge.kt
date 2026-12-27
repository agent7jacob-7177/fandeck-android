package com.code7.fandeck.data.stats

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.data.settings.Sports

// Undated last; a year-only date before a fuller date of the same year, as the packs are sorted.
private val byStart = compareBy<TeamSpell, PartialDate?>(nullsLast()) { it.start }

/**
 * The athlete the app shows and compares (docs/STATS_JSON.md section 2): this pack athlete, or with [file]'s
 * club and national spells and `all_competitions` when the file's revision is newer than both of the pack's.
 * The two numbers parts always come from one side; youth spells and everything else stay the pack's.
 * Soccer only. Gives back this same instance when nothing is taken from the file. Pure.
 */
fun Athlete.withStats(file: StatsFile?): Athlete {
    val entry = file?.players?.get(id)?.takeIf { sport == Sports.SOCCER }
    val newer = entry?.revid?.takeIf { it > maxOf(allCompetitions?.revid ?: 0L, statsRevid ?: 0L) }
    return if (entry != null && newer != null) withNumbers(entry, newer, file.teams) else this
}

private fun Athlete.withNumbers(
    entry: StatsEntry,
    revid: Long,
    names: Map<String, String>,
): Athlete {
    val packNames = teams.associate { it.teamId to it.teamName }
    val spells =
        entry.teams.mapNotNull { spell ->
            (names[spell.teamId] ?: packNames[spell.teamId])?.let(spell::toTeamSpell)
        }
    // A spell without any name would drop out of the sums, so such an entry is not used at all.
    return if (spells.size != entry.teams.size) {
        this
    } else {
        copy(
            teams = (teams.filter { it.kind == TeamKind.YOUTH } + spells).sortedWith(byStart),
            allCompetitions = entry.allCompetitions?.copy(revid = revid),
        )
    }
}
