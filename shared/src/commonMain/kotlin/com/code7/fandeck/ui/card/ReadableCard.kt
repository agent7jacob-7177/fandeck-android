@file:Suppress("TooManyFunctions") // one small composable per part of the readable card keeps each function short

package com.code7.fandeck.ui.card

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.code7.fandeck.data.model.AllCompetitions
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.StatKey
import com.code7.fandeck.domain.CardMarks
import com.code7.fandeck.domain.CareerTotal
import com.code7.fandeck.domain.MarkedNumber
import com.code7.fandeck.domain.SportCardStats
import com.code7.fandeck.domain.SportHero
import com.code7.fandeck.domain.SportStatPart
import com.code7.fandeck.domain.SportTile
import com.code7.fandeck.domain.YearFace
import com.code7.fandeck.domain.YearFaceSpell
import com.code7.fandeck.domain.careerTotals
import com.code7.fandeck.domain.sportCardStats
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.card_age_turned
import com.code7.fandeck.resources.card_awards_count
import com.code7.fandeck.resources.card_awards_in
import com.code7.fandeck.resources.card_height
import com.code7.fandeck.resources.card_join
import com.code7.fandeck.resources.card_now
import com.code7.fandeck.resources.card_since
import com.code7.fandeck.resources.card_stat_description
import com.code7.fandeck.resources.card_stat_inline
import com.code7.fandeck.resources.card_stat_part
import com.code7.fandeck.resources.card_total_no_cups
import com.code7.fandeck.resources.card_whole_spell
import com.code7.fandeck.resources.card_world_ranking
import com.code7.fandeck.ui.theme.TableTokens
import com.code7.fandeck.ui.theme.sportStyle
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
    val TileGap = 2.dp
    val Margin = 7.dp
    val Side = 4.dp
    val StatGap = 14.dp
    val BarHeight = 6.dp
    val BarPadding = 3.dp
    val BarSegmentGap = 1.dp

    /** The front's photo band: enough for a face, and room left for the name and the goals at font scale 2. */
    val PhotoHeight = 48.dp

    private fun style(
        size: TextUnit,
        weight: FontWeight,
    ) = TextStyle(fontFamily = TableTokens.CardFont, fontSize = size, lineHeight = size * 1.25f, fontWeight = weight)
}

/**
 * The front for large text (task 429): the photo, with its credit, in a band across the top, and
 * under it the facts as text that follows the font scale. What a glance at the card is for comes
 * first and stays in view at font scale 2: the name and the goals. The appearances, the current club,
 * positions and countries, the born line and the height follow, scrolling inside the card's
 * margin, so no line sits on the card's edge.
 */
@Composable
internal fun ReadableFront(
    athlete: Athlete,
    sport: SportConfig?,
    marks: CardMarks = CardMarks.None,
    reduceMotion: Boolean = false,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(TableTokens.FoilBrush, BigCardShape)
            .padding(5.dp)
            .background(TableTokens.StockBrush, BigCardShape)
            .padding(Readable.Margin),
    ) {
        PhotoPanel(athlete, height = Readable.PhotoHeight)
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
            // Only a sport with card profiles gets the numbers of its profile; soccer keeps its career totals.
            if (sport?.cardProfiles.isNullOrEmpty()) {
                ReadableTotals(careerTotals(athlete, sport), athlete.allCompetitions, marks, reduceMotion)
                ReadableNow(athlete)
            } else {
                val stats = remember(athlete, sport) { sportCardStats(athlete, sport) }
                val accent = sportStyle(athlete.sport)?.accent ?: CardColors.PitchGreen
                stats?.let { ReadableSportStats(it, accent, marks, reduceMotion) }
                ReadableNow(athlete, stats?.covers)
            }
            val places =
                athlete.positions.map { position -> position.replaceFirstChar { it.titlecase() } } +
                    athlete.countries
            joined(places)?.let { Line(it, CardColors.PitchGreen, Readable.Strong) }
            bornText(athlete)?.let { Line(it, TableTokens.CardInkSecondary) }
            athlete.heightCm?.let { Line(stringResource(Res.string.card_height, it), TableTokens.CardInkSecondary) }
        }
    }
}

/** Hero numbers (with optional split bar and parts) followed by tiles for a sport with card profiles. */
@Composable
private fun ReadableSportStats(
    stats: SportCardStats,
    accent: Color,
    marks: CardMarks,
    reduceMotion: Boolean,
) {
    stats.hero.forEachIndexed { index, hero -> ReadableSportHero(hero, accent, marks.hero(index), reduceMotion) }
    stats.tiles.forEachIndexed { index, tile ->
        ReadableSportTile(
            tile,
            topPadding = if (index == 0) Readable.Gap else Readable.TileGap,
            mark = marks.tile(index),
            reduceMotion = reduceMotion,
        )
    }
}

@Composable
private fun ReadableSportHero(
    hero: SportHero,
    accent: Color,
    mark: MarkedNumber?,
    reduceMotion: Boolean,
) {
    val label = statLabel(hero.label, hero.value)
    val partTexts = hero.parts.map { stringResource(Res.string.card_stat_part, it.label, it.value) }
    val description =
        if (partTexts.isEmpty()) {
            stringResource(Res.string.card_stat_description, label, hero.value)
        } else {
            "${hero.value} $label: ${partTexts.joinToString(", ")}"
        }
    Marked(mark != null, mark?.rise, reduceMotion, Modifier.padding(top = Readable.Gap)) {
        Column(Modifier.clearAndSetSemantics { contentDescription = description }) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    hero.value,
                    Modifier.alignByBaseline(),
                    style = Readable.Stat,
                    color = accent,
                )
                Text(
                    label.uppercase(),
                    Modifier.alignByBaseline(),
                    style = Readable.Label,
                    color = TableTokens.CardInk,
                )
            }
            if (hero.parts.isNotEmpty()) {
                SportPartsBar(
                    hero.parts,
                    accent,
                    Modifier.padding(vertical = Readable.BarPadding).height(Readable.BarHeight),
                )
                partTexts.forEach {
                    Text(it, style = Readable.Split, color = TableTokens.CardInkSecondary)
                }
            }
        }
    }
}

@Composable
private fun SportPartsBar(
    parts: List<SportStatPart>,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val colors = listOf(accent, CardColors.CupAmber, CardColors.CountryGreen, CardColors.SlateGrey)
    val weights =
        parts
            .mapIndexed { index, part -> partWeight(part) to colors[index % colors.size] }
            .filter { it.first > 0f }
    if (weights.isEmpty()) return
    Row(
        modifier.fillMaxWidth().clip(CircleShape),
        horizontalArrangement = Arrangement.spacedBy(Readable.BarSegmentGap),
    ) {
        weights.forEach { (weight, color) ->
            Box(Modifier.weight(weight).fillMaxHeight().background(color))
        }
    }
}

private fun partWeight(part: SportStatPart): Float = part.value.replace(",", "").toFloatOrNull() ?: 0f

@Composable
private fun ReadableSportTile(
    tile: SportTile,
    topPadding: Dp,
    mark: MarkedNumber?,
    reduceMotion: Boolean,
) {
    val text = stringResource(Res.string.card_stat_description, statLabel(tile.label, tile.value), tile.value)
    val valueStart = text.lastIndexOf(tile.value)
    val annotated =
        buildAnnotatedString {
            append(text)
            if (valueStart >= 0) {
                addStyle(
                    SpanStyle(fontWeight = FontWeight.Black, color = TableTokens.CardInk),
                    valueStart,
                    valueStart + tile.value.length,
                )
            }
        }
    Marked(mark != null, mark?.rise, reduceMotion, Modifier.padding(top = topPadding)) {
        Text(
            text = annotated,
            style = Readable.Body,
            color = TableTokens.CardInkSecondary,
        )
    }
}

/** Goals, then appearances: the total, its bar and one line per part, each total read as one. */
@Composable
private fun ReadableTotals(
    totals: List<CareerTotal>,
    allCompetitions: AllCompetitions?,
    marks: CardMarks,
    reduceMotion: Boolean,
) {
    if (totals.isEmpty()) return
    totals.forEach { total ->
        val description = totalDescription(total)
        val mark = marks.total(total.key.key)
        Marked(mark != null, mark?.rise, reduceMotion, Modifier.padding(top = Readable.Gap)) {
            Column(Modifier.clearAndSetSemantics { contentDescription = description }) {
                // The label drops under the number when both don't fit on a line.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        grouped(total.total),
                        Modifier.alignByBaseline(),
                        style = Readable.Stat,
                        color = CardColors.PitchGreen,
                    )
                    Text(
                        statLabel(total.key.label, total.total).uppercase(),
                        Modifier.alignByBaseline(),
                        style = Readable.Label,
                        color = TableTokens.CardInk,
                    )
                }
                PartsBar(parts(total), Modifier.padding(vertical = 3.dp).height(6.dp))
                parts(total).forEach {
                    Text(partText(it), style = Readable.Split, color = TableTokens.CardInkSecondary)
                }
            }
        }
    }
    val note =
        if (totals.any { it.cups == null }) {
            stringResource(Res.string.card_total_no_cups)
        } else {
            allCompetitions?.let { totalSource(it) }
        }
    note?.let {
        Text(it, style = Readable.Split.copy(fontStyle = FontStyle.Italic), color = TableTokens.CardInkSecondary)
    }
}

/** "Now · Inter Miami CF", "since 15 Jul 2023", a tennis player's world ranking instead, and the [covers] line. */
@Composable
private fun ReadableNow(
    athlete: Athlete,
    covers: String? = null,
) {
    val club = currentClub(athlete)
    val start = club?.start
    val ranking = currentRanking(athlete)
    val hasClub = club != null && start != null
    if (ranking != null) {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Line(stringResource(Res.string.card_world_ranking, ranking.rank), TableTokens.CardInk, Readable.Strong)
            ranking.asOf?.let {
                Text(formatDate(it, currentLocale()), style = Readable.Body, color = TableTokens.CardInkSecondary)
            }
        }
    } else if (hasClub) {
        Line(stringResource(Res.string.card_now, club.teamName), TableTokens.CardInk, Readable.Strong)
        Text(
            stringResource(Res.string.card_since, formatDate(start, currentLocale())),
            style = Readable.Body,
            color = TableTokens.CardInkSecondary,
        )
    }
    covers?.let {
        Text(
            it,
            Modifier.padding(top = if (ranking != null || hasClub) Readable.TileGap else Readable.Gap),
            style = Readable.Body,
            color = TableTokens.CardInkSecondary,
        )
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
            stringResource(Res.string.card_stat_inline, value, statLabel(key.label, value).lowercase())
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
