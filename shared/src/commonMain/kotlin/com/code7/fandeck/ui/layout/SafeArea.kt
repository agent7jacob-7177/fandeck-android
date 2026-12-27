package com.code7.fandeck.ui.layout

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Pads by the system bars and the display cutout on [sides], all of them by default: the system
 * may keep a column at a side edge (the iPhone Duo's clock and Wi-Fi), not only bars at the top and
 * bottom (task 2881). Put it after a background, so that stays full-bleed.
 */
@Composable
internal fun Modifier.safeAreaPadding(
    sides: WindowInsetsSides = WindowInsetsSides.Horizontal + WindowInsetsSides.Vertical,
): Modifier = windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(sides))

/** [safeAreaPadding] for what hangs from the top: not the bottom edge. */
@Composable
internal fun Modifier.safeTopPadding(): Modifier = safeAreaPadding(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

/** [safeAreaPadding] for what lies at the bottom: not the top edge. */
@Composable
internal fun Modifier.safeBottomPadding(): Modifier =
    safeAreaPadding(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
