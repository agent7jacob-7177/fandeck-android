package com.code7.fandeck.data.stats

import com.code7.fandeck.data.model.AllCompetitions
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** `stats.json`, the numbers of the soccer pack players (docs/STATS_JSON.md section 1). */
@Serializable
data class StatsFile(
    @SerialName("v")
    val version: Int,
    /** `{team QID: name}` for every team a player line names. */
    @SerialName("teams")
    val teams: Map<String, String>,
    /** `{athlete QID: entry}`; an entry is empty when there is nothing to carry. */
    @SerialName("players")
    val players: Map<String, StatsEntry>,
) {
    companion object {
        const val VERSION = 1

        /**
         * The file [text] holds, or null when any part of it does not parse or its `v` is not [VERSION]:
         * the file is taken whole or not at all. Unknown keys are ignored.
         */
        fun parse(
            text: String,
            json: Json,
        ): StatsFile? =
            try {
                json.decodeFromString(serializer(), text).takeIf { it.version == VERSION }
            } catch (_: IllegalArgumentException) {
                // SerializationException is one too.
                null
            }
    }
}

/** One player's numbers. */
@Serializable
data class StatsEntry(
    /** The Wikipedia revision the numbers are current with; without one the pack's numbers count. */
    @SerialName("revid")
    val revid: Long? = null,
    /** Every senior club and national spell; youth spells are not carried. */
    @SerialName("teams")
    val teams: List<StatsSpell> = emptyList(),
    @SerialName("all_competitions")
    val allCompetitions: AllCompetitions? = null,
)

/** A [TeamSpell] as the file writes it: short keys, and the team's name once in [StatsFile.teams]. */
@Serializable
data class StatsSpell(
    @SerialName("i")
    val teamId: String,
    /** 1 for a national team, left out for a club. */
    @SerialName("n")
    val national: Int = 0,
    @SerialName("s")
    val start: PartialDate? = null,
    @SerialName("e")
    val end: PartialDate? = null,
    /** 1 for a loan. */
    @SerialName("l")
    val loan: Int = 0,
    /** Left out when not known, which is not 0. */
    @SerialName("a")
    val appearances: Int? = null,
    @SerialName("g")
    val goals: Int? = null,
) {
    fun toTeamSpell(teamName: String): TeamSpell =
        TeamSpell(
            teamId = teamId,
            teamName = teamName,
            kind = if (national == 1) TeamKind.NATIONAL else TeamKind.CLUB,
            start = start,
            end = end,
            loan = loan == 1,
            stats =
                buildMap {
                    appearances?.let { put("appearances", it) }
                    goals?.let { put("goals", it) }
                },
        )
}
