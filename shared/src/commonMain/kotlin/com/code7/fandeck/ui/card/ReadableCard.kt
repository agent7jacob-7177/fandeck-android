package com.code7.fandeck.ui.card

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.code7.fandeck.data.model.AllCompetitions
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.StatKey
import com.code7.fandeck.domain.CareerStat
import com.code7.fandeck.domain.YearFace
import com.code7.fandeck.domain.YearFaceSpell
import com.code7.fandeck.domain.cardStats
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.card_age_turned
import com.code7.fandeck.resources.card_all_competitions
import com.code7.fandeck.resources.card_awards_count
import com.code7.fandeck.resources.card_awards_in
import com.code7.fandeck.resources.card_career_note
import com.code7.fandeck.resources.card_height
import com.code7.fandeck.resources.card_join
import com.code7.fandeck.resources.card_now
import com.code7.fandeck.resources.card_since
import com.code7.fandeck.resources.card_stat_inline
import com.code7.fandeck.resources.card_whole_spell
import com.code7.fandeck.ui.theme.TableTokens
import org.jetbrains.compose.resources.stringResource

/**
 * From this system font scale on, the big card shows its readable faces: the card's own text is
 * artwork that ignores the font scale (so the lift can scale the card as one piece), which is too
 * small to read for anyone who has asked for large text.
 */
internal object ReadableCard {
    const val LARGE_TEXT_SCALE = 1.3f
}

/** Whether the user has asked for large text (see [ReadableCard.LARGE_TEXT_SCALE]). */
@Composable
internal fun largeText(): Boolean = LocalDensity.current.fontScale >= ReadableCard.LARGE_TEXT_SCALE

/** Type sizes in sp, so they follow the system font scale. */
private object Readable {
    val Title = style(16.sp, FontWeight.Black)
    val Year = style(28.sp, FontWeight.Black)
    val Body = style(13.sp, FontWeight.Normal)
    val Strong = style(13.sp, FontWeight.Black)
    val Stat = style(20.sp, FontWeight.Black)
    val Label = style(10.sp, FontWeight.Black)
    val Split = style(8.sp, FontWeight.Normal).copy(lineHeight = 9.sp)
    val Gap = 6.dp
    val Margin = 7.dp
    val Side = 4.dp
    val StatGap = 14.dp

    /** The front's photo band: enough for a face, and room left for the name and numbers at font scale 2. */
    val PhotoHeight = 48.dp

    private fun style(
        size: TextUnit,
        weight: FontWeight,
    ) = TextStyle(fontFamily = TableTokens.CardFont, fontSize = size, lineHeight = size * 1.25f, fontWeight = weight)
}

/**
 * The front for large text (task 429): the photo, with its credit, in a band across the top, and
 * under it the facts as text that follows the font scale. What a glance at the card is for comes
 * first and stays in view at font scale 2: the name and the club-career numbers. The current club,
 * positions and countries, the born line and the height follow, scrolling inside the card's
 * margin, so no line sits on the card's edge.
 */
@Composable
internal fun ReadableFront(
    athlete: Athlete,
    sport: SportConfig?,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(TableTokens.FoilBrush, BigCardShape)
            .padding(5.dp)
            .background(TableTokens.StockBrush, BigCardShape)
            .padding(Readable.Margin),
    ) {
        PhotoPanel(athlete, sport?.name, height = Readable.PhotoHeight)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Readable.Side),
        ) {
            Text(
                athlete.name,
                Modifier.padding(top = Readable.Gap).semantics { heading() },
                style = Readable.Title,
                color = TableTokens.CardInk,
            )
            ReadableTotals(cardStats(athlete, sport), athlete.allCompetitions)
            ReadableNow(athlete)
            val places =
                athlete.positions.map { position -> position.replaceFirstChar { it.titlecase() } } +
                    athlete.countries
            joined(places)?.let { Line(it, CardColors.PitchGreen, Readable.Strong) }
            bornText(athlete)?.let { Line(it, TableTokens.CardInkSecondary) }
            athlete.heightCm?.let { Line(stringResource(Res.string.card_height, it), TableTokens.CardInkSecondary) }
        }
    }
}

/** The club-career numbers, big, each read as one ("682, APPS"), then "club career". */
@Composable
private fun ReadableTotals(
    stats: List<CareerStat>,
    allCompetitions: AllCompetitions?,
) {
    if (stats.isEmpty()) return
    Row(
        Modifier.padding(top = Readable.Gap),
        horizontalArrangement = Arrangement.spacedBy(Readable.StatGap),
    ) {
        stats.forEach { stat ->
            val description = careerDescription(stat)
            Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = description }) {
                Text(stat.career.toString(), style = Readable.Stat, color = CardColors.PitchGreen)
                Text(stat.key.label.uppercase(), style = Readable.Label, color = TableTokens.CardInkSecondary)
                splitParts(stat).forEach { Text(it, style = Readable.Split, color = TableTokens.CardInkSecondary) }
            }
        }
    }
    Text(
        stringResource(Res.string.card_career_note),
        style = Readable.Split.copy(fontStyle = FontStyle.Italic),
        color = TableTokens.CardInkSecondary,
    )
    if (allCompetitions != null) {
        val description = allCompetitionsDescription(allCompetitions)
        val detail = allCompetitionsDetail(allCompetitions)
        Column(Modifier.clearAndSetSemantics { contentDescription = description }) {
            Text(
                stringResource(Res.string.card_all_competitions, allCompetitions.goals),
                style = Readable.Split.copy(fontWeight = FontWeight.Bold),
                color = CardColors.PitchGreen,
            )
            if (detail != null) {
                Text(detail, style = Readable.Split, color = TableTokens.CardInkSecondary)
            }
        }
    }
}

/** "Now · Inter Miami CF", "since 15 Jul 2023"; nothing without a current club. */
@Composable
private fun ReadableNow(athlete: Athlete) {
    val club = currentClub(athlete) ?: return
    val start = club.start ?: return
    Line(stringResource(Res.string.card_now, club.teamName), TableTokens.CardInk, Readable.Strong)
    Text(
        stringResource(Res.string.card_since, formatDate(start, currentLocale())),
        style = Readable.Body,
        color = TableTokens.CardInkSecondary,
    )
}

/** The year face's facts as text that follows the font scale, every award listed. */
@Composable
internal fun ReadableYear(
    name: String,
    year: Int,
    face: YearFace,
    sport: SportConfig?,
    ageKnown: Boolean,
) {
    ReadableFrame(
        Modifier
            .background(
                // No pitch green at the top: amber text must be readable wherever the scroll puts it.
                Brush.verticalGradient(listOf(CardColors.DeepGreen, CardColors.NightGreen)),
                BigCardShape,
            ).border(2.dp, TableTokens.FoilBright, BigCardShape),
    ) {
        Text(year.toString(), Modifier.semantics { heading() }, style = Readable.Year, color = TableTokens.FoilBright)
        Text(name, style = Readable.Title, color = CardColors.PaleInk)
        if (ageKnown) {
            Text(
                stringResource(Res.string.card_age_turned, face.ageTurned),
                style = Readable.Body,
                color = CardColors.MintInk,
            )
        }
        val statKeys = sport?.teamStatKeys.orEmpty()
        face.clubSpell?.let { SpellLines(it, statKeys, wholeSpell = true) }
        face.nationalSpell?.let { SpellLines(it, statKeys, wholeSpell = false) }
        if (face.awards.isNotEmpty()) {
            Line(
                stringResource(
                    Res.string.card_awards_count,
                    stringResource(Res.string.card_awards_in, year),
                    face.awards.size,
                ),
                TableTokens.FoilBright,
                Readable.Strong,
            )
            face.awards.forEach { Text(it.name, style = Readable.Body, color = CardColors.PaleInk) }
        }
    }
}

@Composable
private fun SpellLines(
    spell: YearFaceSpell,
    statKeys: List<StatKey>,
    wholeSpell: Boolean,
) {
    Line(spell.teamName, CardColors.PaleInk, Readable.Strong)
    val stats = statLine(statKeys.mapNotNull { key -> spell.stats[key.key]?.let { key to it } })
    val years = spellYears(spell)
    val detail =
        when {
            stats == null -> {
                years
            }

            wholeSpell -> {
                stringResource(
                    Res.string.card_join,
                    stringResource(Res.string.card_whole_spell, years),
                    stats,
                )
            }

            else -> {
                stringResource(Res.string.card_join, years, stats)
            }
        }
    Text(detail, style = Readable.Body, color = CardColors.MintInk)
}

/** "853 apps · 704 goals", or null with no numbers. */
@Composable
private fun statLine(stats: List<Pair<StatKey, Int>>): String? =
    joined(
        stats.map { (key, value) ->
            stringResource(Res.string.card_stat_inline, value, key.label.lowercase())
        },
    )

@Composable
private fun ReadableFrame(
    frame: Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        frame
            .fillMaxSize()
            // The margin is outside the scroll, so a line never sits on the card's edge (task 429).
            .padding(12.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        content()
    }
}

@Composable
private fun Line(
    text: String,
    color: Color,
    style: TextStyle = Readable.Body,
) {
    Text(text, Modifier.padding(top = Readable.Gap), style = style, color = color)
}
