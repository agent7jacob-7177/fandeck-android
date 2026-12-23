package com.code7.fandeck.ui.table

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.table_sport_all
import com.code7.fandeck.resources.table_sport_filter
import com.code7.fandeck.ui.theme.TableTokens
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
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .selectableGroup()
                .semantics { contentDescription = filter }
                .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        SportChip(stringResource(Res.string.table_sport_all), null, chips.selected == null, "sport-chip-all") {
            onChoose(null)
        }
        chips.sports.forEach { sport ->
            val style = sportStyle(sport) ?: return@forEach
            SportChip(stringResource(style.name), style, chips.selected == sport, "sport-chip-$sport") {
                onChoose(sport)
            }
        }
    }
}

@Composable
private fun SportChip(
    label: String,
    style: com.code7.fandeck.ui.theme.SportStyle?,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .height(48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .testTag(tag)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (selected) colors.primary else colors.surface.copy(alpha = 0f),
            contentColor = if (selected) colors.onPrimary else colors.onBackground,
            border = if (selected) null else BorderStroke(1.dp, colors.onBackground.copy(alpha = 0.5f)),
            modifier = Modifier.height(32.dp),
        ) {
            Row(
                Modifier.padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (style != null) Icon(style.icon, contentDescription = null, modifier = Modifier.size(15.dp))
                Text(
                    label,
                    style =
                        TextStyle(
                            fontFamily = TableTokens.CardFont,
                            fontWeight = if (selected) FontWeight.Black else FontWeight.Normal,
                            fontSize = 12.5.sp,
                        ),
                    maxLines = 1,
                )
            }
        }
    }
}
