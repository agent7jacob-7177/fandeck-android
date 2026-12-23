package com.code7.fandeck.ui.table

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.code7.fandeck.data.settings.DeckChoice
import com.code7.fandeck.domain.table.DeckOptions
import com.code7.fandeck.domain.table.DeckPack
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.deck_all_teams
import com.code7.fandeck.resources.deck_close
import com.code7.fandeck.resources.deck_done
import com.code7.fandeck.resources.deck_featured
import com.code7.fandeck.resources.deck_featured_detail
import com.code7.fandeck.resources.deck_note_description
import com.code7.fandeck.resources.deck_note_team
import com.code7.fandeck.resources.deck_pack_detail
import com.code7.fandeck.resources.deck_sheet_subtitle
import com.code7.fandeck.resources.deck_sheet_title
import com.code7.fandeck.resources.deck_team_label
import com.code7.fandeck.ui.layout.tabletWidth
import com.code7.fandeck.ui.platform.BackHandler
import com.code7.fandeck.ui.theme.TableTokens
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The deck choice (task 534) over [content]: the featured deck, or a downloaded pack such as World
 * Cup 2026, all of it or one team. Nothing is shown while [options] is null. Deal hands the picked
 * deck to [onChoose] and closes; back, Close and the scrim close without a change.
 */
@Composable
fun DeckSheetHost(
    options: DeckOptions?,
    onChoose: (DeckChoice) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxSize()) {
        Box(if (options != null) Modifier.blur(DeckSpec.Blur).clearAndSetSemantics {} else Modifier) { content() }
        if (options != null) {
            BackHandler(onBack = onDismiss)
            DeckScrim(onDismiss)
            DeckSheet(
                options = options,
                onDeal = { picked ->
                    if (picked != options.current) onChoose(picked)
                    onDismiss()
                },
                modifier = Modifier.align(Alignment.BottomCenter).statusBarsPadding().tabletWidth(),
            )
        }
    }
}

@Composable
private fun DeckScrim(onDismiss: () -> Unit) {
    val label = stringResource(Res.string.deck_close)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = DeckSpec.SCRIM_ALPHA))
            .pointerInput(onDismiss) { detectTapGestures { onDismiss() } }
            .semantics {
                onClick(label) {
                    onDismiss()
                    true
                }
            },
    )
}

/** The sheet itself; tests draw it directly through [DeckSheetHost]. */
@Composable
internal fun DeckSheet(
    options: DeckOptions,
    onDeal: (DeckChoice) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val title = stringResource(Res.string.deck_sheet_title)
    var packId by rememberSaveable(options.current) { mutableStateOf(options.current.packId) }
    var team by rememberSaveable(options.current) { mutableStateOf(options.current.team) }
    Column(
        modifier
            .fillMaxWidth()
            .background(
                colors.onSurface.copy(alpha = DeckSpec.SHEET_TINT).compositeOver(colors.surface),
                RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            ).pointerInput(Unit) { detectTapGestures {} }
            .semantics { paneTitle = title }
            .navigationBarsPadding()
            .padding(start = 20.dp, top = 10.dp, end = 20.dp, bottom = 26.dp),
    ) {
        // The choices scroll (48 teams on a small phone); Deal stays in view under them.
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            DeckChoices(options, packId, team, { packId = it }, { team = it })
        }
        Button(
            onClick = { onDeal(DeckChoice(packId, team.takeIf { packId != null })) },
            modifier =
                Modifier
                    .align(Alignment.End)
                    .padding(top = 14.dp)
                    .heightIn(min = DeckSpec.Touch)
                    .testTag("deck-done-button"),
        ) {
            Text(stringResource(Res.string.deck_done), style = DeckText.Button)
        }
    }
}

/** The handle, title and the radio rows, with the team chips under the picked pack. */
@Composable
private fun ColumnScope.DeckChoices(
    options: DeckOptions,
    packId: String?,
    team: String?,
    onPack: (String?) -> Unit,
    onTeam: (String?) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).background(colors.outline, CircleShape))
    Spacer(Modifier.height(14.dp))
    Text(
        stringResource(Res.string.deck_sheet_title),
        Modifier.semantics { heading() },
        style = DeckText.Title,
        color = colors.onSurface,
    )
    Text(
        text = stringResource(Res.string.deck_sheet_subtitle),
        modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
        style = DeckText.Subtitle,
        color = colors.onSurfaceVariant,
    )
    DeckRow(
        title = stringResource(Res.string.deck_featured),
        detail = stringResource(Res.string.deck_featured_detail),
        selected = packId == null,
        modifier = Modifier.testTag("deck-option-0"),
    ) {
        onPack(null)
        onTeam(null)
    }
    options.packs.forEachIndexed { index, pack ->
        DeckRow(
            title = pack.title,
            detail = pluralStringResource(Res.plurals.deck_pack_detail, pack.teams.size, pack.teams.size),
            selected = packId == pack.packId,
            modifier = Modifier.testTag("deck-option-${index + 1}"),
        ) {
            if (packId != pack.packId) onTeam(null)
            onPack(pack.packId)
        }
        if (packId == pack.packId && pack.teams.isNotEmpty()) TeamChips(pack, team, onTeam)
    }
}

/** One deck: a radio row, the whole row tappable. */
@Composable
private fun DeckRow(
    title: String,
    detail: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onSelect: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = DeckSpec.Touch)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(title, style = DeckText.Label, color = colors.onSurface)
            Text(detail, style = DeckText.Subtitle, color = colors.onSurfaceVariant)
        }
    }
}

/** "All teams" and one chip per team of [pack]; [team] null is all of them. */
@Composable
private fun TeamChips(
    pack: DeckPack,
    team: String?,
    onTeam: (String?) -> Unit,
) {
    Column(Modifier.padding(start = DeckSpec.ChipIndent)) {
        Text(
            stringResource(Res.string.deck_team_label),
            Modifier.semantics { heading() },
            style = DeckText.Subtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TeamChip(stringResource(Res.string.deck_all_teams), team == null, Modifier.testTag("deck-team-0")) {
                onTeam(null)
            }
            pack.teams.forEachIndexed { index, name ->
                TeamChip(name, team == name, Modifier.testTag("deck-team-${index + 1}")) { onTeam(name) }
            }
        }
    }
}

@Composable
private fun TeamChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    FilterChip(
        modifier = modifier,
        selected = selected,
        onClick = onClick,
        label = { Text(label, Modifier.padding(vertical = 4.dp), style = DeckText.Chip) },
    )
}

/**
 * The note in the table's corner while a downloaded deck is in use (`World Cup 2026 · Argentina`),
 * beside the deck in the band no card lies in. Tapping it opens the deck sheet.
 */
@Composable
internal fun DeckNote(
    label: DeckLabel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val text = label.team?.let { stringResource(Res.string.deck_note_team, label.title, it) } ?: label.title
    val description = stringResource(Res.string.deck_note_description, text)
    val shape = RoundedCornerShape(DeckSpec.NoteCorner)
    // A share of the width beside the deck, so the note never reaches it; long names wrap.
    Box(
        modifier
            .windowInsetsPadding(WindowInsets.systemBars)
            .fillMaxWidth(DeckSpec.NOTE_WIDTH)
            .padding(end = 8.dp, bottom = 4.dp),
        contentAlignment = Alignment.BottomEnd,
    ) {
        Box(
            Modifier
                .widthIn(min = DeckSpec.Touch)
                .heightIn(min = DeckSpec.Touch)
                .clickable(role = Role.Button, onClick = onClick)
                .testTag("table-deck-note")
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                modifier =
                    Modifier
                        .clearAndSetSemantics {}
                        .background(colors.surface.copy(alpha = DeckSpec.NOTE_FILL), shape)
                        .border(1.dp, colors.tertiary.copy(alpha = DeckSpec.NOTE_LINE), shape)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                style = DeckText.Note,
                color = colors.onSurface,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private object DeckSpec {
    const val SCRIM_ALPHA = 0.55f
    const val SHEET_TINT = 0.06f
    const val NOTE_FILL = 0.85f
    const val NOTE_LINE = 0.6f
    val Blur = 6.dp
    val Touch = 48.dp
    val ChipIndent = 34.dp
    val NoteCorner = 12.dp

    /** The share of the table's width the note may take: it leaves the middle of the bottom band to the deck. */
    const val NOTE_WIDTH = 0.34f
}

private object DeckText {
    val Title = of(17.sp, FontWeight.Black)
    val Label = of(13.sp, FontWeight.Black)
    val Button = of(13.sp, FontWeight.Black)
    val Chip = of(11.5.sp, FontWeight.Bold)
    val Note = of(12.sp, FontWeight.Bold)
    val Subtitle = of(12.sp, FontWeight.Normal)

    private fun of(
        size: TextUnit,
        weight: FontWeight,
    ) = TextStyle(fontFamily = TableTokens.CardFont, fontSize = size, fontWeight = weight)
}
