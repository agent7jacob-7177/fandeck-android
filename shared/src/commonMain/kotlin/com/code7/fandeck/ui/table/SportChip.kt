package com.code7.fandeck.ui.table

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.code7.fandeck.ui.feedback.FeedbackEvent
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.theme.SportStyle
import com.code7.fandeck.ui.theme.TableTokens

/**
 * One chip of a sport filter, on the table and in search: [label] in words next to the sport's icon,
 * the chosen one filled, never colour alone. Screen readers read [accessibilityLabel], the long
 * sport name. [style] is null for "All".
 */
@Composable
internal fun SportChip(
    label: String,
    accessibilityLabel: String,
    style: SportStyle?,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val feedback = LocalCardFeedback.current
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton) {
                feedback.play(FeedbackEvent.SELECT)
                onClick()
            }
            // Screen readers get the long sport name; the chip shows the short one.
            .then(
                if (accessibilityLabel !=
                    label
                ) {
                    Modifier.semantics { contentDescription = accessibilityLabel }
                } else {
                    Modifier
                },
            ).testTag(tag)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (selected) colors.primary else colors.surface.copy(alpha = 0f),
            contentColor = if (selected) colors.onPrimary else colors.onBackground,
            border = if (selected) null else BorderStroke(1.dp, colors.onBackground.copy(alpha = 0.7f)),
            modifier =
                Modifier.heightIn(min = 32.dp).then(
                    if (accessibilityLabel !=
                        label
                    ) {
                        Modifier.clearAndSetSemantics {}
                    } else {
                        Modifier
                    },
                ),
        ) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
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
