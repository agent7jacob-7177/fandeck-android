package com.code7.fandeck.domain

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.EventKind
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell

enum class TimelineKind {
    BIRTH,
    JOINED,
    LEFT,
    AWARD,
    EVENT,
    DEATH,
}

data class TimelineEntry(
    val date: PartialDate,
    val kind: TimelineKind,
    val subject: String? = null,
    val teamKind: TeamKind? = null,
    val loan: Boolean = false,
    val eventKind: EventKind? = null,
    val sourceUrl: String? = null,
)

object TimelineBuilder {
    fun build(athlete: Athlete): List<TimelineEntry> {
        val entries = mutableListOf<TimelineEntry>()
        entries += birthEntries(athlete)
        entries += joinedEntries(athlete)
        entries += leftEntries(athlete)
        entries += awardEntries(athlete)
        entries += eventEntries(athlete)
        entries += deathEntries(athlete)
        entries.sortBy { it.date }
        return entries
    }

    private fun birthEntries(a: Athlete): List<TimelineEntry> =
        a.birthDate
            ?.let {
                listOf(TimelineEntry(it, TimelineKind.BIRTH, subject = a.birthPlace))
            }.orEmpty()

    private fun joinedEntries(a: Athlete): List<TimelineEntry> =
        a.teams.filter { it.start != null }.map {
            TimelineEntry(it.start!!, TimelineKind.JOINED, it.teamName, it.kind, it.loan)
        }

    private fun leftEntries(a: Athlete): List<TimelineEntry> =
        a.teams
            .filter { it.end != null }
            .filterNot { spell ->
                a.teams.any { other ->
                    other.teamId == spell.teamId && other.start != null && other.start.year == spell.end!!.year
                }
            }.map {
                TimelineEntry(it.end!!, TimelineKind.LEFT, it.teamName, it.kind)
            }

    private fun awardEntries(a: Athlete): List<TimelineEntry> =
        a.awards.filter { it.year != null }.map {
            TimelineEntry(it.year!!, TimelineKind.AWARD, it.name)
        }

    private fun eventEntries(a: Athlete): List<TimelineEntry> =
        a.events.filter { it.date != null }.map {
            TimelineEntry(
                it.date!!,
                TimelineKind.EVENT,
                subject = it.text,
                eventKind = it.kind,
                sourceUrl = it.sourceUrl,
            )
        }

    private fun deathEntries(a: Athlete): List<TimelineEntry> =
        a.deathDate?.let { listOf(TimelineEntry(it, TimelineKind.DEATH)) }.orEmpty()
}
