package com.code7.fandeck.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * A parsed entry of a player from stats.json (docs/STATS_JSON.md section 1).
 *
 * Unknown keys are ignored. The `v` field is checked at the document level, not here.
 * Reads `stats_revid` of a pack athlete as an optional field (added to Athlete).
 */
@Serializable
data class StatsPlayerEntry(
    @SerialName("revid")
    val revid: Long? = null,
    @SerialName("teams")
    val teams: List<StatsSpell> = emptyList(),
    @SerialName("all_competitions")
    val allCompetitions: AllCompetitions? = null,
) {
    /** Whether this entry is empty (`{}` in the file). */
    val isEmpty: Boolean get() = revid == null && teams.isEmpty() && allCompetitions == null
}

/**
 * One spell from stats.json for a player.
 *
 * `n` is 1 for national, absent for club. `l` is 1 for a loan.
 * `s`, `e` are start/end dates. `a`, `g` are appearances and goals.
 */
@Serializable
data class StatsSpell(
    @SerialName("i")
    val id: String,
    @SerialName("n")
    val isNational: Boolean = false,
    @SerialName("s")
    val start: String? = null,
    @SerialName("e")
    val end: String? = null,
    @SerialName("l")
    val loan: Boolean = false,
    @SerialName("a")
    val appearances: Int? = null,
    @SerialName("g")
    val goals: Int? = null,
)

/**
 * The full stats.json file.
 *
 * `v` must be 1; unknown keys in teams/players are ignored.
 */
@Serializable
data class StatsJson(
    @SerialName("v")
    val version: Int,
    @SerialName("teams")
    val teams: Map<String, String> = emptyMap(),
    @SerialName("players")
    val players: Map<String, StatsPlayerEntry> = emptyMap(),
)

/**
 * Parse stats.json text. The file has one player per line in the players object.
 *
 * The format is:
 * {"v":1,"teams":{...},"players":{
 * "Q0":{"revid":...,"teams":[...],"all_competitions":{...}},
 * "Q1":{}
 * }}
 *
 * Each line in players is `qid:entry_json`. We parse the outer JSON, then parse
 * each player entry individually.
 */
object StatsJsonParser {
    /**
     * Parse the raw stats.json text.
     *
     * @throws IllegalArgumentException if the file does not parse or has an unknown `v`.
     */
    fun parse(text: String): StatsJson {
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
        val root = json.decodeFromString<JsonObject>(text)
        val version = root["v"]?.jsonPrimitive?.intOrNull ?: throw IllegalArgumentException("missing v")
        if (version != 1) throw IllegalArgumentException("unknown v: $version")

        val teams: Map<String, String> = root["teams"]?.let { obj ->
            val map = obj as? JsonObject
            map?.mapNotNull { (k, v) ->
                val primitive = v as? JsonPrimitive
                if (primitive != null) k to primitive.content else null
            }?.toMap() ?: emptyMap()
        } ?: emptyMap()

        val playersObj: Map<String, Any> = root["players"]?.let { obj ->
            (obj as? JsonObject)?.mapNotNull { (k, v) ->
                k to v
            }?.toMap() ?: emptyMap()
        } ?: emptyMap()

        val players = mutableMapOf<String, StatsPlayerEntry>()
        for ((qid, entryJson) in playersObj) {
            try {
                val entry = json.decodeFromString<StatsPlayerEntry>(entryJson.toString())
                players[qid] = entry
            } catch (_: Exception) {
                // Skip entries that don't parse; the whole file still parses.
            }
        }

        return StatsJson(version, teams, players)
    }
}
