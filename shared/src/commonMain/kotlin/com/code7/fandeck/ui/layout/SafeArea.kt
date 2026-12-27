package com.code7.fandeck.ui.layout

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val FadeWidth = 32.dp

/**
 * Pads by the system bars and the display cutout on [sides], all of them by default: the system
 * may keep a column at a side edge (the iPhone Duo's clock and Wi-Fi), not only bars at the top and
 * bottom (task 2881). Put it after a background, so that stays full-bleed.
 */
@Composable
internal fun Modifier.safeAreaPadding(
    sides: WindowInsetsSides = WindowInsetsSides.Horizontal + WindowInsetsSides.Vertical,
): Modifier = windowInsetsPadding(safeInsets().only(sides))

@Composable
private fun safeInsets(): WindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)

/** [safeAreaPadding] for the side edges only. */
@Composable
internal fun Modifier.safeSidePadding(): Modifier = safeAreaPadding(WindowInsetsSides.Horizontal)

/** What [safeSidePadding] pads by, for a row that takes it as content padding to reach the screen edge. */
@Composable
internal fun safeSideValues(): PaddingValues = safeInsets().only(WindowInsetsSides.Horizontal).asPaddingValues()

/** The two side insets together: what [safeSidePadding] takes from the width. */
@Composable
internal fun safeSideWidth(): Dp {
    val sides = safeSideValues()
    val direction = LocalLayoutDirection.current
    return sides.calculateLeftPadding(direction) + sides.calculateRightPadding(direction)
}

/**
 * Fades out the items of a horizontally scrolling row where they are cut off beside a side inset:
 * such a row stays [safeSidePadding]-ed, and without the fade it looks sliced off. It goes before
 * the scroll, so that it covers the viewport. Without a side inset it does nothing.
 */
@Composable
internal fun Modifier.fadeAtSideInsets(scroll: ScrollableState): Modifier {
    val insets = safeInsets()
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val left = insets.getLeft(density, direction) > 0
    val right = insets.getRight(density, direction) > 0
    if (!left && !right) return this
    val rtl = direction == LayoutDirection.Rtl
    // Offscreen, so that DstIn takes from the row alone and not from what lies under it.
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val width = FadeWidth.toPx()
        val strip = Size(width, size.height)
        if (left && if (rtl) scroll.canScrollForward else scroll.canScrollBackward) {
            val brush = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), 0f, width)
            drawRect(brush, size = strip, blendMode = BlendMode.DstIn)
        }
        if (right && if (rtl) scroll.canScrollBackward else scroll.canScrollForward) {
            val start = size.width - width
            val brush = Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), start, size.width)
            drawRect(brush, Offset(start, 0f), strip, blendMode = BlendMode.DstIn)
        }
    }
}

/** [safeAreaPadding] for what hangs from the top: not the bottom edge. */
@Composable
internal fun Modifier.safeTopPadding(): Modifier = safeAreaPadding(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

/** [safeAreaPadding] for what lies at the bottom: not the top edge. */
@Composable
internal fun Modifier.safeBottomPadding(): Modifier =
    safeAreaPadding(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
