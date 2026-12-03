package com.code7.fandeck.ui.card

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.code7.fandeck.R
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.StatKey
import com.code7.fandeck.domain.YearFace
import com.code7.fandeck.domain.YearFaceSpell
import com.code7.fandeck.ui.theme.TableTokens
import java.util.Locale

private object Year {
    /** Awards listed by name before "+n more" (`.ya`). */
    const val AWARDS_SHOWN = 5
    const val RULE_ALPHA = 0.35f
    const val STAR_VIEWPORT = 24f
    const val GRADIENT_MID = 0.4f
}

private val StarPath by lazy {
    PathParser()
        .parsePathString(
            "M12 2.5l2.9 6 6.6.8-4.9 4.6 1.3 6.6L12 17.3l-5.9 3.2 1.3-6.6L2.5 9.3l6.6-.8z",
        ).toPath()
}

/**
 * The face of the big card for one [year] (`.yf`), built from the [face] model.
 * [ageKnown] is false when there is no birth date, so no age is claimed.
 */
@Composable
internal fun YearFaceCard(
    name: String,
    year: Int,
    face: YearFace,
    sport: SportConfig?,
    ageKnown: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to CardColors.PitchGreen,
                    Year.GRADIENT_MID to CardColors.DeepGreen,
                    1f to CardColors.NightGreen,
                ),
                BigCardShape,
            ).border(2.dp, TableTokens.FoilBright, BigCardShape)
            .padding(12.dp),
    ) {
        Header(name, year, face.ageTurned.takeIf { ageKnown })
        val statKeys = sport?.teamStatKeys.orEmpty()
        face.clubSpell?.let { Club(it, statKeys) }
        face.nationalSpell?.let { National(it, statKeys) }
        if (face.awards.isNotEmpty()) Awards(year, face.awards.map { it.name })
    }
}

@Composable
private fun Header(
    name: String,
    year: Int,
    age: Int?,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = year.toString(),
            style = bigCardText(40.dp, FontWeight.Black),
            color = TableTokens.FoilBright,
        )
        Column {
            Text(
                text = name.uppercase(Locale.ROOT),
                style = bigCardText(9.5.dp, FontWeight.Black),
                color = CardColors.PaleInk,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (age != null) {
                Text(
                    text = stringResource(R.string.card_age_turned, age),
                    style = bigCardText(8.dp),
                    color = CardColors.DimInk,
                )
            }
        }
    }
    Rule(Modifier.padding(top = 7.dp))
}

@Composable
private fun Rule(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(TableTokens.FoilBright.copy(alpha = Year.RULE_ALPHA)))
}

@Composable
private fun years(spell: YearFaceSpell): String {
    val end = spell.endYear
    return when (end) {
        null -> stringResource(R.string.card_years_open, spell.startYear)
        spell.startYear -> spell.startYear.toString()
        else -> stringResource(R.string.card_years_range, spell.startYear, end)
    }
}

/** The club spell, with whole-spell numbers in large type when the sport has them. */
@Composable
private fun Club(
    spell: YearFaceSpell,
    statKeys: List<StatKey>,
) {
    val stats = statKeys.mapNotNull { key -> spell.stats[key.key]?.let { key to it } }
    Column(Modifier.padding(top = 7.dp)) {
        OneLine(spell.teamName, 13.dp, CardColors.PaleInk, FontWeight.Black)
        val years = years(spell)
        Text(
            // "Whole spell" warns that the numbers are not the year's own, so it needs numbers.
            text = if (stats.isEmpty()) years else stringResource(R.string.card_whole_spell, years),
            style = bigCardText(7.6.dp).copy(fontFamily = FontFamily.Monospace),
            color = CardColors.MintInk,
        )
        if (stats.isNotEmpty()) {
            Row(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                stats.forEach { (key, value) ->
                    Column {
                        Text(
                            text = value.toString(),
                            style = bigCardText(22.dp, FontWeight.Black),
                            color = Color.White,
                        )
                        Text(
                            text = key.label.uppercase(Locale.ROOT),
                            style = bigCardText(6.8.dp, FontWeight.Black, spacing = 0.8.dp),
                            color = CardColors.DimInk,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun National(
    spell: YearFaceSpell,
    statKeys: List<StatKey>,
) {
    val parts = mutableListOf(years(spell))
    for (key in statKeys) {
        val value = spell.stats[key.key] ?: continue
        parts += stringResource(R.string.card_stat_inline, value, key.label.lowercase(Locale.ROOT))
    }
    Column(Modifier.padding(top = 6.dp)) {
        OneLine(spell.teamName, 8.4.dp, CardColors.PaleInk, FontWeight.Black)
        OneLine(joined(parts).orEmpty(), 8.dp, CardColors.DimInk)
    }
}

@Composable
private fun Awards(
    year: Int,
    names: List<String>,
) {
    Rule(Modifier.padding(top = 7.dp))
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.card_awards_in, year).uppercase(Locale.ROOT),
            style = bigCardText(7.4.dp, FontWeight.Black, spacing = 0.9.dp),
            color = TableTokens.FoilBright,
        )
        Text(
            text = names.size.toString(),
            modifier =
                Modifier
                    .background(TableTokens.FoilBright, RoundedCornerShape(7.dp))
                    .padding(horizontal = 5.dp),
            style = bigCardText(7.4.dp, FontWeight.Black),
            color = TableTokens.WildcardInk,
        )
    }
    names.take(Year.AWARDS_SHOWN).forEach { name ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Star(8.dp)
            OneLine(name, 8.3.dp, CardColors.PaleInk)
        }
    }
    if (names.size > Year.AWARDS_SHOWN) {
        Text(
            text = stringResource(R.string.card_awards_more, names.size - Year.AWARDS_SHOWN),
            modifier = Modifier.padding(start = 13.dp),
            style = bigCardText(8.3.dp, FontWeight.Black),
            color = CardColors.MintInk,
        )
    }
}

@Composable
private fun Star(size: Dp) {
    Canvas(Modifier.size(size)) {
        scale(this.size.width / Year.STAR_VIEWPORT, pivot = Offset.Zero) {
            drawPath(StarPath, TableTokens.FoilBright)
        }
    }
}

@Composable
private fun OneLine(
    text: String,
    size: Dp,
    color: Color,
    weight: FontWeight = FontWeight.Normal,
) {
    Text(
        text = text,
        style = bigCardText(size, weight),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
