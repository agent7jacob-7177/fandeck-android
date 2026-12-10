package com.code7.fandeck.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import com.code7.fandeck.resources.Res
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import org.jetbrains.compose.resources.ExperimentalResourceApi
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.posix.memcpy

/**
 * On iOS the gradient stays a circle of radius [radiusX]: Compose Multiplatform 1.13 has no public
 * way to give a shader a local matrix (Android squeezes it to the ellipse). The colours and stops
 * are the same.
 */
internal actual fun ellipticalRadialShader(
    center: Offset,
    radiusX: Float,
    radiusY: Float,
    colors: List<Color>,
    stops: List<Float>,
): Shader = RadialGradientShader(center = center, radius = radiusX, colors = colors, colorStops = stops)

/**
 * The card font from the app bundle's Compose resources (the same files Android loads as
 * `R.font`), read once; the system font if they are missing (as in unit tests).
 */
internal actual val CardFontFamily: FontFamily by lazy {
    val regular = fontBytes("font/lato_regular.ttf")
    val black = fontBytes("font/lato_black.ttf")
    if (regular == null || black == null) {
        FontFamily.Default
    } else {
        FontFamily(
            Font("lato_regular", regular, FontWeight.Normal),
            Font("lato_black", black, FontWeight.Black),
        )
    }
}

@OptIn(ExperimentalResourceApi::class, ExperimentalForeignApi::class)
private fun fontBytes(path: String): ByteArray? =
    NSURL.URLWithString(Res.getUri(path))?.let(NSData::dataWithContentsOfURL)?.let { data ->
        ByteArray(data.length.toInt()).also { bytes ->
            if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
        }
    }
