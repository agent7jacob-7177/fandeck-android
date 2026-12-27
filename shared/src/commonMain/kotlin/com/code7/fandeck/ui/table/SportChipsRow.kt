package com.code7.fandeck.ui.table

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.table_sport_all
import com.code7.fandeck.resources.table_sport_filter
import com.code7.fandeck.ui.layout.fadeAtSideInsets
import com.code7.fandeck.ui.theme.sportStyle
import org.jetbrains.compose.resources.stringResource

/**
 * The sport filter of the table (`screens.html` screen 3): "All" and one chip per sport in [chips],
 * the chosen one filled. Each chip says its sport in words next to its icon, never by colour alone.
 */
@Composable
internal fun SportChipsRow(
    chips: SportChips,
    onChoose: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val filter = stringResource(Res.string.table_sport_filter)
    val scroll = rememberScrollState()
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                // The row shares its line with a side column's clock, so it stays beside it (task 2914).
                .fadeAtSideInsets(scroll)
                .horizontalScroll(scroll)
                .selectableGroup()
                .semantics { contentDescription = filter }
                .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val all = stringResource(Res.string.table_sport_all)
        SportChip(all, all, null, chips.selected == null, "sport-chip-all") { onChoose(null) }
        chips.sports.forEach { sport ->
            val style = sportStyle(sport) ?: return@forEach
            val name = stringResource(style.name)
            SportChip(name, stringResource(style.longName), style, chips.selected == sport, "sport-chip-$sport") {
                onChoose(sport)
            }
        }
    }
}
