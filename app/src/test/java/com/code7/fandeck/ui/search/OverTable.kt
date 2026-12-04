package com.code7.fandeck.ui.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.code7.fandeck.ui.table.TableContent
import com.code7.fandeck.ui.table.TableSamples
import com.code7.fandeck.ui.table.TableUiState
import com.code7.fandeck.ui.table.underSearch

/** Search as the app shows it (task 420): over the dealt table, which lies blurred behind. */
@Composable
fun OverTable(search: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        TableContent(
            state = TableUiState.Dealt(number = 1, seed = 7L, cards = TableSamples.cards(), notice = null),
            onSearch = {},
            onDealAgain = {},
            onCardClick = {},
            onDismissNotice = {},
            modifier = Modifier.underSearch(),
            reduceMotion = true,
        )
        search()
    }
}
