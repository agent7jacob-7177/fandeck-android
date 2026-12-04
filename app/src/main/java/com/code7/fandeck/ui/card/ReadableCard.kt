package com.code7.fandeck.ui.card

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.code7.fandeck.R
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.StatKey
import com.code7.fandeck.domain.YearFace
import com.code7.fandeck.domain.YearFaceSpell
import com.code7.fandeck.domain.cardStats
import com.code7.fandeck.ui.theme.TableTokens
import java.util.Locale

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
    val Gap = 6.dp

    private fun style(
        size: TextUnit,
        weight: FontWeight,
    ) = TextStyle(fontFamily = TableTokens.CardFont, fontSize = size, lineHeight = size * 1.25f, fontWeight = weight)
}

/**
 * The front's facts as text that follows the font scale, in the card's frame, scrolling when they
 * do not fit. No photo, so no credit line.
 */
@Composable
internal fun ReadableFront(
    athlete: Athlete,
    sport: SportConfig?,
) {
    ReadableFrame(
        Modifier
            .background(TableTokens.FoilBrush, BigCardShape)
            .padding(5.dp)
            .background(TableTokens.StockBrush, BigCardShape),
    ) {
        Text(
            athlete.name,
            Modifier.semantics { heading() },
            style = Readable.Title,
            color = TableTokens.CardInk,
        )
        val places =
            athlete.positions.map { position -> position.replaceFirstChar { it.titlecase(Locale.ROOT) } } +
                athlete.countries
        joined(places)?.let { Line(it, CardColors.PitchGreen, Readable.Strong) }
        bornLine(athlete)?.let { Line(it, TableTokens.CardInkSecondary) }
        sport?.name?.let { Line(it, TableTokens.CardInkSecondary) }
        val totals = statLine(cardStats(athlete, sport))
        if (totals != null) Line(stringResource(R.string.card_club_career_totals, totals), TableTokens.CardInk)
        val club = currentClub(athlete)
        val start = club?.start
        if (club != null && start != null) {
            Line(stringResource(R.string.card_now, club.teamName), TableTokens.CardInk, Readable.Strong)
            Text(
                stringResource(R.string.card_since, formatDate(start, currentLocale())),
                style = Readable.Body,
                color = TableTokens.CardInkSecondary,
            )
        }
    }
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
                stringResource(R.string.card_age_turned, face.ageTurned),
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
                    R.string.card_awards_count,
                    stringResource(R.string.card_awards_in, year),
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
            stats == null -> years
            wholeSpell -> stringResource(R.string.card_join, stringResource(R.string.card_whole_spell, years), stats)
            else -> stringResource(R.string.card_join, years, stats)
        }
    Text(detail, style = Readable.Body, color = CardColors.MintInk)
}

/** "853 apps · 704 goals", or null with no numbers. */
@Composable
private fun statLine(stats: List<Pair<StatKey, Int>>): String? =
    joined(
        stats.map { (key, value) ->
            stringResource(R.string.card_stat_inline, value, key.label.lowercase(Locale.ROOT))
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
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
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
