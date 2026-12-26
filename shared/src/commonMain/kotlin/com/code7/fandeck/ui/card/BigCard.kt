@file:Suppress("TooManyFunctions") // one small composable per part of the card keeps each function short

package com.code7.fandeck.ui.card

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.Photo
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.domain.CardMarks
import com.code7.fandeck.domain.CareerTotal
import com.code7.fandeck.domain.MarkedNumber
import com.code7.fandeck.domain.SportCardStats
import com.code7.fandeck.domain.SportHero
import com.code7.fandeck.domain.SportStatPart
import com.code7.fandeck.domain.careerTotals
import com.code7.fandeck.domain.sportCardStats
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.domain.yearFace
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.card_born_date
import com.code7.fandeck.resources.card_born_date_place
import com.code7.fandeck.resources.card_born_place
import com.code7.fandeck.resources.card_height
import com.code7.fandeck.resources.card_join
import com.code7.fandeck.resources.card_licence_open
import com.code7.fandeck.resources.card_now
import com.code7.fandeck.resources.card_photo_by
import com.code7.fandeck.resources.card_photo_description
import com.code7.fandeck.resources.card_photo_open
import com.code7.fandeck.resources.card_photo_separator
import com.code7.fandeck.resources.card_since
import com.code7.fandeck.resources.card_stat_description
import com.code7.fandeck.resources.card_stat_part
import com.code7.fandeck.resources.card_total_no_cups
import com.code7.fandeck.resources.card_world_ranking
import com.code7.fandeck.ui.table.initials
import com.code7.fandeck.ui.theme.SportStyle
import com.code7.fandeck.ui.theme.TableTokens
import com.code7.fandeck.ui.theme.rememberReduceMotion
import com.code7.fandeck.ui.theme.sportStyle
import com.code7.fandeck.ui.theme.tableShadow
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Theme.kt colours that the mockup keeps the same in both themes, so MaterialTheme can't supply them. */
internal object CardColors {
    val PitchGreen = Color(0xFF0B6B4B) // light primary
    val DeepGreen = Color(0xFF005138) // dark primaryContainer
    val NightGreen = Color(0xFF003826) // dark onPrimary
    val MintInk = Color(0xFFB5F2D3) // dark onPrimaryContainer
    val PaleInk = Color(0xFFE0E4DF) // dark onSurface
    val DimInk = Color(0xFFC0C9C1) // dark onSurfaceVariant

    // Parts of a career total: both at least 3:1 on the card stock.
    val CupAmber = Color(0xFFB4720A)
    val CountryGreen = Color(0xFF4F8F74)

    // Fourth part of a split number (the US Open of a tennis card) and the fill of a small number.
    val SlateGrey = Color(0xFF6B7280)
    val TileFill = Color(0xFFE4EBE5)
}

/** Size of the card at rest (`.bigcard`). The lift scales the whole card. */
object BigCardSize {
    val Width = 206.dp
    val Height = 292.dp
}

internal val BigCardShape = RoundedCornerShape(14.dp)

/** Sizes and timings from `.bf` and `@keyframes turn` in `main.html`; CSS px are dp. */
internal object Front {
    const val FLIP_MILLIS = 1000
    const val CROSSFADE_MILLIS = 300
    const val HALF_TURN = 180f
    const val QUARTER_TURN = 90f
    const val FLIP_SWELL = 0.06f
    const val CAMERA_DISTANCE = 12f
    const val DARK_LUMINANCE = 0.5f
    const val CREDIT_SCRIM_ALPHA = 0.7f

    /** The credit's fade is at full strength from here down, behind the text. */
    const val CREDIT_FADE_END = 0.45f
    val FoilPadding = 7.dp
    val StockInset = 5.dp
    val StockShape = RoundedCornerShape(10.dp)
    val SportLine = 4.dp
    val PhotoHeight = 150.dp
    val PhotoShape = RoundedCornerShape(8.dp)
    val TagShape = RoundedCornerShape(8.dp)
    val TagOffset = 5.dp
    val TagBorder = 1.dp
    val TagBorderColor = Color(0x99FFFFFF)
    val TagIconSize = 10.dp
    val TagIconGap = 4.dp
    val TagPaddingStart = 5.dp
    val TagPaddingEnd = 7.dp
    val TagPaddingVertical = 3.dp
    val TagTextSize = 7.4.dp
    val TagTextSpacing = 0.7.dp
    val TouchTarget = 48.dp
    val FlipEasing = CubicBezierEasing(0.4f, 0.1f, 0.2f, 1f)

    /** `background-position: 50% 14%`. */
    val PhotoAlignment = BiasAlignment(horizontalBias = 0f, verticalBias = -0.72f)
}

/**
 * The maximised card (`.bigcard`). It shows the front while [year] is null and turns to that year's
 * face otherwise; with [reduceMotion] the two faces crossfade instead of turning.
 *
 * Like the table card, its text is artwork and ignores the system font scale, so that the lift can
 * scale the card as one piece. From [ReadableCard.LARGE_TEXT_SCALE] on, each face is shown as scrolling text
 * that follows the font scale instead. Only the visible face is composed, so TalkBack never reads
 * the other.
 */
@Composable
fun BigCard(
    athlete: Athlete,
    sport: SportConfig?,
    year: Int?,
    modifier: Modifier = Modifier,
    elevation: Dp = TableTokens.RestElevation,
    reduceMotion: Boolean = rememberReduceMotion(),
    marks: CardMarks = CardMarks.None,
) {
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < Front.DARK_LUMINANCE
    val shadow = Modifier.tableShadow(elevation, TableTokens.surface(darkTheme).cardShadow, BigCardShape)
    val card = Modifier.size(BigCardSize.Width, BigCardSize.Height)

    // With large text asked for, each face is shown as text that follows the font scale instead.
    val readable = largeText()

    @Composable
    fun Face(shownYear: Int?) {
        when {
            shownYear == null && readable -> {
                ReadableFront(athlete, sport, marks, reduceMotion)
            }

            shownYear == null -> {
                CardFront(athlete, sport, marks, reduceMotion)
            }

            else -> {
                val face = remember(athlete, sport, shownYear) { yearFace(athlete, sport, shownYear) }
                if (readable) {
                    ReadableYear(athlete.name, shownYear, face, sport, athlete.birthDate != null)
                } else {
                    YearFaceCard(
                        athlete.name,
                        shownYear,
                        face,
                        sport,
                        athlete.birthDate != null,
                        sportStyle(athlete.sport),
                    )
                }
            }
        }
    }

    if (reduceMotion) {
        Crossfade(
            targetState = year,
            modifier = modifier.then(card).then(shadow),
            animationSpec = tween(Front.CROSSFADE_MILLIS),
            label = "cardFace",
        ) { Face(it) }
        return
    }

    // The year face keeps its year while the card turns back to the front.
    val lastYear = remember(athlete.key) { mutableStateOf(year) }
    if (year != null) lastYear.value = year
    val rotation =
        animateFloatAsState(
            targetValue = if (year == null) 0f else Front.HALF_TURN,
            animationSpec = tween(Front.FLIP_MILLIS, easing = Front.FlipEasing),
            label = "cardFlip",
        )
    val showBack by remember { derivedStateOf { rotation.value > Front.QUARTER_TURN } }
    Box(
        modifier
            .then(card)
            .graphicsLayer {
                val angle = rotation.value
                rotationY = angle
                val swell = 1f + Front.FLIP_SWELL * abs(sin(angle * PI / Front.HALF_TURN)).toFloat()
                scaleX = swell
                scaleY = swell
                cameraDistance = Front.CAMERA_DISTANCE * density
            }.then(shadow),
    ) {
        if (showBack) {
            // Turned a second half so that it reads the right way round.
            Box(Modifier.graphicsLayer { rotationY = Front.HALF_TURN }) { Face(lastYear.value) }
        } else {
            Face(null)
        }
    }
}

@Composable
private fun CardFront(
    athlete: Athlete,
    sport: SportConfig?,
    marks: CardMarks,
    reduceMotion: Boolean,
) {
    // Only the five new sports draw an accent line at the bottom edge of the stock; soccer stays unchanged.
    val bottomAccent = sportStyle(athlete.sport)?.accent?.takeIf { athlete.sport != "soccer" }
    val stock =
        Modifier
            .fillMaxSize()
            .background(TableTokens.FoilBrush, BigCardShape)
            .padding(Front.StockInset)
            .background(TableTokens.StockBrush, Front.StockShape)
            .let { base ->
                if (bottomAccent == null) {
                    base
                } else {
                    base
                        .clip(Front.StockShape)
                        .drawWithContent {
                            drawContent()
                            val line = Front.SportLine.toPx()
                            drawRect(bottomAccent, Offset(0f, size.height - line), Size(size.width, line))
                        }.padding(bottom = Front.SportLine)
                }
            }.padding(Front.FoilPadding - Front.StockInset)
    Box(stock) {
        Column(Modifier.fillMaxSize()) {
            // Gives up height only when long names and lines would push the rest off the card.
            PhotoPanel(athlete, Modifier.weight(1f, fill = false))
            Identity(athlete)
            // Only a sport with card profiles gets the numbers of its profile; soccer keeps its career totals.
            if (sport?.cardProfiles.isNullOrEmpty()) {
                CareerTotals(careerTotals(athlete, sport), marks, reduceMotion)
                StatusLine(athlete)
            } else {
                val stats = remember(athlete, sport) { sportCardStats(athlete, sport) }
                val accent = sportStyle(athlete.sport)?.accent ?: CardColors.PitchGreen
                stats?.let { SportStats(it, accent, marks, reduceMotion) }
                StatusLine(athlete, stats?.covers, accent)
            }
        }
    }
}

/**
 * The photo over an initials monogram, with the sport tag and the attribution the licence asks for.
 * The large-text face shows it [height] tall (task 429).
 */
@Composable
internal fun PhotoPanel(
    athlete: Athlete,
    modifier: Modifier = Modifier,
    height: Dp = Front.PhotoHeight,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(Front.PhotoShape)
            .background(Brush.verticalGradient(listOf(CardColors.DeepGreen, CardColors.NightGreen))),
    ) {
        Text(
            text = initials(athlete.name),
            // Decoration: the name is read from the card below it.
            modifier = Modifier.align(Alignment.Center).clearAndSetSemantics {},
            style = bigCardText(44.dp, FontWeight.Black),
            color = CardColors.MintInk,
        )
        athlete.photo?.let { photo ->
            // The credit belongs to the photo: over the initials (loading, failed) it would credit nothing.
            var loaded by remember(photo.url) { mutableStateOf(false) }
            FocusedPhoto(
                photo = photo,
                contentDescription = stringResource(Res.string.card_photo_description, athlete.name),
                defaultAlignment = Front.PhotoAlignment,
                onLoaded = { loaded = it },
            )
            if (loaded) Credit(photo, Modifier.align(Alignment.BottomStart))
        }
        sportStyle(athlete.sport)?.let { style ->
            SportTag(style, Modifier.align(Alignment.TopStart).padding(Front.TagOffset))
        }
    }
}

/** Sport pill at top left of the photo (`.tag` in `docs/design/multi-sport/main.html`). */
@Composable
internal fun SportTag(
    style: SportStyle,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(style.longName)
    Row(
        modifier =
            modifier
                .background(style.accent, Front.TagShape)
                .border(Front.TagBorder, Front.TagBorderColor, Front.TagShape)
                .padding(
                    start = Front.TagPaddingStart,
                    top = Front.TagPaddingVertical,
                    end = Front.TagPaddingEnd,
                    bottom = Front.TagPaddingVertical,
                ).clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Front.TagIconGap),
    ) {
        Icon(
            imageVector = style.icon,
            contentDescription = null,
            modifier = Modifier.size(Front.TagIconSize),
            tint = Color.White,
        )
        Text(
            text = stringResource(style.name).uppercase(),
            style = bigCardText(Front.TagTextSize, FontWeight.Black, spacing = Front.TagTextSpacing),
            color = Color.White,
            maxLines = 1,
        )
    }
}

/**
 * Author and licence, never cut short, over a dark fade. The author opens the photo's file page;
 * the licence opens its legal code when the photo has a licence link (CC BY and BY-SA ask for
 * one). Each link is at least 48dp tall.
 */
@Composable
private fun Credit(
    photo: Photo,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    val style = bigCardText(6.4.dp)
    val link =
        Modifier
            .heightIn(min = Front.TouchTarget)
            .wrapContentHeight(Alignment.Bottom)
            .padding(top = 10.dp, bottom = 3.dp)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        Front.CREDIT_FADE_END to Color.Black.copy(alpha = Front.CREDIT_SCRIM_ALPHA),
                    ),
                ).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = stringResource(Res.string.card_photo_by, photo.credit),
            modifier =
                Modifier
                    .weight(1f, fill = false)
                    .clickable(onClickLabel = stringResource(Res.string.card_photo_open), role = Role.Button) {
                        uriHandler.openSafely(photo.pageUrl)
                    }.then(link),
            style = style,
            color = Color.White,
        )
        Text(
            text = stringResource(Res.string.card_photo_separator),
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 3.dp).clearAndSetSemantics {},
            style = style,
            color = Color.White,
        )
        val licenceUrl = photo.licenceUrl
        Text(
            text = photo.licence,
            modifier =
                if (licenceUrl == null) {
                    Modifier.padding(vertical = 3.dp)
                } else {
                    Modifier
                        .clickable(onClickLabel = stringResource(Res.string.card_licence_open), role = Role.Button) {
                            uriHandler.openSafely(licenceUrl)
                        }.then(link)
                },
            style = if (licenceUrl == null) style else style.copy(textDecoration = TextDecoration.Underline),
            color = Color.White,
        )
    }
}

/** A device with nothing that can show a web page must not crash the app. */
internal fun UriHandler.openSafely(url: String) {
    // Compose reports "no activity for this link" as IllegalArgumentException.
    runCatching { openUri(url) }.onFailure { if (it !is IllegalArgumentException) throw it }
}

/** Name, positions and countries, and the born line. */
@Composable
private fun Identity(athlete: Athlete) {
    val side = Modifier.padding(horizontal = 4.dp)
    Text(
        text = athlete.name.uppercase(),
        modifier = side.padding(top = 9.dp),
        style = bigCardText(18.dp, FontWeight.Black),
        color = TableTokens.CardInk,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    val places =
        athlete.positions.map { position -> position.replaceFirstChar { it.titlecase() } } +
            athlete.countries
    joined(places)?.let {
        Text(
            text = it,
            modifier = side.padding(top = 4.dp),
            style = bigCardText(8.6.dp, FontWeight.Black),
            color = CardColors.PitchGreen,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    bornLine(athlete)?.let {
        Text(
            text = it,
            modifier = side.padding(top = 2.dp),
            style = bigCardText(8.2.dp),
            color = TableTokens.CardInkSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Goals, then appearances: the total, a bar of its parts and the parts in words. */
@Composable
private fun CareerTotals(
    totals: List<CareerTotal>,
    marks: CardMarks,
    reduceMotion: Boolean,
) {
    if (totals.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 5.dp, end = 4.dp)) {
        totals.forEach { total ->
            val description = totalDescription(total)
            val mark = marks.total(total.key.key)
            Marked(mark != null, mark?.rise, reduceMotion, Modifier.padding(top = 1.dp)) {
                Column(Modifier.clearAndSetSemantics { contentDescription = description }) {
                    Row {
                        Text(
                            text = grouped(total.total),
                            modifier = Modifier.alignByBaseline(),
                            style = bigCardText(17.dp, FontWeight.Black),
                            color = CardColors.PitchGreen,
                        )
                        Text(
                            text = statLabel(total.key.label, total.total).uppercase(),
                            modifier = Modifier.alignByBaseline().padding(start = 5.dp),
                            style = bigCardText(7.2.dp, FontWeight.Black, spacing = 0.6.dp),
                            color = TableTokens.CardInk,
                            maxLines = 1,
                        )
                    }
                    PartsBar(parts(total), Modifier.height(4.dp))
                    Row(Modifier.padding(top = 1.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        parts(total).forEach { part ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(4.dp).background(part.first.color, CircleShape))
                                Text(
                                    text = partText(part),
                                    modifier = Modifier.padding(start = 3.dp),
                                    style = bigCardText(7.2.dp),
                                    color = TableTokens.CardInkSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (totals.any { it.cups == null }) {
            Text(
                text = stringResource(Res.string.card_total_no_cups),
                style = bigCardText(6.8.dp).copy(fontStyle = FontStyle.Italic),
                color = TableTokens.CardInkSecondary,
                maxLines = 1,
            )
        }
    }
}

/** One bar over the full width, cut in proportion to the [parts]. */
@Composable
internal fun PartsBar(
    parts: List<Pair<Part, Int>>,
    modifier: Modifier = Modifier,
) {
    if (parts.isEmpty()) return
    Row(modifier.fillMaxWidth().clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        parts.forEach { (part, value) ->
            Box(Modifier.weight(value.toFloat()).fillMaxHeight().background(part.color))
        }
    }
}

internal val Part.color: Color
    get() =
        when (this) {
            Part.LEAGUE -> CardColors.PitchGreen
            Part.CUPS -> CardColors.CupAmber
            Part.COUNTRY -> CardColors.CountryGreen
        }

/** The open club spell that started last; nothing for an athlete who has died. */
internal fun currentClub(athlete: Athlete): TeamSpell? {
    if (athlete.deathDate != null) return null
    return athlete.teams
        .filter { it.kind == TeamKind.CLUB && it.start != null && it.end == null }
        .maxByOrNull { checkNotNull(it.start) }
}

/** Current world ranking of a tennis player from `career_stats`, or null for retired players and other sports. */
internal data class WorldRanking(
    val rank: String,
    val asOf: PartialDate?,
)

/** Returns [athlete]'s `current_ranking` from `career_stats` (`Ranking` scope) for tennis, or null. */
internal fun currentRanking(athlete: Athlete): WorldRanking? {
    if (athlete.sport != "tennis" || athlete.deathDate != null) return null
    val block = athlete.careerStats.firstOrNull { it.scope == "Ranking" }
    return block
        ?.stats
        ?.get("current_ranking")
        ?.takeIf { it.isNotBlank() }
        ?.let { WorldRanking(rank = it, asOf = block.asOf) }
}

private data class CardStatus(
    val title: String,
    val subtitle: String?,
    val mergeForAccessibility: Boolean,
)

@Composable
private fun cardStatus(athlete: Athlete): CardStatus? =
    if (athlete.sport == "tennis") {
        currentRanking(athlete)?.let { ranking ->
            CardStatus(
                title = stringResource(Res.string.card_world_ranking, ranking.rank),
                subtitle = ranking.asOf?.let { formatDate(it, currentLocale()) },
                mergeForAccessibility = true,
            )
        }
    } else {
        currentClub(athlete)?.let { spell ->
            spell.start?.let { start ->
                CardStatus(
                    title = stringResource(Res.string.card_now, spell.teamName),
                    subtitle = stringResource(Res.string.card_since, formatDate(start, currentLocale())),
                    mergeForAccessibility = false,
                )
            }
        }
    }

/**
 * The current club and since when, or a tennis player's current world ranking and its date. With [covers]
 * (a sport with card profiles) the line under it says what the numbers cover, and stands alone otherwise.
 */
@Composable
private fun StatusLine(
    athlete: Athlete,
    covers: String? = null,
    accent: Color = CardColors.PitchGreen,
) {
    val status = cardStatus(athlete)
    if (status == null) {
        covers?.let { CoversLine(it, Modifier.padding(start = 6.dp, top = 5.dp, end = 4.dp)) }
        return
    }
    Row(
        modifier = Modifier.padding(start = 6.dp, top = 7.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            Modifier
                .size(10.dp)
                .background(CardColors.MintInk, CircleShape)
                .padding(2.dp)
                .background(accent, CircleShape),
        )
        Column {
            val textModifier =
                if (status.mergeForAccessibility) Modifier.semantics(mergeDescendants = true) {} else Modifier
            Column(textModifier) {
                Text(
                    text = status.title,
                    style = bigCardText(8.2.dp, FontWeight.Black),
                    color = TableTokens.CardInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                status.subtitle?.let { subtitle ->
                    Text(
                        text = subtitle,
                        style = bigCardText(8.2.dp),
                        color = TableTokens.CardInkSecondary,
                        maxLines = 1,
                    )
                }
            }
            covers?.let { CoversLine(it, Modifier.padding(top = 1.dp)) }
        }
    }
}

@Composable
private fun CoversLine(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier,
        style = bigCardText(6.6.dp),
        color = TableTokens.CardInkSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The numbers of a sport's card profile (`.bigs` and `.tiles` in `docs/design/multi-sport/main.html`). */
@Composable
private fun SportStats(
    stats: SportCardStats,
    accent: Color,
    marks: CardMarks,
    reduceMotion: Boolean,
) {
    // A hero that splits into parts is stacked with its bar; heroes without parts sit side by side.
    val row = stats.hero.none { it.parts.isNotEmpty() }
    if (stats.hero.isNotEmpty()) {
        if (row) {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, top = 5.dp, end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                stats.hero.forEachIndexed { i, hero -> RowHero(hero, accent, marks.hero(i), reduceMotion) }
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 5.dp, end = 4.dp)) {
                stats.hero.forEachIndexed { i, hero -> SplitHero(hero, accent, marks.hero(i), reduceMotion) }
            }
        }
    }
    if (stats.tiles.isNotEmpty()) {
        Column(
            Modifier.fillMaxWidth().padding(start = 4.dp, top = 5.dp, end = 4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            stats.tiles.chunked(SportGrid.TILES_PER_ROW).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    line.forEachIndexed { column, tile ->
                        val mark = marks.tile(stats.tiles.indexOf(tile).takeIf { it >= 0 } ?: column)
                        StatTile(tile.label, tile.value, mark, reduceMotion, Modifier.weight(1f))
                    }
                    // The grid keeps three equal columns when the last row is short.
                    repeat(SportGrid.TILES_PER_ROW - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private object SportGrid {
    const val TILES_PER_ROW = 3
}

/** A hero without parts: the number over its label. */
@Composable
private fun RowHero(
    hero: SportHero,
    accent: Color,
    mark: MarkedNumber?,
    reduceMotion: Boolean,
) {
    val label = statLabel(hero.label, hero.value)
    val description = stringResource(Res.string.card_stat_description, label, hero.value)
    Marked(mark != null, mark?.rise, reduceMotion) {
        Column(Modifier.clearAndSetSemantics { contentDescription = description }) {
            Text(
                text = hero.value,
                style = bigCardText(23.dp, FontWeight.Black),
                color = accent,
                maxLines = 1,
            )
            Text(
                text = label.uppercase(),
                style = bigCardText(7.2.dp, FontWeight.Black, spacing = 0.5.dp),
                color = TableTokens.CardInk,
                maxLines = 1,
            )
        }
    }
}

/** What TalkBack and VoiceOver say for a [SplitHero]: the total with its label, then the parts. */
@Composable
private fun splitHeroDescription(
    label: String,
    hero: SportHero,
    texts: List<String>,
): String? = joined(listOf(stringResource(Res.string.card_stat_description, label, hero.value)) + texts)

/** A hero with parts: the total and its label on a line, a bar of the parts and the parts in words. */
@Composable
private fun SplitHero(
    hero: SportHero,
    accent: Color,
    mark: MarkedNumber?,
    reduceMotion: Boolean,
) {
    val colors = listOf(accent, CardColors.CupAmber, CardColors.CountryGreen, CardColors.SlateGrey)
    val parts = hero.parts.mapIndexed { index, part -> part to colors[index % colors.size] }
    val texts = hero.parts.map { stringResource(Res.string.card_stat_part, it.label, it.value) }
    val description = splitHeroDescription(statLabel(hero.label, hero.value), hero, texts)
    Marked(mark != null, mark?.rise, reduceMotion, Modifier.padding(top = 2.dp)) {
        Column(Modifier.clearAndSetSemantics { contentDescription = description.orEmpty() }) {
            Row {
                Text(
                    text = hero.value,
                    modifier = Modifier.alignByBaseline(),
                    style = bigCardText(18.dp, FontWeight.Black),
                    color = accent,
                    maxLines = 1,
                )
                Text(
                    text = statLabel(hero.label, hero.value).uppercase(),
                    modifier = Modifier.alignByBaseline().padding(start = 5.dp),
                    style = bigCardText(7.2.dp, FontWeight.Black, spacing = 0.5.dp),
                    color = TableTokens.CardInk,
                    maxLines = 1,
                )
            }
            val weights = parts.map { (part, color) -> partWeight(part) to color }.filter { it.first > 0f }
            if (weights.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 1.dp)
                        .height(4.dp)
                        .clip(CircleShape),
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    weights.forEach { (weight, color) ->
                        Box(Modifier.weight(weight).fillMaxHeight().background(color))
                    }
                }
            }
            FlowRow(
                Modifier.padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                parts.forEachIndexed { index, (_, color) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(4.dp).background(color, CircleShape))
                        Text(
                            text = texts[index],
                            modifier = Modifier.padding(start = 3.dp),
                            style = bigCardText(7.dp),
                            color = TableTokens.CardInkSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** The size of a part in the bar, from its text ("9,230"); 0 for a part with no count. */
private fun partWeight(part: SportStatPart): Float = part.value.replace(",", "").toFloatOrNull() ?: 0f

@Composable
private fun StatTile(
    label: String,
    value: String,
    mark: MarkedNumber?,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val displayLabel = statLabel(label, value)
    val description = stringResource(Res.string.card_stat_description, displayLabel, value)
    Marked(mark != null, mark?.rise, reduceMotion, modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(CardColors.TileFill, RoundedCornerShape(5.dp))
                .padding(start = 4.dp, top = 2.dp, end = 4.dp, bottom = 3.dp)
                .clearAndSetSemantics { contentDescription = description },
        ) {
            Text(
                text = value,
                style = bigCardText(10.dp, FontWeight.Bold),
                color = TableTokens.CardInk,
                maxLines = 1,
            )
            Text(
                text = displayLabel,
                style = bigCardText(6.6.dp),
                color = TableTokens.CardInkSecondary,
                maxLines = 1,
            )
        }
    }
}

/** "Born 24 Jun 1987, Rosario · 169 cm", leaving out what is unknown. */
@Composable
internal fun bornLine(athlete: Athlete): String? =
    joined(listOfNotNull(bornText(athlete), athlete.heightCm?.let { stringResource(Res.string.card_height, it) }))

/** "Born 24 Jun 1987, Rosario", leaving out what is unknown. */
@Composable
internal fun bornText(athlete: Athlete): String? {
    val date = athlete.birthDate?.let { formatDate(it, currentLocale()) }
    val place = athlete.birthPlace
    return when {
        date != null && place != null -> stringResource(Res.string.card_born_date_place, date, place)
        date != null -> stringResource(Res.string.card_born_date, date)
        place != null -> stringResource(Res.string.card_born_place, place)
        else -> null
    }
}

@Composable
internal fun joined(parts: List<String>): String? {
    var line = parts.firstOrNull() ?: return null
    for (part in parts.drop(1)) {
        line = stringResource(Res.string.card_join, line, part)
    }
    return line
}

/** A size in dp as text units, so the system font scale does not change it. */
@Composable
private fun Dp.fixed(): TextUnit = with(LocalDensity.current) { toSp() }

@Composable
internal fun bigCardText(
    size: Dp,
    weight: FontWeight = FontWeight.Normal,
    spacing: Dp = 0.dp,
): TextStyle =
    TextStyle(
        fontFamily = TableTokens.CardFont,
        fontWeight = weight,
        fontSize = size.fixed(),
        letterSpacing = spacing.fixed(),
    )
