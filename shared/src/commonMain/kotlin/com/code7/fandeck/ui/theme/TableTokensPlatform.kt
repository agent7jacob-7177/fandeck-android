package com.code7.fandeck.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.text.font.FontFamily

/**
 * A radial gradient around [center] with radius [radiusX], squeezed vertically to [radiusY]: an
 * ellipse. Android scales the shader with a local matrix; iOS builds the same Skia shader.
 */
internal expect fun ellipticalRadialShader(
    center: Offset,
    radiusX: Float,
    radiusY: Float,
    colors: List<Color>,
    stops: List<Float>,
): Shader

/** Lato Regular and Black, subset to Latin (decision 8). Licence: `docs/licenses/OFL-Lato.txt`. */
internal expect val CardFontFamily: FontFamily
