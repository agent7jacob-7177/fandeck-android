package com.code7.fandeck.data.user

import com.code7.fandeck.work.StatsChange
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One change the daily check announced and the user has not looked at yet (CARD_FEEL.md section 3),
 * kept with its pin as JSON in `recorded_changes`. [foundAt] is when the check found it (the latest
 * time, for a number that changed again).
 *
 * A number is a team stat ([KIND_STAT]: [team] and [key]) or a career stat ([KIND_CAREER]: [scope]
 * and [key]); [old] and [new] are its values as text, and [old] is null when it was not known.
 * A new team ([KIND_TEAM]) has [team]; a new award ([KIND_AWARD]) has [name] and, when known, [year].
 */
@Serializable
data class RecordedChange(
    @SerialName("kind")
    val kind: String,
    @SerialName("found_at")
    val foundAt: Long,
    @SerialName("team")
    val team: String? = null,
    @SerialName("scope")
    val scope: String? = null,
    @SerialName("key")
    val key: String? = null,
    @SerialName("name")
    val name: String? = null,
    @SerialName("year")
    val year: Int? = null,
    @SerialName("old")
    val old: String? = null,
    @SerialName("new")
    val new: String? = null,
) {
    /** The number this change is about; changes of the same number merge. Null for a team or an award. */
    private val number: List<String?>? get() =
        if (kind == KIND_STAT || kind == KIND_CAREER) listOf(kind, team, scope, key) else null

    companion object {
        const val KIND_TEAM = "team"
        const val KIND_STAT = "stat"
        const val KIND_AWARD = "award"
        const val KIND_CAREER = "career"

        /** The changes in [changes] as they were found at [foundAt]. */
        fun of(
            changes: List<StatsChange>,
            foundAt: Long,
        ): List<RecordedChange> =
            changes.flatMap { change ->
                when (change) {
                    is StatsChange.TeamAdded -> {
                        listOf(RecordedChange(KIND_TEAM, foundAt, team = change.teamName))
                    }

                    is StatsChange.StatsChanged -> {
                        change.stats.filter { it.changed }.map {
                            RecordedChange(
                                KIND_STAT,
                                foundAt,
                                team = change.teamName,
                                key = it.key,
                                old = it.delta?.let { delta -> (it.value - delta).toString() },
                                new = it.value.toString(),
                            )
                        }
                    }

                    is StatsChange.AwardAdded -> {
                        listOf(
                            RecordedChange(
                                KIND_AWARD,
                                foundAt,
                                name = change.award.name,
                                year = change.award.year?.year,
                            ),
                        )
                    }

                    is StatsChange.CareerStatChanged -> {
                        listOf(
                            RecordedChange(
                                KIND_CAREER,
                                foundAt,
                                scope = change.scope,
                                key = change.key,
                                old = change.old,
                                new = change.new,
                            ),
                        )
                    }

                    is StatsChange.ClubAdded -> {
                        listOf(RecordedChange(KIND_TEAM, foundAt, team = change.teamName))
                    }

                    is StatsChange.StatsRise -> {
                        listOf(
                            RecordedChange(
                                KIND_STAT,
                                foundAt,
                                team = change.teamName,
                                key = change.key,
                                old = change.old.toString(),
                                new = change.new.toString(),
                            ),
                        )
                    }
                }
            }

        /**
         * [added] on top of [kept]. The same number keeps its oldest old value and its newest new
         * value (and the newest time); one that is back at its old value is dropped. A team or an
         * award already there is not added twice.
         */
        fun merge(
            kept: List<RecordedChange>,
            added: List<RecordedChange>,
        ): List<RecordedChange> {
            val result = kept.toMutableList()
            for (change in added) {
                val key = change.number
                val at = result.indexOfFirst { if (key != null) it.number == key else it.sameItem(change) }
                when {
                    at < 0 -> {
                        result += change
                    }

                    key == null -> {
                        result[at] = result[at].copy(foundAt = maxOf(result[at].foundAt, change.foundAt))
                    }

                    else -> {
                        val merged =
                            result[at].copy(
                                new = change.new,
                                foundAt = maxOf(result[at].foundAt, change.foundAt),
                            )
                        if (merged.old != null && merged.old == merged.new) result.removeAt(at) else result[at] = merged
                    }
                }
            }
            return result
        }
    }

    private fun sameItem(other: RecordedChange) =
        kind == other.kind && team == other.team && name == other.name && year == other.year
}
