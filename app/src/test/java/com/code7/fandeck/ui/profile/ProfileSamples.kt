package com.code7.fandeck.ui.profile

import com.code7.fandeck.data.model.EventKind
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.Photo
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.domain.TimelineEntry
import com.code7.fandeck.domain.TimelineKind

/** A fully filled profile. The photo URL is a local file so no test touches the network. */
fun sampleProfile(withPhoto: Boolean = true) =
    ProfileUi(
        name = "Sample Athlete",
        description = "Sample footballer",
        sportName = "Soccer",
        birthDate = "1987-06-24",
        introText = "A short introduction written for the test.",
        introSourceUrl = "https://example.org/article",
        photo =
            if (withPhoto) {
                Photo(
                    url = "file:///no-such-photo.jpg",
                    pageUrl = "https://example.org/file",
                    credit = "Sample Author",
                    licence = "CC BY-SA 4.0",
                )
            } else {
                null
            },
        teams =
            listOf(
                TeamUi("First Club", "2004–2021", loan = false),
                TeamUi("Second Club", "2023–", loan = true),
            ),
        stats = listOf(StatUi("Apps", 778), StatUi("Goals", 672)),
        awards = listOf(AwardUi("Sample Award", "2015"), AwardUi("Undated Award", null)),
        timeline =
            listOf(
                TimelineEntry(PartialDate("1987-06-24"), TimelineKind.BIRTH, subject = "Sample Town"),
                TimelineEntry(PartialDate("2004"), TimelineKind.JOINED, "First Club", TeamKind.CLUB),
                TimelineEntry(PartialDate("2015"), TimelineKind.AWARD, "Sample Award"),
                TimelineEntry(
                    PartialDate("2018-05"),
                    TimelineKind.EVENT,
                    subject = "Scored a record goal",
                    eventKind = EventKind.RECORD,
                ),
            ),
    )

fun emptyProfile() =
    ProfileUi(
        name = "Bare Athlete",
        description = null,
        sportName = "Soccer",
        birthDate = null,
        introText = null,
        introSourceUrl = null,
        photo = null,
        teams = emptyList(),
        stats = emptyList(),
        awards = emptyList(),
        timeline = emptyList(),
    )
