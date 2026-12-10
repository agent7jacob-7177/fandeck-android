package com.code7.fandeck.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TableGradientTest {
    private val surfaces = listOf(TableTokens.Felt, TableTokens.Linen)

    @Test
    fun everyLayerHasThreeStopsFromZeroToOne() {
        surfaces.flatMap { it.gradientLayers() }.forEach { layer ->
            assertEquals(3, layer.stops.size)
            assertEquals(0f, layer.stops.first().fraction)
            assertEquals(1f, layer.stops.last().fraction)
        }
    }

    @Test
    fun layersGiveTheColoursOfOneGradient() {
        val full = TableTokens.SurfaceEllipse
        surfaces.forEach { surface ->
            val (base, edge) = surface.gradientLayers()
            // How far the inner ellipse reaches, as a fraction of the full one.
            val reach = base.ellipse.radiusX / full.radiusX
            assertEquals(reach, base.ellipse.radiusY / full.radiusY, 1e-6f)
            assertEquals(full, edge.ellipse)
            for (step in 0..100) {
                val at = step / 100f
                val expected = surface.stops.colorAt(at)
                val under = base.stops.colorAt(at / reach)
                val over = edge.stops.colorAt(at)
                val alpha = over.alpha
                assertEquals(expected.red, over.red * alpha + under.red * (1 - alpha), TOLERANCE)
                assertEquals(expected.green, over.green * alpha + under.green * (1 - alpha), TOLERANCE)
                assertEquals(expected.blue, over.blue * alpha + under.blue * (1 - alpha), TOLERANCE)
            }
        }
    }

    @Test
    fun radialBrushCountsThePaddedStops() {
        val short = TableTokens.Felt.stops.take(3)
        assertThrows(IllegalArgumentException::class.java) { short.radialBrush(TableTokens.SurfaceEllipse) }
    }

    @Test
    fun radialBrushRefusesAFourthStop() {
        assertThrows(IllegalArgumentException::class.java) {
            TableTokens.Felt.stops.radialBrush(TableTokens.SurfaceEllipse)
        }
    }

    @Test
    fun circleBrushRefusesAFourthStop() {
        assertThrows(IllegalArgumentException::class.java) {
            circleBrush(0.2f to Color.White, 0.5f to Color.Black, center = Offset.Zero, radius = 1f)
        }
    }

    @Test
    fun noRadialGradientIsMadeAroundTheLimit() {
        val sources = File("../shared/src").walk().filter { it.extension == "kt" }.toList()
        assertTrue(sources.any { it.name == TOKENS_FILE })
        val direct = Regex("""\b(radialGradient|RadialGradientShader|RadialGradient)\b\s*\(""")
        // The platform files of TableTokens make the shader the tokens describe.
        val offenders = sources.filter { !it.name.startsWith("TableTokens") && direct.containsMatchIn(it.readText()) }
        assertEquals(emptyList<File>(), offenders)
    }

    /** The colour a gradient of these stops has at [at], clamped at both ends. */
    private fun List<TableColorStop>.colorAt(at: Float): Color {
        // The pair of stops around [at]; outside them the end colour holds.
        val next = indexOfFirst { it.fraction >= at }.let { if (it < 0) lastIndex else it.coerceAtLeast(1) }
        val from = this[next - 1]
        val to = this[next]
        val part = ((at - from.fraction) / (to.fraction - from.fraction)).coerceIn(0f, 1f)
        return Color(
            red = from.color.red + (to.color.red - from.color.red) * part,
            green = from.color.green + (to.color.green - from.color.green) * part,
            blue = from.color.blue + (to.color.blue - from.color.blue) * part,
            alpha = from.color.alpha + (to.color.alpha - from.color.alpha) * part,
        )
    }

    private companion object {
        // One step of an 8-bit channel.
        const val TOLERANCE = 1f / 255

        const val TOKENS_FILE = "TableTokens.kt"
    }
}
