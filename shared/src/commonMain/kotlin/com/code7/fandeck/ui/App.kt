package com.code7.fandeck.ui

import androidx.compose.runtime.Composable
import com.code7.fandeck.ui.navigation.FanDeckNavHost
import com.code7.fandeck.ui.theme.FanDeckTheme

/**
 * The app's root composable on Android and iOS: the theme and the table's navigation. A non-null
 * [linkedCardId] (a tapped notification) lifts that card; [onLinkHandled] then clears it.
 */
@Composable
fun App(
    linkedCardId: String? = null,
    onLinkHandled: () -> Unit = {},
) {
    FanDeckTheme {
        FanDeckNavHost(linkedCardId = linkedCardId, onLinkHandled = onLinkHandled)
    }
}
