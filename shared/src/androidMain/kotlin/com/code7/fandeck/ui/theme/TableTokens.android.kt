package com.code7.fandeck.ui.theme

import android.graphics.Matrix
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.code7.fandeck.shared.R

internal actual fun ellipticalRadialShader(
    center: Offset,
    radiusX: Float,
    radiusY: Float,
    colors: List<Color>,
    stops: List<Float>,
): Shader {
    val shader = RadialGradientShader(center = center, radius = radiusX, colors = colors, colorStops = stops)
    shader.setLocalMatrix(Matrix().apply { setScale(1f, radiusY / radiusX, center.x, center.y) })
    return shader
}

internal actual val CardFontFamily: FontFamily =
    FontFamily(
        Font(R.font.lato_regular, FontWeight.Normal),
        Font(R.font.lato_black, FontWeight.Black),
    )
