package com.code7.fandeck.ui.pin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.pin_action_alerts
import com.code7.fandeck.resources.pin_action_off
import com.code7.fandeck.resources.pin_action_quiet
import com.code7.fandeck.resources.pin_desc_alerts
import com.code7.fandeck.resources.pin_desc_off
import com.code7.fandeck.resources.pin_desc_quiet
import com.code7.fandeck.ui.theme.TableTokens
import org.jetbrains.compose.resources.stringResource

/** Sizes of the pin button (`.pin` in `docs/design/card-feel/demo.html`). */
private object PinButtonSpec {
    /** The touch target; the same at font scale 2, as the button holds no text. */
    val Size = 48.dp
    val Glyph = 22.dp
    val BellSize = 19.dp
    val BellGlyph = 12.dp
    const val PIN_SHAPE = "M9 3h6l-1 6 3 3v2h-4v6l-1 1-1-1v-6H7v-2l3-3z"
    const val FILL = 0.10f
    const val LINE = 0.14f
}

/** The small red of the bell: white on it reads at 5.4:1. */
private val BellRed = Color(0xFFB8432F)

/** What the button says: its state and what the next tap does. */
@Composable
fun pinDescription(state: PinState): String =
    stringResource(
        when (state) {
            PinState.OFF -> Res.string.pin_desc_off
            PinState.ALERTS -> Res.string.pin_desc_alerts
            PinState.QUIET -> Res.string.pin_desc_quiet
        },
    )

/** The label of the accessibility action that steps a held card from [state]. */
@Composable
fun pinActionLabel(state: PinState): String =
    stringResource(
        when (state) {
            PinState.OFF -> Res.string.pin_action_off
            PinState.ALERTS -> Res.string.pin_action_alerts
            PinState.QUIET -> Res.string.pin_action_quiet
        },
    )

/**
 * The pin control: an outline pin for [PinState.OFF], a gold filled pin for `QUIET`, and the same
 * with a small red bell for `ALERTS`. The state is in the shape and the bell, not in the colour
 * alone, and the description names it and the next tap. [onClick] steps to the next state.
 */
@Composable
fun PinButton(
    state: PinState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = MaterialTheme.colorScheme.onBackground
    val on = state != PinState.OFF
    val description = pinDescription(state)
    Box(
        modifier =
            modifier
                .size(PinButtonSpec.Size)
                .background(if (on) TableTokens.FoilBright else ink.copy(alpha = PinButtonSpec.FILL), CircleShape)
                .border(1.dp, ink.copy(alpha = if (on) 0f else PinButtonSpec.LINE), CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (on) FilledPin else OutlinePin,
            contentDescription = null,
            modifier = Modifier.size(PinButtonSpec.Glyph),
            tint = if (on) TableTokens.WildcardInk else ink,
        )
        if (state == PinState.ALERTS) {
            PinAlertBell(
                size = PinButtonSpec.BellSize,
                glyphSize = PinButtonSpec.BellGlyph,
                modifier = Modifier.align(Alignment.BottomEnd),
            )
        }
    }
}

/** Small red circle with the white bell icon used on both the open-card pin button and the table card's pin head. */
@Composable
internal fun PinAlertBell(
    size: Dp,
    glyphSize: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(size)
            .background(BellRed, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Bell,
            contentDescription = null,
            modifier = Modifier.size(glyphSize),
            tint = Color.White,
        )
    }
}

private fun icon(block: ImageVector.Builder.() -> ImageVector.Builder): ImageVector =
    ImageVector
        .Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .block()
        .build()

private val FilledPin: ImageVector by lazy {
    icon { addPath(PathParser().parsePathString(PinButtonSpec.PIN_SHAPE).toNodes(), fill = SolidColor(Color.Black)) }
}

private val OutlinePin: ImageVector by lazy {
    icon {
        addPath(
            PathParser().parsePathString(PinButtonSpec.PIN_SHAPE).toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
}

private val Bell: ImageVector by lazy {
    icon {
        addPath(
            PathParser()
                .parsePathString("M12 3a6 6 0 0 0-6 6v5l-2 3h16l-2-3V9a6 6 0 0 0-6-6zm-2 16a2 2 0 0 0 4 0z")
                .toNodes(),
            fill = SolidColor(Color.Black),
        )
    }
}
