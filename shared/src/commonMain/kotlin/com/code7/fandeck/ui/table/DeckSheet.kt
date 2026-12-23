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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.code7.fandeck.data.settings.DeckChoice
import com.code7.fandeck.domain.table.DeckGroup
import com.code7.fandeck.domain.table.DeckOptions
import com.code7.fandeck.domain.table.DeckPack
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.deck_all_stars
import com.code7.fandeck.resources.deck_all_stars_detail
import com.code7.fandeck.resources.deck_all_teams
import com.code7.fandeck.resources.deck_close
import com.code7.fandeck.resources.deck_done
import com.code7.fandeck.resources.deck_download_failed
import com.code7.fandeck.resources.deck_downloading
import com.code7.fandeck.resources.deck_downloads_when_dealt
import com.code7.fandeck.resources.deck_featured
import com.code7.fandeck.resources.deck_featured_detail
import com.code7.fandeck.resources.deck_group_collapse
import com.code7.fandeck.resources.deck_group_collapsed
import com.code7.fandeck.resources.deck_group_count
import com.code7.fandeck.resources.deck_group_expand
import com.code7.fandeck.resources.deck_group_expanded
import com.code7.fandeck.resources.deck_note_description
import com.code7.fandeck.resources.deck_note_team
import com.code7.fandeck.resources.deck_pack_detail
import com.code7.fandeck.resources.deck_sheet_subtitle
import com.code7.fandeck.resources.deck_sheet_subtitle_multi
import com.code7.fandeck.resources.deck_sheet_title
import com.code7.fandeck.resources.deck_soccer_stars
import com.code7.fandeck.resources.deck_team_label
import com.code7.fandeck.ui.feedback.FeedbackEvent
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.layout.tabletWidth
import com.code7.fandeck.ui.platform.BackHandler
import com.code7.fandeck.ui.theme.TableTokens
import com.code7.fandeck.ui.theme.sportStyle
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The deck choice (task 534) over [content]: the featured deck, or a pack grouped by sport
 * (`screens.html` screen 4, task 2043), all of it or one team. Nothing is shown while [options]
 * is null. Deal hands the picked deck to [onChoose] and closes once ready; back, Close and the
 * scrim close without a change.
 */
@Composable
fun DeckSheetHost(
    options: DeckOptions?,
    onChoose: (DeckChoice) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    downloadState: DeckDownloadState = DeckDownloadState.Idle,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxSize()) {
        Box(if (options != null) Modifier.blur(DeckSpec.Blur).clearAndSetSemantics {} else Modifier) { content() }
        if (options != null) {
            BackHandler(onBack = onDismiss)
            DeckScrim(onDismiss)
            val packMap = remember(options) { options.packs.associateBy { it.packId } }
            val feedback = LocalCardFeedback.current
            DeckSheet(
                options = options,
                downloadState = downloadState,
                onDeal = { picked ->
                    val pack = picked.packId?.let(packMap::get)
                    if (pack != null && !pack.installed) {
                        feedback.play(FeedbackEvent.SELECT)
                        onChoose(picked)
                    } else {
                        if (picked != options.current) {
                            feedback.play(FeedbackEvent.SELECT)
                            onChoose(picked)
                        }
                        onDismiss()
                    }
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
    downloadState: DeckDownloadState = DeckDownloadState.Idle,
) {
    val colors = MaterialTheme.colorScheme
    val title = stringResource(Res.string.deck_sheet_title)
    var packId by rememberSaveable(options.current) { mutableStateOf(options.current.packId) }
    var team by rememberSaveable(options.current) { mutableStateOf(options.current.team) }
    val initialExpanded = remember(options) { DeckSpec.defaultExpanded(options) }
    var expandedCsv by rememberSaveable(options.current) { mutableStateOf(initialExpanded) }
    val expandedSports = remember(expandedCsv) { expandedCsv.split(',').filter { it.isNotEmpty() }.toSet() }
    val downloading = downloadState is DeckDownloadState.Downloading
    val failed = downloadState is DeckDownloadState.Failed && downloadState.packId == packId

    Column(
        modifier
            .fillMaxWidth()
            .background(
                colors.onSurface.copy(alpha = DeckSpec.SHEET_TINT).compositeOver(colors.surface),
                RoundedCornerShape(topStart = DeckSpec.SheetCorner, topEnd = DeckSpec.SheetCorner),
            ).pointerInput(Unit) { detectTapGestures {} }
            .semantics { paneTitle = title }
            .navigationBarsPadding()
            .padding(start = 20.dp, top = 10.dp, end = 20.dp, bottom = 26.dp),
    ) {
        // The choices scroll (48 teams on a small phone); Deal stays in view under them.
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            DeckChoices(
                options = options,
                packId = packId,
                team = team,
                expandedSports = expandedSports,
                enabled = !downloading,
                onPack = { packId = it },
                onTeam = { team = it },
                onToggleSport = { sport ->
                    val next = if (sport in expandedSports) expandedSports - sport else expandedSports + sport
                    expandedCsv = next.joinToString(",")
                },
            )
        }
        if (failed) {
            Text(
                text = stringResource(Res.string.deck_download_failed),
                modifier = Modifier.padding(top = 10.dp).testTag("deck-download-error"),
                style = DeckText.Subtitle,
                color = colors.error,
            )
        }
        DeckActionRow(downloading = downloading) {
            onDeal(DeckChoice(packId, team.takeIf { packId != null }))
        }
    }
}

@Composable
private fun ColumnScope.DeckActionRow(
    downloading: Boolean,
    onDeal: () -> Unit,
) {
    val buttonModifier = Modifier.heightIn(min = DeckSpec.Touch).testTag("deck-done-button")
    if (!downloading) {
        Button(
            onClick = onDeal,
            modifier = Modifier.align(Alignment.End).padding(top = 14.dp).then(buttonModifier),
        ) {
            Text(stringResource(Res.string.deck_done), style = DeckText.Button)
        }
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).testTag("deck-downloading"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(Modifier.size(DeckSpec.ProgressSize), strokeWidth = 2.dp)
            Text(
                text = stringResource(Res.string.deck_downloading),
                style = DeckText.Subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Button(onClick = onDeal, enabled = false, modifier = buttonModifier) {
            Text(stringResource(Res.string.deck_done), style = DeckText.Button)
        }
    }
}

/** The handle, title and the radio rows, either flat soccer decks or grouped by sport. */
@Composable
private fun ColumnScope.DeckChoices(
    options: DeckOptions,
    packId: String?,
    team: String?,
    expandedSports: Set<String>,
    enabled: Boolean,
    onPack: (String?) -> Unit,
    onTeam: (String?) -> Unit,
    onToggleSport: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val grouped = options.groups.isNotEmpty()
    Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).background(colors.outline, CircleShape))
    Spacer(Modifier.height(14.dp))
    Text(
        stringResource(Res.string.deck_sheet_title),
        Modifier.semantics { heading() },
        style = DeckText.Title,
        color = colors.onSurface,
    )
    Text(
        text = stringResource(if (grouped) Res.string.deck_sheet_subtitle_multi else Res.string.deck_sheet_subtitle),
        modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
        style = DeckText.Subtitle,
        color = colors.onSurfaceVariant,
    )
    val selectPack: (String?) -> Unit = { picked ->
        if (packId != picked) onTeam(null)
        onPack(picked)
    }
    DeckRow(
        title = stringResource(if (grouped) Res.string.deck_all_stars else Res.string.deck_featured),
        detail = stringResource(if (grouped) Res.string.deck_all_stars_detail else Res.string.deck_featured_detail),
        selected = packId == null,
        enabled = enabled,
        modifier = Modifier.testTag("deck-option-0"),
    ) { selectPack(null) }
    if (!grouped) {
        options.packs.forEachIndexed { index, pack ->
            DeckRow(
                title = pack.title,
                detail = pluralStringResource(Res.plurals.deck_pack_detail, pack.teams.size, pack.teams.size),
                selected = packId == pack.packId,
                enabled = enabled,
                modifier = Modifier.testTag("deck-option-${index + 1}"),
            ) { selectPack(pack.packId) }
            if (packId == pack.packId && pack.teams.isNotEmpty()) {
                TeamChips(pack, team, onTeam, indent = DeckSpec.ChipIndent)
            }
        }
    } else {
        options.groups.forEach { group ->
            DeckGroupSection(
                group = group,
                expanded = group.sport in expandedSports,
                selectedPackId = packId,
                selectedTeam = team,
                enabled = enabled,
                onToggle = { onToggleSport(group.sport) },
                onSelectPack = selectPack,
                onSelectTeam = onTeam,
            )
        }
    }
}

@Composable
private fun DeckGroupSection(
    group: DeckGroup,
    expanded: Boolean,
    selectedPackId: String?,
    selectedTeam: String?,
    enabled: Boolean,
    onToggle: () -> Unit,
    onSelectPack: (String) -> Unit,
    onSelectTeam: (String?) -> Unit,
) {
    val style = sportStyle(group.sport) ?: return
    val colors = MaterialTheme.colorScheme
    HorizontalDivider(color = colors.outlineVariant)
    DeckGroupHeader(group, style, expanded, enabled, onToggle)
    if (!expanded) return
    group.packs.forEach { pack ->
        val title = pack.title.ifEmpty { stringResource(Res.string.deck_soccer_stars) }
        val detail =
            when {
                !pack.installed -> {
                    stringResource(Res.string.deck_downloads_when_dealt)
                }

                pack.teams.isNotEmpty() -> {
                    pluralStringResource(Res.plurals.deck_pack_detail, pack.teams.size, pack.teams.size)
                }

                else -> {
                    null
                }
            }
        DeckRow(
            title = title,
            detail = detail,
            selected = selectedPackId == pack.packId,
            enabled = enabled,
            modifier = Modifier.padding(start = DeckSpec.ChipIndent).testTag("deck-option-${pack.packId}"),
        ) { onSelectPack(pack.packId) }
        if (selectedPackId == pack.packId && pack.teams.isNotEmpty()) {
            TeamChips(pack, selectedTeam, onSelectTeam, indent = DeckSpec.GroupChipIndent)
        }
    }
}

@Composable
private fun DeckGroupHeader(
    group: DeckGroup,
    style: com.code7.fandeck.ui.theme.SportStyle,
    expanded: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val countLabel = pluralStringResource(Res.plurals.deck_group_count, group.packs.size, group.packs.size)
    val stateLabel = stringResource(if (expanded) Res.string.deck_group_expanded else Res.string.deck_group_collapsed)
    val clickLabel = stringResource(if (expanded) Res.string.deck_group_collapse else Res.string.deck_group_expand)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = DeckSpec.Touch)
                .clickable(enabled = enabled, onClickLabel = clickLabel, onClick = onToggle)
                .semantics { stateDescription = stateLabel }
                .testTag("deck-group-${group.sport}")
                .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DeckSpec.GroupGap),
    ) {
        Box(
            Modifier
                .size(DeckSpec.GroupIconBox)
                .background(style.accent, RoundedCornerShape(DeckSpec.GroupIconCorner)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(style.icon, contentDescription = null, Modifier.size(DeckSpec.GroupIconSize), tint = Color.White)
        }
        Text(
            text = stringResource(style.longName),
            modifier = Modifier.weight(1f),
            style = DeckText.GroupTitle,
            color = colors.onSurface,
        )
        Text(text = countLabel, style = DeckText.Subtitle, color = colors.onSurfaceVariant)
        Icon(
            imageVector = if (expanded) DeckSpec.ChevronUp else DeckSpec.ChevronDown,
            contentDescription = null,
            modifier = Modifier.size(DeckSpec.ChevronSize),
            tint = colors.onSurfaceVariant,
        )
    }
}

/** One deck: a radio row, the whole row tappable. */
@Composable
private fun DeckRow(
    title: String,
    detail: String?,
    selected: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onSelect: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = DeckSpec.Touch)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column(Modifier.weight(1f)) {
            Text(title, style = DeckText.Label, color = colors.onSurface)
            if (detail != null) Text(detail, style = DeckText.Subtitle, color = colors.onSurfaceVariant)
        }
    }
}

/** "All teams" and one chip per team of [pack]; [team] null is all of them. */
@Composable
private fun TeamChips(
    pack: DeckPack,
    team: String?,
    onTeam: (String?) -> Unit,
    indent: Dp,
) {
    Column(Modifier.padding(start = indent)) {
        Text(
            stringResource(Res.string.deck_team_label),
            Modifier.semantics { heading() },
            style = DeckText.Subtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val allLabel = stringResource(Res.string.deck_all_teams)
            val entries = listOf(null to allLabel) + pack.teams.map { it to it }
            entries.forEachIndexed { index, (value, label) ->
                FilterChip(
                    modifier = Modifier.testTag("deck-team-$index"),
                    selected = team == value,
                    onClick = { onTeam(value) },
                    label = { Text(label, Modifier.padding(vertical = 4.dp), style = DeckText.Chip) },
                )
            }
        }
    }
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
    val title = label.title.ifEmpty { stringResource(Res.string.deck_soccer_stars) }
    val text = label.team?.let { stringResource(Res.string.deck_note_team, title, it) } ?: title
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
    const val CHEVRON_VIEWPORT = 16
    const val CHEVRON_STROKE = 1.8f
    val SheetCorner = 26.dp
    val Blur = 6.dp
    val Touch = 48.dp
    val ChipIndent = 34.dp
    val GroupChipIndent = 64.dp
    val GroupGap = 10.dp
    val GroupIconBox = 26.dp
    val GroupIconSize = 16.dp
    val GroupIconCorner = 7.dp
    val ChevronSize = 16.dp
    val ProgressSize = 16.dp
    val NoteCorner = 12.dp

    /** The share of the table's width the note may take: it leaves the middle of the bottom band to the deck. */
    const val NOTE_WIDTH = 0.34f

    val ChevronDown: ImageVector by lazy { chevronIcon("M3 6l5 5 5-5") }
    val ChevronUp: ImageVector by lazy { chevronIcon("M3 10l5-5 5 5") }

    fun defaultExpanded(options: DeckOptions): String {
        val currentSport =
            options.current.packId?.let { id ->
                options.groups.firstOrNull { group -> group.packs.any { it.packId == id } }?.sport
            }
        return when {
            currentSport != null -> currentSport
            options.groups.size == 1 -> options.groups.first().sport
            else -> ""
        }
    }

    private fun chevronIcon(path: String): ImageVector =
        ImageVector
            .Builder(
                defaultWidth = CHEVRON_VIEWPORT.dp,
                defaultHeight = CHEVRON_VIEWPORT.dp,
                viewportWidth = CHEVRON_VIEWPORT.toFloat(),
                viewportHeight = CHEVRON_VIEWPORT.toFloat(),
            ).addPath(
                pathData = PathParser().parsePathString(path).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = CHEVRON_STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ).build()
}

private object DeckText {
    val Title = of(17.sp, FontWeight.Black)
    val GroupTitle = of(14.5.sp, FontWeight.Black)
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
