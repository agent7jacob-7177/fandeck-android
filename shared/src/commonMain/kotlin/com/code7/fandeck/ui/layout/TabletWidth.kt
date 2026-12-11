package com.code7.fandeck.ui.layout

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.code7.fandeck.ui.platform.smallestScreenWidthDp

/** How far content stretches on a tablet (iPad or Android, smallest width 600dp or more). */
internal object TabletWidth {
    const val SMALLEST_DP = 600

    /** Sheets, banners and other reading content: the same as the search results. */
    val Content = 640.dp

    /** The lifted card with its career rail beside it. */
    val Card = 640.dp
    val CardHeight = 900.dp
}

/**
 * On a tablet, takes the whole width but lays what follows out at most [max] wide, in the middle.
 * On a phone, in either orientation, it does nothing. Goes before size and drawing modifiers.
 */
@Composable
internal fun Modifier.tabletWidth(max: Dp = TabletWidth.Content): Modifier =
    if (isTablet()) {
        fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = max).fillMaxWidth()
    } else {
        this
    }

/** [tabletWidth] for a full-screen area: both sides are capped, and the area sits in the centre. */
@Composable
internal fun Modifier.tabletArea(
    maxWidth: Dp,
    maxHeight: Dp,
): Modifier =
    if (isTablet()) {
        fillMaxSize()
            .wrapContentSize(Alignment.Center)
            .widthIn(max = maxWidth)
            .heightIn(max = maxHeight)
            .fillMaxSize()
    } else {
        this
    }

@Composable
private fun isTablet(): Boolean = smallestScreenWidthDp() >= TabletWidth.SMALLEST_DP
