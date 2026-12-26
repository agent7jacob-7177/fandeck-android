package com.code7.fandeck.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The shape of `stats.json` served at `/fandeck/stats.json` on the app's website.
 * See `docs/STATS_JSON.md` for the full contract.
 */
@Serializable
data class StatsJson(
    @SerialName("v")
    val version: Int = 1,
    @SerialName("teams")
    val teams: Map<String, String> = emptyMap(),
    @SerialName("players")
    val players: Map<String, PlayerEntry> = emptyMap(),
) {
    val isEmpty: Boolean get() = players.isEmpty()

    companion object {
        const val VERSION = 1
    }
}

/** A player's entry in `stats.json`. */
@Serializable
data class PlayerEntry(
    @SerialName("revid")
    val revid: Long? = null,
    @SerialName("teams")
    val teams: List<SpellEntry> = emptyList(),
    @SerialName("all_competitions")
    val allCompetitions: AllCompetitions? = null,
)

/** A team spell in `stats.json` (club or national). */
@Serializable
data class SpellEntry(
    @SerialName("i")
    val id: String,
    @SerialName("n")
    val national: Int? = null,
    @SerialName("s")
    val start: String? = null,
    @SerialName("e")
    val end: String? = null,
    @SerialName("l")
    val loan: Int? = null,
    @SerialName("a")
    val appearances: Int? = null,
    @SerialName("g")
    val goals: Int? = null,
) {
    val kind: TeamKind
        get() = if (national != null) TeamKind.NATIONAL else TeamKind.CLUB

    val startPd: PartialDate? get() = start?.let(::PartialDate)
    val endPd: PartialDate? get() = end?.let(::PartialDate)
}
