package com.code7.fandeck.ui.card

import androidx.compose.runtime.Composable
import com.code7.fandeck.domain.CareerStat
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.card_career_stat_description
import com.code7.fandeck.resources.card_career_stat_description_club
import com.code7.fandeck.resources.card_career_stat_description_country
import com.code7.fandeck.resources.card_career_stat_description_split
import com.code7.fandeck.resources.card_split_both
import com.code7.fandeck.resources.card_split_club
import com.code7.fandeck.resources.card_split_country
import org.jetbrains.compose.resources.stringResource

/** "Club 771 · Country 234", or only the side that has numbers. */
@Composable
internal fun splitLine(stat: CareerStat): String {
    val club = stat.club
    val country = stat.country
    return when {
        club != null && country != null -> stringResource(Res.string.card_split_both, club, country)
        club != null -> stringResource(Res.string.card_split_club, club)
        country != null -> stringResource(Res.string.card_split_country, country)
        else -> ""
    }
}

/** "Club 771" and "Country 234" as separate lines (the large-text face), only the sides that have numbers. */
@Composable
internal fun splitParts(stat: CareerStat): List<String> =
    listOfNotNull(
        stat.club?.let { stringResource(Res.string.card_split_club, it) },
        stat.country?.let { stringResource(Res.string.card_split_country, it) },
    )

/** "Career appearances 1005: club 771, country 234". */
@Composable
internal fun careerDescription(stat: CareerStat): String {
    val label = stat.key.label.lowercase()
    val club = stat.club
    val country = stat.country
    return when {
        club != null && country != null -> {
            stringResource(Res.string.card_career_stat_description_split, label, stat.career, club, country)
        }

        club != null -> {
            stringResource(Res.string.card_career_stat_description_club, label, stat.career, club)
        }

        country != null -> {
            stringResource(Res.string.card_career_stat_description_country, label, stat.career, country)
        }

        else -> {
            stringResource(Res.string.card_career_stat_description, label, stat.career)
        }
    }
}
