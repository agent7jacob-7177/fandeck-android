package com.code7.fandeck.ui.card

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.StatKey
import com.code7.fandeck.domain.YearFace
import com.code7.fandeck.domain.YearFaceSpell
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.card_age_turned
import com.code7.fandeck.resources.card_awards_fewer
import com.code7.fandeck.resources.card_awards_in
import com.code7.fandeck.resources.card_awards_more
import com.code7.fandeck.resources.card_awards_more_action
import com.code7.fandeck.resources.card_stat_inline
import com.code7.fandeck.resources.card_whole_spell
import com.code7.fandeck.resources.card_years_open
import com.code7.fandeck.resources.card_years_range
import com.code7.fandeck.ui.theme.SportStyle
import com.code7.fandeck.ui.theme.TableTokens
import org.jetbrains.compose.resources.stringResource

private object Year {
    /** Awards listed by name before "+n more" (`.ya`). */
    const val AWARDS_SHOWN = 5
    const val RULE_ALPHA = 0.35f
    const val STAR_VIEWPORT = 24f
    const val GRADIENT_MID = 0.4f
    const val ACCENT_TOP_SHADE = 0.2f
    const val ACCENT_BOTTOM_SHADE = 0.6f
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
    style: SportStyle? = null,
    modifier: Modifier = Modifier,
) {
    // A sport without per-team numbers (tennis, cricket...) takes its accent colour and its tag;
    // soccer keeps the green face as it was.
    val own = style?.takeIf { sport != null && sport.teamStatKeys.isEmpty() }
    val brush =
        if (own == null) {
            Brush.verticalGradient(
                0f to CardColors.PitchGreen,
                Year.GRADIENT_MID to CardColors.DeepGreen,
                1f to CardColors.NightGreen,
            )
        } else {
            Brush.verticalGradient(
                0f to lerp(own.accent, Color.Black, Year.ACCENT_TOP_SHADE),
                1f to lerp(own.accent, Color.Black, Year.ACCENT_BOTTOM_SHADE),
            )
        }
    Column(
        modifier
            .fillMaxSize()
            .background(brush, BigCardShape)
            .border(2.dp, TableTokens.FoilBright, BigCardShape)
            .padding(12.dp),
    ) {
        if (own != null) SportTag(own, Modifier.padding(bottom = 4.dp))
        Header(name, year, face.ageTurned.takeIf { ageKnown })
        val statKeys = sport?.teamStatKeys.orEmpty()
        face.clubSpell?.let { Club(it, statKeys) }
        face.nationalSpell?.let { National(it, statKeys) }
        if (face.awards.isNotEmpty()) {
            // Takes what is left of the card and scrolls once every award is shown.
            Awards(
                year,
                face.awards.map { it.name },
                Modifier.weight(1f, fill = false),
                bold = own != null,
                rule = own == null || face.clubSpell != null || face.nationalSpell != null,
            )
        }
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
                text = name.uppercase(),
                style = bigCardText(9.5.dp, FontWeight.Black),
                color = CardColors.PaleInk,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (age != null) {
                Text(
                    text = stringResource(Res.string.card_age_turned, age),
                    style = bigCardText(8.dp),
                    // Mint, not DimInk: DimInk is under 4.5:1 on the top of the green.
                    color = CardColors.MintInk,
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
internal fun spellYears(spell: YearFaceSpell): String {
    val end = spell.endYear
    return when (end) {
        null -> stringResource(Res.string.card_years_open, spell.startYear)
        spell.startYear -> spell.startYear.toString()
        else -> stringResource(Res.string.card_years_range, spell.startYear, end)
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
        val years = spellYears(spell)
        Text(
            // "Whole spell" warns that the numbers are not the year's own, so it needs numbers.
            text = if (stats.isEmpty()) years else stringResource(Res.string.card_whole_spell, years),
            style = bigCardText(7.6.dp).copy(fontFamily = FontFamily.Monospace),
            color = CardColors.MintInk,
        )
        if (stats.isNotEmpty()) {
            Row(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                stats.forEach { (key, value) ->
                    // Read as one: "520, APPS".
                    Column(Modifier.semantics(mergeDescendants = true) {}) {
                        Text(
                            text = value.toString(),
                            style = bigCardText(22.dp, FontWeight.Black),
                            color = Color.White,
                        )
                        Text(
                            text = key.label.uppercase(),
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
    val parts = mutableListOf(spellYears(spell))
    for (key in statKeys) {
        val value = spell.stats[key.key] ?: continue
        parts += stringResource(Res.string.card_stat_inline, value, statLabel(key.label, value).lowercase())
    }
    Column(Modifier.padding(top = 6.dp)) {
        OneLine(spell.teamName, 8.4.dp, CardColors.PaleInk, FontWeight.Black)
        OneLine(joined(parts).orEmpty(), 8.dp, CardColors.DimInk)
    }
}

/**
 * The awards dated [year]: the first few by name, then "+n more", which shows them all (the list
 * then scrolls inside the card) and turns into "Show fewer".
 */
@Composable
private fun Awards(
    year: Int,
    names: List<String>,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
    rule: Boolean = true,
) {
    var expanded by remember(year, names) { mutableStateOf(false) }
    Column(modifier.verticalScroll(rememberScrollState())) {
        if (rule) Rule(Modifier.padding(top = 7.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(Res.string.card_awards_in, year).uppercase(),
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
        val shown = if (expanded) names else names.take(Year.AWARDS_SHOWN)
        shown.forEach { name ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Star(8.dp)
                OneLine(name, 8.3.dp, CardColors.PaleInk, if (bold) FontWeight.Black else FontWeight.Normal)
            }
        }
        if (names.size > Year.AWARDS_SHOWN) {
            val more = stringResource(Res.string.card_awards_more_action)
            Text(
                text =
                    if (expanded) {
                        stringResource(Res.string.card_awards_fewer)
                    } else {
                        stringResource(Res.string.card_awards_more, names.size - Year.AWARDS_SHOWN)
                    },
                modifier =
                    Modifier
                        // The touch target grows to 48dp round this short line (Compose's minimum touch size).
                        .clickable(onClickLabel = more.takeUnless { expanded }, role = Role.Button) {
                            expanded = !expanded
                        }.padding(start = 13.dp, top = 2.dp, end = 8.dp, bottom = 2.dp),
                style = bigCardText(8.3.dp, FontWeight.Black),
                color = CardColors.MintInk,
            )
        }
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
