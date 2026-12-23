package com.code7.fandeck.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.code7.fandeck.ui.feedback.ProvideCardFeedback
import com.code7.fandeck.ui.navigation.CardLink
import com.code7.fandeck.ui.navigation.FanDeckNavHost
import com.code7.fandeck.ui.navigation.NavFactories
import com.code7.fandeck.ui.theme.FanDeckTheme

/**
 * The app's root composable on Android and iOS: the theme and the table's navigation. A non-null
 * [link] (a tapped notification) lifts that card; [onLinkHandled] then clears it.
 * [startSearch] opens search with that term at launch (see [FanDeckNavHost]).
 */
@Composable
fun App(
    link: CardLink? = null,
    onLinkHandled: () -> Unit = {},
    startSearch: String? = null,
) {
    FanDeckTheme {
        ProvideCardFeedback {
            FanDeckNavHost(
                link = link,
                onLinkHandled = onLinkHandled,
                startSearch = startSearch,
                factories = remember { NavFactories(sports = AppViewModelFactory.sports()) },
            )
        }
    }
}
