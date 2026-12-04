package com.code7.fandeck.ui.theme

import android.graphics.Matrix
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.code7.fandeck.R

/** One colour stop of a gradient: [fraction] runs from 0 (centre or start) to 1 (edge or end). */
@Immutable
data class TableColorStop(
    val fraction: Float,
    val color: Color,
)

/** An ellipse given as fractions of the width and height of the area it is drawn in. */
@Immutable
data class EllipseFractions(
    val centerX: Float,
    val centerY: Float,
    val radiusX: Float,
    val radiusY: Float,
)

/** One `drop-shadow(0 offsetY blur color)` layer from `main.html`. */
@Immutable
data class ShadowLayer(
    val offsetY: Dp,
    val blur: Dp,
    val color: Color,
)

/**
 * A card shadow: a tight [contact] layer that stays put and a soft [key] layer cast by the lamp,
 * which grows with elevation (see [tableShadow]).
 */
@Immutable
data class CardShadowSpec(
    val contact: ShadowLayer,
    val key: ShadowLayer,
)

/**
 * The table surface for one theme: the felt (dark) or linen (light) radial gradient, the lamp
 * glow and the edge vignette. See `.felt` and `.lamp` in `docs/design/table/main.html`.
 */
@Immutable
data class TableSurfaceSpec(
    val stops: List<TableColorStop>,
    val lampGlow: Color,
    val vignetteStart: Float,
    val vignette: Color,
    val cardShadow: CardShadowSpec,
)

/**
 * Colour and shadow tokens of the card table (`docs/design/table/main.html`, `:root`, `.felt`,
 * `.lamp`, `.card`, `.front`, `.wild`). Screens of the table redesign use these and the
 * [FanDeckTheme] colours only; they add no hex colours of their own.
 */
object TableTokens {
    // Felt (dark): radial-gradient(ellipse 85% 60% at 50% 34%, ...).
    val FeltCenter = Color(0xFF14634A)
    val FeltMid = Color(0xFF0C4532)
    val FeltOuter = Color(0xFF082A1F)
    val FeltEdge = Color(0xFF101411)

    // Linen (light): the same ellipse.
    val LinenCenter = Color(0xFFFFFFFF)
    val LinenMid = Color(0xFFF6FAF6)
    val LinenOuter = Color(0xFFE6EEE7)
    val LinenEdge = Color(0xFFDCE5DD)

    /** The felt and linen gradient: `ellipse 85% 60% at 50% 34%`. */
    val SurfaceEllipse = EllipseFractions(centerX = 0.5f, centerY = 0.34f, radiusX = 0.85f, radiusY = 0.60f)

    /** The lamp's warm glow over the felt: `ellipse 70% 45% at 50% 28%`, fading out at 70%. */
    val LampEllipse = EllipseFractions(centerX = 0.5f, centerY = 0.28f, radiusX = 0.70f, radiusY = 0.45f)

    /** The edge vignette: `ellipse 120% 100% at 50% 50%`, clear up to [TableSurfaceSpec.vignetteStart]. */
    val VignetteEllipse = EllipseFractions(centerX = 0.5f, centerY = 0.5f, radiusX = 1.2f, radiusY = 1f)

    val LampGlow = Color(0x1AFFDCBA)
    val FeltVignette = Color(0x8C000000)
    val LinenVignette = Color(0x24404943)

    // Card foil: linear-gradient(135deg, ...) round the card edge.
    val FoilLight = Color(0xFFFFDCBA)
    val FoilBright = Color(0xFFFFB86A)
    val FoilShine = Color(0xFFFFF3E6)
    val FoilDeep = Color(0xFFE7A25A)

    // Card stock: linear-gradient(170deg, ...) inside the foil.
    val StockTop = Color(0xFFFFFFFF)
    val StockMid = Color(0xFFF6FAF6)
    val StockBottom = Color(0xFFECF1EC)

    // Text on card stock (`--ink`, `--ink2`): the light theme's onSurface and onSurfaceVariant,
    // fixed because the stock stays light in both themes.
    val CardInk = Color(0xFF181D1A)
    val CardInkSecondary = Color(0xFF404943)

    // Wildcard tag: dark amber pill with light amber text.
    val WildcardInk = Color(0xFF4A2800)
    val WildcardTag = Color(0xFFFFDCBA)

    val FoilStops =
        listOf(
            TableColorStop(0f, FoilLight),
            TableColorStop(0.28f, FoilBright),
            TableColorStop(0.50f, FoilShine),
            TableColorStop(0.72f, FoilDeep),
            TableColorStop(1f, FoilLight),
        )

    val StockStops =
        listOf(
            TableColorStop(0f, StockTop),
            TableColorStop(0.55f, StockMid),
            TableColorStop(1f, StockBottom),
        )

    /** The foil edge of a card face, top left to bottom right (135deg). */
    val FoilBrush: Brush = FoilStops.linearBrush { size -> Offset(size.width, size.height) }

    /** The card stock inside the foil, top to bottom (170deg, drawn vertical). */
    val StockBrush: Brush = StockStops.linearBrush { size -> Offset(0f, size.height) }

    /** Elevation of a card resting on the table; [tableShadow] reproduces the CSS spec here. */
    val RestElevation = 6.dp

    val FeltCardShadow =
        CardShadowSpec(
            contact = ShadowLayer(offsetY = 1.dp, blur = 1.dp, color = Color(0x73000000)),
            key = ShadowLayer(offsetY = 6.dp, blur = 8.dp, color = Color(0x59000000)),
        )

    val LinenCardShadow =
        CardShadowSpec(
            contact = ShadowLayer(offsetY = 1.dp, blur = 1.dp, color = Color(0x4028322C)),
            key = ShadowLayer(offsetY = 6.dp, blur = 9.dp, color = Color(0x2E28322C)),
        )

    val Felt =
        TableSurfaceSpec(
            stops =
                listOf(
                    TableColorStop(0f, FeltCenter),
                    TableColorStop(0.38f, FeltMid),
                    TableColorStop(0.70f, FeltOuter),
                    TableColorStop(1f, FeltEdge),
                ),
            lampGlow = LampGlow,
            vignetteStart = 0.55f,
            vignette = FeltVignette,
            cardShadow = FeltCardShadow,
        )

    val Linen =
        TableSurfaceSpec(
            stops =
                listOf(
                    TableColorStop(0f, LinenCenter),
                    TableColorStop(0.40f, LinenMid),
                    TableColorStop(0.72f, LinenOuter),
                    TableColorStop(1f, LinenEdge),
                ),
            lampGlow = Color.Transparent,
            vignetteStart = 0.60f,
            vignette = LinenVignette,
            cardShadow = LinenCardShadow,
        )

    /** Felt in the dark theme, linen in the light theme (PLAN.md section 11, decision 1). */
    fun surface(darkTheme: Boolean): TableSurfaceSpec = if (darkTheme) Felt else Linen

    // Card geometry, from `.card`, `.face` and `.front`, where `em` is a tenth of the card width.

    /** Card outline: `.6em` corners, 6% of the width. */
    val CardShape: Shape = RoundedCornerShape(percent = 6)

    /** Width of the foil edge (`.28em`) on a card [cardWidth] wide. */
    fun foilInset(cardWidth: Dp): Dp = cardWidth * 0.028f

    /** Card stock outline inside the foil: `.42em` corners, about 4% of the width. */
    val StockShape: Shape = RoundedCornerShape(percent = 4)

    /** Lato Regular and Black, subset to Latin (decision 8). Licence: `docs/licenses/OFL-Lato.txt`. */
    val CardFont =
        FontFamily(
            Font(R.font.lato_regular, FontWeight.Normal),
            Font(R.font.lato_black, FontWeight.Black),
        )
}

/**
 * A radial gradient may have three colour stops at most, counting the ones the renderer adds at 0
 * and 1 when the stops do not reach them. With four, drawing the table segfaults the process of an
 * API 35 emulator that renders with SwiftShader, as CI does.
 */
private object RadialLimit {
    private const val MAX_STOPS = 3

    /** Refuses a gradient over the limit. The renderer pads it to 0 and 1, so those count too. */
    fun require(fractions: List<Float>) {
        val padded = fractions.size + (if (fractions.first() > 0f) 1 else 0) + (if (fractions.last() < 1f) 1 else 0)
        kotlin.require(padded <= MAX_STOPS) { "Too many stops for a radial gradient: $padded" }
    }
}

/** One radial gradient of [stops] over [ellipse]. */
internal data class GradientLayer(
    val ellipse: EllipseFractions,
    val stops: List<TableColorStop>,
)

/**
 * [TableSurfaceSpec.stops] over [TableTokens.SurfaceEllipse] as two gradients within the limit of
 * [RadialLimit], to be drawn one over the other. The first has the ellipse shrunk to end at the
 * next to last stop, and holds that colour outside it. The second is clear up to there and then
 * fades the last colour in. Together they give the colours of one gradient of all the stops.
 */
internal fun TableSurfaceSpec.gradientLayers(): List<GradientLayer> {
    val full = TableTokens.SurfaceEllipse
    val edge = stops.last()
    val clear = edge.color.copy(alpha = 0f)
    val join = stops[stops.lastIndex - 1].fraction
    val inner = full.copy(radiusX = full.radiusX * join, radiusY = full.radiusY * join)
    return listOf(
        GradientLayer(inner, stops.dropLast(1).map { TableColorStop(it.fraction / join, it.color) }),
        GradientLayer(full, listOf(TableColorStop(0f, clear), TableColorStop(join, clear), edge)),
    )
}

/** The felt or linen gradient, drawn over [TableTokens.SurfaceEllipse]. */
fun Modifier.tableGradient(surface: TableSurfaceSpec): Modifier =
    surface.gradientLayers().fold(this) { modifier, layer ->
        modifier.background(layer.stops.radialBrush(layer.ellipse))
    }

/**
 * [Brush.radialGradient] within [RadialLimit], for a circle placed in pixels. Every radial gradient
 * is made here or by [radialBrush].
 */
internal fun circleBrush(
    vararg stops: Pair<Float, Color>,
    center: Offset,
    radius: Float,
): Brush {
    RadialLimit.require(stops.map { it.first })
    return Brush.radialGradient(*stops, center = center, radius = radius)
}

/** A radial gradient of these stops, within [RadialLimit], stretched to [ellipse] of the area it fills. */
fun List<TableColorStop>.radialBrush(ellipse: EllipseFractions): Brush {
    RadialLimit.require(map { it.fraction })
    val stops = this
    return object : ShaderBrush() {
        override fun createShader(size: Size): Shader {
            val center = Offset(size.width * ellipse.centerX, size.height * ellipse.centerY)
            val radiusX = size.width * ellipse.radiusX
            val radiusY = size.height * ellipse.radiusY
            val shader =
                RadialGradientShader(
                    center = center,
                    radius = radiusX,
                    colors = stops.map { it.color },
                    colorStops = stops.map { it.fraction },
                )
            shader.setLocalMatrix(Matrix().apply { setScale(1f, radiusY / radiusX, center.x, center.y) })
            return shader
        }
    }
}

private fun List<TableColorStop>.linearBrush(end: (Size) -> Offset): Brush {
    val stops = this
    return object : ShaderBrush() {
        override fun createShader(size: Size): Shader =
            LinearGradientShader(
                from = Offset.Zero,
                to = end(size),
                colors = stops.map { it.color },
                colorStops = stops.map { it.fraction },
            )
    }
}

/**
 * Draws a table card's shadow under [shape]. At [TableTokens.RestElevation] it matches the CSS
 * `drop-shadow` pair of `.card`; the key layer's offset and blur scale with [elevation], so a
 * lifted card's shadow spreads, and at 0dp only the contact shadow is left.
 */
fun Modifier.tableShadow(
    elevation: Dp,
    spec: CardShadowSpec,
    shape: Shape,
): Modifier {
    val scale = (elevation / TableTokens.RestElevation).coerceAtLeast(0f)
    return this
        .dropShadow(shape, spec.key.toShadow(scale))
        .dropShadow(shape, spec.contact.toShadow(1f))
}

private fun ShadowLayer.toShadow(scale: Float): Shadow =
    Shadow(
        radius = blur * scale,
        color = color,
        offset = DpOffset(0.dp, offsetY * scale),
    )

@Composable
internal fun TableTokensSample(
    darkTheme: Boolean,
    modifier: Modifier = Modifier.fillMaxSize(),
) {
    val surface = TableTokens.surface(darkTheme)
    Box(
        modifier =
            modifier
                .tableGradient(surface),
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            listOf(0.dp, TableTokens.RestElevation, 24.dp).forEach { elevation ->
                Box(
                    modifier =
                        Modifier
                            .size(width = 98.dp, height = 136.dp)
                            .tableShadow(elevation, surface.cardShadow, TableTokens.CardShape)
                            .background(TableTokens.FoilBrush, TableTokens.CardShape)
                            .padding(TableTokens.foilInset(98.dp))
                            .background(TableTokens.StockBrush, TableTokens.StockShape),
                ) {
                    Column(modifier = Modifier.padding(6.dp)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style =
                                TextStyle(
                                    fontFamily = TableTokens.CardFont,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 12.sp,
                                ),
                            color = TableTokens.CardInk,
                        )
                        Text(
                            text = stringResource(R.string.app_name),
                            style = TextStyle(fontFamily = TableTokens.CardFont, fontSize = 9.sp),
                            color = TableTokens.CardInkSecondary,
                        )
                        Text(
                            text = stringResource(R.string.app_name),
                            modifier =
                                Modifier
                                    .padding(top = 6.dp)
                                    .background(TableTokens.WildcardInk, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 4.dp),
                            style =
                                TextStyle(
                                    fontFamily = TableTokens.CardFont,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 7.sp,
                                ),
                            color = TableTokens.WildcardTag,
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Felt", widthDp = 411, heightDp = 320)
@Composable
private fun TableTokensFeltPreview() {
    FanDeckTheme(darkTheme = true) { TableTokensSample(darkTheme = true) }
}

@Preview(name = "Linen", widthDp = 411, heightDp = 320)
@Composable
private fun TableTokensLinenPreview() {
    FanDeckTheme(darkTheme = false) { TableTokensSample(darkTheme = false) }
}
