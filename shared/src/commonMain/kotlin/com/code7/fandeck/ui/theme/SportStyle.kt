package com.code7.fandeck.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.sport_long_name_american_football
import com.code7.fandeck.resources.sport_name_american_football
import com.code7.fandeck.resources.sport_name_baseball
import com.code7.fandeck.resources.sport_name_basketball
import com.code7.fandeck.resources.sport_name_cricket
import com.code7.fandeck.resources.sport_name_soccer
import com.code7.fandeck.resources.sport_name_tennis
import org.jetbrains.compose.resources.StringResource

/** Visual identity for one sport: its 16dp vector [icon], [accent] colour, short [name] and [longName]. */
@Immutable
data class SportStyle(
    val icon: ImageVector,
    val accent: Color,
    val name: StringResource,
    val longName: StringResource = name,
)

private object SportIconSpec {
    const val ICON_SIZE = 16
    const val STROKE_WIDTH = 1.3f
    const val BALL_CIRCLE = "M14.4 8a6.4 6.4 0 1 1-12.8 0a6.4 6.4 0 1 1 12.8 0z"
    val StrokeColor = SolidColor(Color.Black)
}

private fun sportIcon(block: ImageVector.Builder.() -> ImageVector.Builder): ImageVector =
    ImageVector
        .Builder(
            defaultWidth = SportIconSpec.ICON_SIZE.dp,
            defaultHeight = SportIconSpec.ICON_SIZE.dp,
            viewportWidth = SportIconSpec.ICON_SIZE.toFloat(),
            viewportHeight = SportIconSpec.ICON_SIZE.toFloat(),
        ).block()
        .build()

private fun ImageVector.Builder.strokePath(
    data: String,
    filled: Boolean = false,
): ImageVector.Builder =
    addPath(
        pathData = PathParser().parsePathString(data).toNodes(),
        fill = if (filled) SportIconSpec.StrokeColor else null,
        stroke = SportIconSpec.StrokeColor,
        strokeLineWidth = SportIconSpec.STROKE_WIDTH,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    )

private val SoccerIcon: ImageVector by lazy {
    sportIcon {
        strokePath(SportIconSpec.BALL_CIRCLE)
            .strokePath("M8 5l2.8 2-1 3.2H6.2L5.2 7z", filled = true)
            .strokePath("M8 5V1.7M10.8 7l3.2-1M9.8 10.2l2 2.8M6.2 10.2l-2 2.8M5.2 7L2 6")
    }
}

private val CricketIcon: ImageVector by lazy {
    sportIcon {
        strokePath("M10.6 1.6l3.8 3.8-7 7-3.8-3.8z", filled = true)
            .strokePath("M5 11l-3.2 3.2")
            .strokePath("M14.3 12.6a1.7 1.7 0 1 1-3.4 0a1.7 1.7 0 1 1 3.4 0z")
    }
}

private val BasketballIcon: ImageVector by lazy {
    sportIcon {
        strokePath(SportIconSpec.BALL_CIRCLE)
            .strokePath(
                "M1.6 8h12.8M8 1.6v12.8" +
                    "M3.6 3.4c2.6 2.6 2.6 6.6 0 9.2M12.4 3.4c-2.6 2.6-2.6 6.6 0 9.2",
            )
    }
}

private val TennisIcon: ImageVector by lazy {
    sportIcon {
        strokePath(SportIconSpec.BALL_CIRCLE)
            .strokePath("M2.6 4.6c3.4 0.6 5 3.4 4.4 9.6M13.4 11.4C10 10.8 8.4 8 9 1.8")
    }
}

private val BaseballIcon: ImageVector by lazy {
    sportIcon {
        strokePath(SportIconSpec.BALL_CIRCLE)
            .strokePath(
                "M4 3c2 3 2 7 0 10M12 3c-2 3-2 7 0 10" +
                    "M4.4 5.6l1.9-0.6M4.4 10.4l1.9 0.6M11.6 5.6l-1.9-0.6M11.6 10.4l-1.9 0.6",
            )
    }
}

private val AmericanFootballIcon: ImageVector by lazy {
    sportIcon {
        strokePath("M2 14C1 7 7 1 14 2c1 7-5 13-12 12z")
            .strokePath("M5.5 10.5l5-5M6.7 7.7l1.6 1.6M8.3 6.1l1.6 1.6")
    }
}

private val SportStyles: Map<String, SportStyle> by lazy {
    mapOf(
        "soccer" to
            SportStyle(
                icon = SoccerIcon,
                accent = Color(0xFF0B6B4B),
                name = Res.string.sport_name_soccer,
            ),
        "cricket" to
            SportStyle(
                icon = CricketIcon,
                accent = Color(0xFF1B4F9C),
                name = Res.string.sport_name_cricket,
            ),
        "basketball" to
            SportStyle(
                icon = BasketballIcon,
                accent = Color(0xFFA8430A),
                name = Res.string.sport_name_basketball,
            ),
        "tennis" to
            SportStyle(
                icon = TennisIcon,
                accent = Color(0xFF4F6B00),
                name = Res.string.sport_name_tennis,
            ),
        "baseball" to
            SportStyle(
                icon = BaseballIcon,
                accent = Color(0xFFA3173A),
                name = Res.string.sport_name_baseball,
            ),
        "american_football" to
            SportStyle(
                icon = AmericanFootballIcon,
                accent = Color(0xFF5B3A8E),
                name = Res.string.sport_name_american_football,
                longName = Res.string.sport_long_name_american_football,
            ),
    )
}

/** Returns the [SportStyle] for a known sport [id], or `null` if unknown. */
fun sportStyle(id: String): SportStyle? = SportStyles[id]
