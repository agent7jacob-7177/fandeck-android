package com.code7.fandeck.ui.table

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.toUpperCase
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.deck_card_unreviewed
import com.code7.fandeck.resources.deck_card_unreviewed_description
import com.code7.fandeck.resources.table_card_back_letter
import com.code7.fandeck.resources.table_card_description_part
import com.code7.fandeck.resources.table_card_description_pinned
import com.code7.fandeck.resources.table_card_description_pinned_alerts
import com.code7.fandeck.resources.table_card_description_wildcard
import com.code7.fandeck.resources.table_card_meta
import com.code7.fandeck.resources.table_card_wildcard
import com.code7.fandeck.ui.card.FocusedPhoto
import com.code7.fandeck.ui.pin.PinAlertBell
import com.code7.fandeck.ui.theme.EllipseFractions
import com.code7.fandeck.ui.theme.SportStyle
import com.code7.fandeck.ui.theme.TableColorStop
import com.code7.fandeck.ui.theme.TableTokens
import com.code7.fandeck.ui.theme.circleBrush
import com.code7.fandeck.ui.theme.radialBrush
import com.code7.fandeck.ui.theme.sportStyle
import com.code7.fandeck.ui.theme.tableShadow
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.intl.Locale as ComposeLocale

// Theme.kt colours that the mockup keeps the same in both themes, so MaterialTheme can't supply them.
private val PitchGreen = Color(0xFF0B6B4B) // light primary
private val DeepGreen = Color(0xFF005138) // dark primaryContainer
private val NightGreen = Color(0xFF003826) // dark onPrimary
private val MintInk = Color(0xFFB5F2D3) // dark onPrimaryContainer
private val DeepAmber = Color(0xFF8A5100) // light tertiary

/** Sizes from the card's CSS, in `em` unless the name says otherwise. Text margins are in the text's own em. */
private object Css {
    const val CARD_ASPECT = 136f / 98f // `.card` is 98 by 136
    const val EM_PER_WIDTH = 10
    const val DARK_LUMINANCE = 0.5f // not CSS: tells the dark theme from the light one
    const val BACK_BORDER = 0.3f
    const val BACK_PANEL_INSET = 0.8f // the border, then the panel's 0.5em
    const val BACK_PANEL_CORNER = 0.3f
    const val BACK_LETTER = 3.4f
    const val BACK_LINE_ALPHA = 0.5f
    const val STRIPE_ALPHA = 0.12f
    const val STRIPE_PANEL_PX = 82.3f // panel width on the 98px card
    const val STRIPE_PERIOD_PX = 12.726f // 9px measured across the stripes, along the x axis
    const val STRIPE_PX = 2f
    const val PHOTO_HEIGHT = 8.5f

    /** Not CSS: the most a table card's text grows with the font scale (task 429). */
    const val MAX_TEXT_SCALE = 1.3f

    /**
     * The name's two lines and the meta line, with their margins, at text scale 1: the photo
     * gives up this much (em) for each step of text scale over 1.
     */
    const val TEXT_HEIGHT = 3.1f
    const val PHOTO_CORNER = 0.36f
    const val INITIALS = 3f
    const val INITIALS_SPACING = 0.06f
    const val NAME = 1.06f
    const val NAME_LINE = 1.05f
    const val NAME_SPACING = 0.01f
    const val NAME_SIDE = 0.3f
    const val NAME_TOP = 0.45f
    const val META = 0.68f
    const val META_SIDE = 0.45f
    const val META_TOP = 0.3f
    const val CIRCLE_RADIUS = 3f
    const val CIRCLE_LEFT = 0.8f
    const val CIRCLE_TOP = 1.2f
    const val HALFWAY_OVERRUN = 2f
    const val MARK_WIDTH = 0.1f
    const val CIRCLE_ALPHA = 0.25f
    const val HALFWAY_ALPHA = 0.2f
    const val WILD = 0.62f
    const val WILD_INSET = 0.6f
    const val WILD_SIDE = 0.5f
    const val WILD_PAD = 0.25f
    const val WILD_SPACING = 0.08f
    const val PIN = 2.24f
    const val PIN_RISE = 0.71f
    const val PIN_ICON_SIZE = 1.22f
    const val PIN_BELL = 1.05f
    const val PIN_BELL_GLYPH = 0.66f
    const val PIN_SHADOW_BLUR = 0.41f
    const val PIN_SHADOW_DROP = 0.31f
    const val PIN_SHADOW_ALPHA = 0.5f
    const val PIN_LIGHT_X = 0.35f
    const val PIN_LIGHT_Y = 0.3f
    const val PIN_MID_STOP = 0.4f
    const val PIN_GRADIENT_RADIUS = 0.955f // farthest corner from the light, in widths
    const val BADGE_TEXT = 1.02f
    const val BADGE_CORNER = 1.22f
    const val BADGE_OVER_RIGHT = 0.82f
    const val BADGE_OVER_BOTTOM = 0.92f
    const val BADGE_SHADOW_BLUR = 0.82f
    const val BADGE_SHADOW_DROP = 0.31f
    const val BADGE_SHADOW_ALPHA = 0.45f
    const val BADGE_SIDE = 0.71f
    const val BADGE_PAD = 0.41f

    // `.mini .tag` and `.mini>div`'s border-bottom in docs/design/multi-sport/main.html
    const val SPORT_LINE = 0.4f
    const val SPORT_TAG_TEXT = 0.65f
    const val SPORT_TAG_SPACING = 0.07f
    const val SPORT_TAG_ICON = 1f
    const val SPORT_TAG_GAP = 0.4f
    const val SPORT_TAG_CORNER = 0.8f
    const val SPORT_TAG_START = 0.4f
    const val SPORT_TAG_END = 0.5f
    const val SPORT_TAG_PAD = 0.2f
    const val SPORT_TAG_OUTSET = 0.3f
    const val SPORT_TAG_RING = 0.1f
    const val SPORT_TAG_RING_ALPHA = 0.6f
}

/** `background-position: 50% 16%`: the crop keeps more of the top of a photo. */
private val PhotoAlignment = BiasAlignment(horizontalBias = 0f, verticalBias = -0.68f)

/** `radial-gradient(circle at 50% 120%, ...)` out to the farthest corner of the photo area. */
private val MonogramBrush =
    listOf(
        TableColorStop(0f, PitchGreen),
        TableColorStop(0.6f, DeepGreen),
        TableColorStop(1f, NightGreen),
    ).radialBrush(EllipseFractions(centerX = 0.5f, centerY = 1.2f, radiusX = 1.19f, radiusY = 1.32f))

private val PinIcon: ImageVector by lazy {
    ImageVector
        .Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = PathParser().parsePathString("M9 3h6l-1 6 3 3v2h-4v6l-1 1-1-1v-6H7v-2l3-3z").toNodes(),
            fill = SolidColor(TableTokens.WildcardInk),
        ).build()
}

/**
 * The face of a card on the table (`.card .front` in `docs/design/table/main.html`).
 *
 * Everything scales from [width]; the CSS `em` is a tenth of it. Text is part of the card's
 * artwork, so it ignores the system font scale; the content description carries it to TalkBack.
 * [textScale] grows the name and the "position · country" line on their own (the table passes
 * [tableCardTextScale], task 429), and the photo gives up the room they need.
 * The pin head and [badge] hang over the card's edge, so parents must not clip it.
 */
@Composable
fun TableCard(
    athlete: Athlete,
    width: Dp,
    modifier: Modifier = Modifier,
    pinned: Boolean = false,
    alertsOn: Boolean = false,
    wildcard: Boolean = false,
    badge: String? = null,
    textScale: Float = 1f,
) {
    val em = width / Css.EM_PER_WIDTH
    val sport = sportStyle(athlete.sport)
    val description = cardDescription(athlete, sport, pinned, alertsOn, wildcard, badge)
    Box(
        modifier =
            modifier
                .clearAndSetSemantics { contentDescription = description }
                .cardOutline(width),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(TableTokens.FoilBrush, TableTokens.CardShape),
        ) {
            CardStock(
                athlete,
                sport,
                em,
                textScale.coerceIn(1f, Css.MAX_TEXT_SCALE),
                Modifier.padding(TableTokens.foilInset(width)),
            )
        }
        // An unreviewed athlete (live, or from a downloaded pack: task 534) carries the search's tag.
        if (wildcard || !athlete.reviewed) with(Overlays) { Tags(em, wildcard, unreviewed = !athlete.reviewed) }
        if (pinned) with(Overlays) { PinHead(em, alertsOn) }
        if (badge != null) with(Overlays) { Badge(badge, em) }
    }
}

/** The back of a card, seen while it is dealt (`.back`). It is decoration and has no semantics. */
@Composable
fun TableCardBack(
    width: Dp,
    modifier: Modifier = Modifier,
) {
    val em = width / Css.EM_PER_WIDTH
    Box(
        modifier =
            modifier
                .cardOutline(width)
                .background(Brush.linearGradient(listOf(DeepGreen, NightGreen)), TableTokens.CardShape)
                .border(em * Css.BACK_BORDER, TableTokens.WildcardTag, TableTokens.CardShape)
                .padding(em * Css.BACK_PANEL_INSET)
                .clip(RoundedCornerShape(em * Css.BACK_PANEL_CORNER))
                .drawBehind { with(Artwork) { drawBackStripes() } }
                .border(
                    1.dp,
                    TableTokens.FoilBright.copy(alpha = Css.BACK_LINE_ALPHA),
                    RoundedCornerShape(em * Css.BACK_PANEL_CORNER),
                ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(Res.string.table_card_back_letter),
            style = cardTextStyle(em * Css.BACK_LETTER, FontWeight.Black),
            color = TableTokens.FoilBright,
        )
    }
}

@Composable
private fun Modifier.cardOutline(width: Dp): Modifier {
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < Css.DARK_LUMINANCE
    return this
        .size(width = width, height = width * Css.CARD_ASPECT)
        .tableShadow(TableTokens.RestElevation, TableTokens.surface(darkTheme).cardShadow, TableTokens.CardShape)
}

/**
 * How much a table card's name and meta line grow at the system [fontScale] (task 429): with it,
 * up to [Css.MAX_TEXT_SCALE]. Beyond that a name would no longer fit two lines of a phone card; the
 * lifted card's large-text face shows the rest.
 */
fun tableCardTextScale(fontScale: Float): Float = fontScale.coerceIn(1f, Css.MAX_TEXT_SCALE)

@Composable
private fun CardStock(
    athlete: Athlete,
    sport: SportStyle?,
    em: Dp,
    textScale: Float,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(TableTokens.StockBrush, TableTokens.StockShape)
                .clip(TableTokens.StockShape)
                .drawWithContent {
                    drawContent()
                    // The sport's accent line under the card (`border-bottom`).
                    if (sport != null) {
                        val line = (em * Css.SPORT_LINE).toPx()
                        drawRect(sport.accent, Offset(0f, size.height - line), Size(size.width, line))
                    }
                },
    ) {
        Artwork.Portrait(athlete, sport, em, em * (Css.PHOTO_HEIGHT - Css.TEXT_HEIGHT * (textScale - 1f)))
        val nameSize = em * Css.NAME * textScale
        Text(
            text = athlete.name.uppercase(),
            modifier =
                Modifier.padding(
                    start = nameSize * Css.NAME_SIDE,
                    top = nameSize * Css.NAME_TOP,
                    end = nameSize * Css.NAME_SIDE,
                ),
            style =
                cardTextStyle(nameSize, FontWeight.Black).copy(
                    lineHeight = (nameSize * Css.NAME_LINE).toFixedSp(),
                    letterSpacing = (nameSize * Css.NAME_SPACING).toFixedSp(),
                ),
            color = TableTokens.CardInk,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val meta = metaLine(athlete)
        if (meta != null) {
            val metaSize = em * Css.META * textScale
            Text(
                text = meta,
                modifier =
                    Modifier.padding(
                        start = metaSize * Css.META_SIDE,
                        top = metaSize * Css.META_TOP,
                        end = metaSize * Css.META_SIDE,
                    ),
                style = cardTextStyle(metaSize, FontWeight.Normal),
                color = TableTokens.CardInkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The drawn and photographic parts of a card. */
private object Artwork {
    /** 2px amber stripes every 9px at 45 degrees, on a 98px card. */
    fun DrawScope.drawBackStripes() {
        val px = size.width / Css.STRIPE_PANEL_PX
        val step = Css.STRIPE_PERIOD_PX * px
        clipRect {
            var x = -size.height
            while (x < size.width) {
                drawLine(
                    color = TableTokens.FoilBright.copy(alpha = Css.STRIPE_ALPHA),
                    start = Offset(x, size.height),
                    end = Offset(x + size.height, 0f),
                    strokeWidth = Css.STRIPE_PX * px,
                )
                x += step
            }
        }
    }

    /** The photo, over the initials monogram that stays visible while it loads or if it fails. */
    @Composable
    fun Portrait(
        athlete: Athlete,
        sport: SportStyle?,
        em: Dp,
        height: Dp,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(height)
                    .clip(RoundedCornerShape(em * Css.PHOTO_CORNER))
                    .background(MonogramBrush)
                    .drawBehind { drawPitchMarks(em.toPx()) },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initials(athlete.name),
                style =
                    cardTextStyle(em * Css.INITIALS, FontWeight.Black).copy(
                        letterSpacing =
                            (
                                em *
                                    Css.INITIALS_SPACING
                            ).toFixedSp(),
                    ),
                color = MintInk,
            )
            athlete.photo?.let {
                FocusedPhoto(it, null, PhotoAlignment)
            }
            if (sport != null) {
                with(Overlays) { SportTag(sport, em) }
            }
        }
    }

    /** The centre circle and halfway line behind the initials (`.mono i`). */
    fun DrawScope.drawPitchMarks(em: Float) {
        val line = em * Css.MARK_WIDTH
        val radius = em * Css.CIRCLE_RADIUS
        val center = Offset(em * Css.CIRCLE_LEFT + radius, em * Css.CIRCLE_TOP + radius)
        val overrun = em * Css.HALFWAY_OVERRUN
        drawCircle(MintInk.copy(alpha = Css.CIRCLE_ALPHA), radius - line / 2, center, style = Stroke(line))
        drawRect(
            color = MintInk.copy(alpha = Css.HALFWAY_ALPHA),
            topLeft = Offset(center.x, center.y - radius - overrun),
            size = Size(line, (radius + overrun) * 2),
        )
    }
}

/** The optional parts that sit on top of a face. */
private object Overlays {
    /** The wildcard tag and, under it, the unreviewed tag, in the face's top corner. */
    @Composable
    fun BoxScope.Tags(
        em: Dp,
        wildcard: Boolean,
        unreviewed: Boolean,
    ) {
        val size = em * Css.WILD
        Column(
            Modifier.align(Alignment.TopStart).offset(x = size * Css.WILD_INSET, y = size * Css.WILD_INSET),
            verticalArrangement = Arrangement.spacedBy(size * Css.WILD_PAD),
        ) {
            if (wildcard) Tag(stringResource(Res.string.table_card_wildcard), size, TableTokens.WildcardTag)
            if (unreviewed) Tag(stringResource(Res.string.deck_card_unreviewed), size, TableTokens.FoilBright)
        }
    }

    @Composable
    private fun Tag(
        text: String,
        size: Dp,
        color: Color,
    ) {
        Text(
            text = text.toUpperCase(ComposeLocale.current),
            modifier =
                Modifier
                    .background(TableTokens.WildcardInk, CircleShape)
                    .padding(horizontal = size * Css.WILD_SIDE, vertical = size * Css.WILD_PAD),
            style = cardTextStyle(size, FontWeight.Black).copy(letterSpacing = (size * Css.WILD_SPACING).toFixedSp()),
            color = color,
            maxLines = 1,
        )
    }

    /** Icon and sport name on the sport's accent, at the photo's bottom left (`.mini .tag`). */
    @Composable
    fun BoxScope.SportTag(
        sport: SportStyle,
        em: Dp,
    ) {
        val shape = RoundedCornerShape(em * Css.SPORT_TAG_CORNER)
        val outset = em * Css.SPORT_TAG_OUTSET
        Row(
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = outset, bottom = outset)
                    .border(em * Css.SPORT_TAG_RING, Color.White.copy(alpha = Css.SPORT_TAG_RING_ALPHA), shape)
                    .background(sport.accent, shape)
                    .padding(
                        start = em * Css.SPORT_TAG_START,
                        end = em * Css.SPORT_TAG_END,
                        top = em * Css.SPORT_TAG_PAD,
                        bottom = em * Css.SPORT_TAG_PAD,
                    ),
            horizontalArrangement = Arrangement.spacedBy(em * Css.SPORT_TAG_GAP),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = sport.icon,
                contentDescription = null,
                modifier = Modifier.size(em * Css.SPORT_TAG_ICON),
                tint = Color.White,
            )
            val size = em * Css.SPORT_TAG_TEXT
            Text(
                text = stringResource(sport.name).toUpperCase(ComposeLocale.current),
                style =
                    cardTextStyle(size, FontWeight.Black)
                        .copy(letterSpacing = (em * Css.SPORT_TAG_SPACING).toFixedSp()),
                color = Color.White,
                maxLines = 1,
            )
        }
    }

    @Composable
    fun BoxScope.PinHead(
        em: Dp,
        alertsOn: Boolean = false,
    ) {
        val diameter = em * Css.PIN
        Box(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = -em * Css.PIN_RISE)
                    .size(diameter)
                    .dropShadow(
                        CircleShape,
                        overhangShadow(em * Css.PIN_SHADOW_BLUR, em * Css.PIN_SHADOW_DROP, Css.PIN_SHADOW_ALPHA),
                    ).drawBehind {
                        // radial-gradient(circle at 35% 30%, ...) out to the farthest corner.
                        val center = Offset(size.width * Css.PIN_LIGHT_X, size.height * Css.PIN_LIGHT_Y)
                        drawCircle(
                            circleBrush(
                                0f to TableTokens.FoilShine,
                                Css.PIN_MID_STOP to TableTokens.FoilBright,
                                1f to DeepAmber,
                                center = center,
                                radius = size.width * Css.PIN_GRADIENT_RADIUS,
                            ),
                        )
                    },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = rememberVectorPainter(PinIcon),
                contentDescription = null,
                modifier = Modifier.size(em * Css.PIN_ICON_SIZE),
            )
            if (alertsOn) {
                PinAlertBell(
                    size = em * Css.PIN_BELL,
                    glyphSize = em * Css.PIN_BELL_GLYPH,
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }
        }
    }

    @Composable
    fun BoxScope.Badge(
        text: String,
        em: Dp,
    ) {
        val shape = RoundedCornerShape(em * Css.BADGE_CORNER)
        Text(
            text = text,
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = em * Css.BADGE_OVER_RIGHT, y = em * Css.BADGE_OVER_BOTTOM)
                    .dropShadow(
                        shape,
                        overhangShadow(em * Css.BADGE_SHADOW_BLUR, em * Css.BADGE_SHADOW_DROP, Css.BADGE_SHADOW_ALPHA),
                    ).background(TableTokens.FoilBright, shape)
                    .padding(horizontal = em * Css.BADGE_SIDE, vertical = em * Css.BADGE_PAD),
            style = cardTextStyle(em * Css.BADGE_TEXT, FontWeight.Black),
            color = TableTokens.WildcardInk,
            maxLines = 1,
        )
    }

    private fun overhangShadow(
        radius: Dp,
        offsetY: Dp,
        alpha: Float,
    ): Shadow = Shadow(radius = radius, color = Color.Black.copy(alpha = alpha), offset = DpOffset(0.dp, offsetY))
}

/** A size in dp as text units, so the system font scale does not change it. */
@Composable
private fun Dp.toFixedSp(): TextUnit = with(LocalDensity.current) { toSp() }

@Composable
private fun cardTextStyle(
    size: Dp,
    weight: FontWeight,
): TextStyle = TextStyle(fontFamily = TableTokens.CardFont, fontWeight = weight, fontSize = size.toFixedSp())

/** "First position · first country", or whichever of the two there is. */
@Composable
private fun metaLine(athlete: Athlete): String? {
    // Wikidata labels are lower case ("forward"); the card starts the line with a capital.
    val position = athlete.positions.firstOrNull()?.replaceFirstChar { it.titlecase() }
    val country = athlete.countries.firstOrNull()
    return if (position != null && country != null) {
        stringResource(Res.string.table_card_meta, position, country)
    } else {
        position ?: country
    }
}

/**
 * "Name, position, country, sport[, pinned][, wildcard][, unreviewed][, badge]"; a missing position,
 * country or unknown sport is left out.
 */
@Composable
private fun cardDescription(
    athlete: Athlete,
    sport: SportStyle?,
    pinned: Boolean,
    alertsOn: Boolean,
    wildcard: Boolean,
    badge: String?,
): String {
    val parts =
        listOfNotNull(
            athlete.name,
            athlete.positions.firstOrNull(),
            athlete.countries.firstOrNull(),
            sport?.let { stringResource(it.longName) },
            when {
                pinned && alertsOn -> stringResource(Res.string.table_card_description_pinned_alerts)
                pinned -> stringResource(Res.string.table_card_description_pinned)
                else -> null
            },
            if (wildcard) stringResource(Res.string.table_card_description_wildcard) else null,
            if (!athlete.reviewed) stringResource(Res.string.deck_card_unreviewed_description) else null,
            // The badge is what changed since the card was last opened ("+3 goals"): read it too.
            badge,
        )
    var description = parts.first()
    for (part in parts.drop(1)) {
        description = stringResource(Res.string.table_card_description_part, description, part)
    }
    return description
}

/** First letters of the first and last words of [name]: "Sunil Chhetri" gives "SC". */
internal fun initials(name: String): String {
    val words = name.split(' ').filter { it.isNotBlank() }
    return listOfNotNull(words.firstOrNull(), words.drop(1).lastOrNull())
        .joinToString("") {
            it.take(
                if (it[0].isHighSurrogate() &&
                    it.getOrNull(1)?.isLowSurrogate() == true
                ) {
                    2
                } else {
                    1
                },
            )
        }.uppercase()
}
