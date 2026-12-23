package com.code7.fandeck.ui.table

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.code7.fandeck.ui.theme.TableTokens

/** Sizes and timings of the hold ring (`main.html` screen 8). */
internal object PinSpec {
    /** How long a card is held before its pin steps. */
    const val HOLD_MILLIS = 600L

    // The ring starts a moment after the press, so a tap does not flash it, and is full at HOLD_MILLIS.
    const val RING_DELAY_MILLIS = 100
    const val HOLD_SCALE = 1.1f
    const val FULL_TURN = 360f
    const val TOP_OF_RING = -90f
    val RingSize = 64.dp
    val RingWidth = 5.dp
}

/**
 * While [source] is pressed, an amber ring fills over the card and the card comes up a little
 * (`.holdring`, `.card.hold`). With [reduceMotion] only the ring is drawn.
 */
@Composable
internal fun Modifier.holdRing(
    source: InteractionSource,
    reduceMotion: Boolean,
): Modifier {
    val pressed by source.collectIsPressedAsState()
    val progress = remember { Animatable(0f) }
    LaunchedEffect(pressed) {
        if (pressed) {
            val millis = PinSpec.HOLD_MILLIS.toInt() - PinSpec.RING_DELAY_MILLIS
            progress.animateTo(1f, tween(millis, PinSpec.RING_DELAY_MILLIS, LinearEasing))
        } else {
            progress.snapTo(0f)
        }
    }
    return this
        .zIndex(if (pressed) 1f else 0f)
        .graphicsLayer {
            val scale = if (reduceMotion) 1f else lerp(1f, PinSpec.HOLD_SCALE, progress.value)
            scaleX = scale
            scaleY = scale
        }.drawWithContent {
            drawContent()
            if (progress.value > 0f) {
                val diameter = (PinSpec.RingSize - PinSpec.RingWidth).toPx()
                drawArc(
                    color = TableTokens.FoilBright,
                    startAngle = PinSpec.TOP_OF_RING,
                    sweepAngle = PinSpec.FULL_TURN * progress.value,
                    useCenter = false,
                    topLeft = Offset((size.width - diameter) / 2, (size.height - diameter) / 2),
                    size = Size(diameter, diameter),
                    style = Stroke(PinSpec.RingWidth.toPx()),
                )
            }
        }
}
