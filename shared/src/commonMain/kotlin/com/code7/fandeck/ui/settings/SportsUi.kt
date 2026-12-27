package com.code7.fandeck.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.about_back
import com.code7.fandeck.resources.settings_feedback_heading
import com.code7.fandeck.resources.settings_sounds
import com.code7.fandeck.resources.settings_vibration
import com.code7.fandeck.resources.sports_notice_body
import com.code7.fandeck.resources.sports_notice_choose
import com.code7.fandeck.resources.sports_notice_got_it
import com.code7.fandeck.resources.sports_notice_title
import com.code7.fandeck.resources.sports_picker_body
import com.code7.fandeck.resources.sports_picker_start_many
import com.code7.fandeck.resources.sports_picker_start_one
import com.code7.fandeck.resources.sports_picker_title
import com.code7.fandeck.resources.sports_settings_body
import com.code7.fandeck.resources.sports_settings_heading
import com.code7.fandeck.resources.sports_settings_title
import com.code7.fandeck.resources.sports_state_off
import com.code7.fandeck.resources.sports_state_on
import com.code7.fandeck.ui.feedback.FeedbackEvent
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.layout.safeAreaPadding
import com.code7.fandeck.ui.layout.safeBottomPadding
import com.code7.fandeck.ui.layout.safeTopPadding
import com.code7.fandeck.ui.layout.tabletWidth
import com.code7.fandeck.ui.theme.sportStyle
import org.jetbrains.compose.resources.stringResource

private object TileSpec {
    const val ASPECT = 1.2f

    /** Below this height (dp) the picker tightens up, so a full row of tiles shows (task 2882). */
    const val SHORT_PICKER = 440
}

private val TileShape = RoundedCornerShape(20.dp)

/**
 * Screen 1 of the multi-sport design: "Which sports do you follow?", every sport on, over the whole
 * app until [onStart] confirms the [selected] ones.
 */
@Composable
fun SportPicker(
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeAreaPadding()
            .testTag("sport-picker"),
    ) {
        val short = maxHeight < TileSpec.SHORT_PICKER.dp
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .tabletWidth()
                    .padding(horizontal = 20.dp, vertical = if (short) 8.dp else 24.dp),
                verticalArrangement = Arrangement.spacedBy(if (short) 4.dp else 12.dp),
            ) {
                Text(
                    text = stringResource(Res.string.sports_picker_title),
                    modifier = Modifier.semantics { heading() },
                    style =
                        if (short) {
                            MaterialTheme.typography.titleLarge
                        } else {
                            MaterialTheme.typography.headlineMedium
                        },
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                // On a short screen the explanation follows the tiles.
                if (!short) PickerBody()
                SportTiles(selected, onToggle, short)
                if (short) PickerBody()
            }
            Button(
                onClick = onStart,
                modifier =
                    Modifier
                        .tabletWidth()
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = if (short) 4.dp else 16.dp)
                        .heightIn(min = if (short) 48.dp else 56.dp)
                        .testTag("sport-picker-start"),
            ) {
                Text(
                    text =
                        if (selected.size == 1) {
                            stringResource(Res.string.sports_picker_start_one)
                        } else {
                            stringResource(Res.string.sports_picker_start_many, selected.size)
                        },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun PickerBody() {
    Text(
        text = stringResource(Res.string.sports_picker_body),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Screen 2's one-time notice for an existing user: where to switch sports off. Lies at the bottom. */
@Composable
fun SportsNotice(
    onChoose: () -> Unit,
    onGotIt: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize().safeBottomPadding().padding(16.dp), contentAlignment = Alignment.BottomCenter) {
        Surface(
            modifier = Modifier.tabletWidth().fillMaxWidth().testTag("sports-notice"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shadowElevation = 8.dp,
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(Res.string.sports_notice_title),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(stringResource(Res.string.sports_notice_body), style = MaterialTheme.typography.bodyLarge)
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(0.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(onClick = onChoose, modifier = Modifier.testTag("sports-notice-choose")) {
                        Text(stringResource(Res.string.sports_notice_choose), fontWeight = FontWeight.Bold)
                    }
                    Button(onClick = onGotIt, modifier = Modifier.testTag("sports-notice-got-it")) {
                        Text(stringResource(Res.string.sports_notice_got_it), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** Settings (task 2038): for now the sports choice only, the same tiles as the picker, changed at once. */
@Composable
fun SportsSettingsScreen(
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    soundsOn: Boolean = true,
    onSoundsChange: (Boolean) -> Unit = {},
    vibrationOn: Boolean = true,
    onVibrationChange: (Boolean) -> Unit = {},
) {
    PlaySelectWhenSoundsComeOn(soundsOn)
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeTopPadding()) {
        Row(Modifier.fillMaxWidth().tabletWidth(), verticalAlignment = Alignment.CenterVertically) {
            val back = stringResource(Res.string.about_back)
            Box(
                Modifier
                    .testTag("settings-back-button")
                    .size(48.dp)
                    .clickable(role = Role.Button, onClick = onBack)
                    .semantics { contentDescription = back },
                contentAlignment = Alignment.Center,
            ) {
                Icon(BackIcon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onBackground)
            }
            Text(
                text = stringResource(Res.string.sports_settings_title),
                modifier = Modifier.padding(end = 16.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .tabletWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
                .safeBottomPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(Res.string.sports_settings_heading),
                modifier = Modifier.padding(top = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(Res.string.sports_settings_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            SportTiles(selected, onToggle)
            FeedbackSwitches(soundsOn, onSoundsChange, vibrationOn, onVibrationChange)
        }
    }
}

/** The "Feel" heading with the Sounds and Vibration switches. */
@Composable
private fun FeedbackSwitches(
    soundsOn: Boolean,
    onSoundsChange: (Boolean) -> Unit,
    vibrationOn: Boolean,
    onVibrationChange: (Boolean) -> Unit,
) {
    Text(
        text = stringResource(Res.string.settings_feedback_heading),
        modifier = Modifier.padding(top = 16.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
    )
    SwitchRow(stringResource(Res.string.settings_sounds), soundsOn, onSoundsChange, "settings-sounds")
    SwitchRow(stringResource(Res.string.settings_vibration), vibrationOn, onVibrationChange, "settings-vibration")
}

/**
 * Switching Sounds on plays one, so the user hears it. It runs after the stored value has come back,
 * so the player's switch is already on.
 */
@Composable
private fun PlaySelectWhenSoundsComeOn(soundsOn: Boolean) {
    val feedback = LocalCardFeedback.current
    var heard by remember { mutableStateOf(soundsOn) }
    LaunchedEffect(soundsOn) {
        if (soundsOn && !heard) feedback.play(FeedbackEvent.SELECT)
        heard = soundsOn
    }
}

/** A labelled switch; the whole row, 48 dp or more high, toggles it. */
@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    tag: String,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag(tag)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f).padding(end = 16.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** The six sports as tiles, two to a row: accent colour, icon and name; a check on those that are on. */
@Composable
private fun SportTiles(
    selected: Set<String>,
    onToggle: (String) -> Unit,
    short: Boolean = false,
) {
    BoxWithConstraints(Modifier.padding(top = 8.dp)) {
        val tileMinHeight = if (short) 0.dp else ((maxWidth - 12.dp) / 2) / TileSpec.ASPECT
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Sports.ALL.chunked(2).forEach { row ->
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { id ->
                        // The last sport left on cannot be switched off.
                        val on = id in selected
                        SportTile(
                            id,
                            on,
                            !(on && selected.size == 1),
                            onToggle,
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .heightIn(min = tileMinHeight),
                            short,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SportTile(
    id: String,
    on: Boolean,
    enabled: Boolean,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
    short: Boolean = false,
) {
    val style = sportStyle(id) ?: return
    val state = stringResource(if (on) Res.string.sports_state_on else Res.string.sports_state_off)
    val background = if (on) style.accent else MaterialTheme.colorScheme.surfaceVariant
    val foreground = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        onClick = { onToggle(id) },
        modifier =
            modifier
                .widthIn(min = 48.dp)
                .testTag("sport-tile-$id")
                .semantics {
                    role = Role.Switch
                    stateDescription = state
                },
        enabled = enabled,
        shape = TileShape,
        color = background,
        contentColor = foreground,
        border = BorderStroke(2.dp, if (on) Color.White.copy(alpha = 0.7f) else style.accent),
    ) {
        Column(
            Modifier.fillMaxSize().padding(if (short) 10.dp else 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Icon(style.icon, null, Modifier.size(if (short) 28.dp else 44.dp))
                if (on) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .background(Color.White, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(CheckIcon, null, Modifier.size(16.dp), tint = style.accent)
                    }
                }
            }
            Spacer(Modifier.height(if (short) 4.dp else 8.dp))
            Text(
                text = stringResource(style.longName),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private val CheckIcon: ImageVector by lazy {
    ImageVector
        .Builder(defaultWidth = 16.dp, defaultHeight = 16.dp, viewportWidth = 16f, viewportHeight = 16f)
        .addPath(
            pathData = PathParser().parsePathString("M3 8.5l3.2 3.2L13 4.8").toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
}

/** A chevron back, as About's. */
private val BackIcon: ImageVector by lazy {
    ImageVector
        .Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = PathParser().parsePathString("M15 5l-7 7 7 7").toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.4f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
}
