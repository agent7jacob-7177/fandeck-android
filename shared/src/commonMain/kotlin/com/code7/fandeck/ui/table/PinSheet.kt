package com.code7.fandeck.ui.table

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.pin_sheet_alerts
import com.code7.fandeck.resources.pin_sheet_alerts_detail
import com.code7.fandeck.resources.pin_sheet_blocked_app
import com.code7.fandeck.resources.pin_sheet_blocked_channel
import com.code7.fandeck.resources.pin_sheet_blocked_permission
import com.code7.fandeck.resources.pin_sheet_close
import com.code7.fandeck.resources.pin_sheet_denied
import com.code7.fandeck.resources.pin_sheet_full
import com.code7.fandeck.resources.pin_sheet_open_settings
import com.code7.fandeck.resources.pin_sheet_pin
import com.code7.fandeck.resources.pin_sheet_save
import com.code7.fandeck.resources.pin_sheet_subtitle
import com.code7.fandeck.resources.pin_sheet_title
import com.code7.fandeck.resources.pin_sheet_title_pinned
import com.code7.fandeck.resources.pin_sheet_unpin
import com.code7.fandeck.ui.layout.tabletWidth
import com.code7.fandeck.ui.platform.BackHandler
import com.code7.fandeck.ui.theme.TableTokens
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Sizes and timings of the hold ring and the sheet (`main.html` screen 8). */
internal object PinSpec {
    /** How long a card is held before the sheet opens. */
    const val HOLD_MILLIS = 600L

    // The ring starts a moment after the press, so a tap does not flash it, and is full at HOLD_MILLIS.
    const val RING_DELAY_MILLIS = 100
    const val HOLD_SCALE = 1.1f
    const val FULL_TURN = 360f
    const val TOP_OF_RING = -90f
    val RingSize = 64.dp
    val RingWidth = 5.dp

    val CornerSheet = 26.dp
    val CornerRow = 16.dp
    val GrabWidth = 36.dp
    val GrabHeight = 4.dp
    val CtaHeight = 50.dp
    val Touch = 48.dp
    val MiniCard = 56.dp
    const val MINI_TILT = -4f
    const val SCRIM_ALPHA = 0.55f
    const val SHEET_TINT = 0.06f
}

/** The card the sheet is about, and its pin as saved: [notify] is false for an unpinned card. */
data class PinRequest(
    val athlete: Athlete,
    val pinned: Boolean,
    val notify: Boolean,
)

/** What the sheet does. [pin] saves a pin or its alert setting and calls `onFull` when it can't. */
class PinSheetActions(
    val pin: (athlete: Athlete, notify: Boolean, onFull: () -> Unit) -> Unit,
    val unpin: (athleteId: String) -> Unit,
    val dismiss: () -> Unit,
)

/**
 * [content] with the pin sheet over it while [request] is set, and the sheet's snackbar.
 * [content] is hidden from TalkBack while the sheet is up.
 *
 * Turning the alert switch on asks for `POST_NOTIFICATIONS` on API 33+. When it is refused the
 * switch goes back off, so the pin is saved without alerts, and a snackbar says why.
 */
@Composable
fun PinSheetHost(
    request: PinRequest?,
    actions: PinSheetActions,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val denied = stringResource(Res.string.pin_sheet_denied)
    val full = stringResource(Res.string.pin_sheet_full, UserRepository.MAX_PINS)
    val say: (String) -> Unit = { text ->
        scope.launch { snackbar.showSnackbar(text, duration = SnackbarDuration.Long) }
    }
    // Saved, like the launcher's own key, so an answer given after a rotation still lands.
    var notify by rememberSaveable(request?.athlete?.key, request?.notify) { mutableStateOf(request?.notify == true) }
    // Remembered here, not in the sheet, so the permission request is registered whether or not one is up.
    val alerts =
        rememberPinAlerts { granted ->
            notify = granted
            if (!granted) say(denied)
        }
    // Read again on each resume: the user may come back from the system's notification settings.
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumes++
        alerts.refresh()
        onPauseOrDispose {}
    }
    val block = remember(request, resumes, alerts.revision) { request?.let { alerts.block(wanted = it.notify) } }
    Box(modifier.fillMaxSize()) {
        Box(if (request != null) Modifier.clearAndSetSemantics {} else Modifier) { content() }
        if (request != null) {
            BackHandler(onBack = actions.dismiss)
            Scrim(actions.dismiss)
        }
        Column(Modifier.align(Alignment.BottomCenter).statusBarsPadding().tabletWidth()) {
            SnackbarHost(snackbar)
            if (request != null) {
                PinSheet(
                    request = request,
                    notify = notify,
                    block = block,
                    onOpenSettings = { alerts.openSettings(block) },
                    onNotifyChange = { on ->
                        if (on && alerts.needsPermission()) {
                            alerts.requestPermission()
                        } else {
                            notify = on
                        }
                    },
                    onConfirm = {
                        // While alerts are blocked the switch can't be used, so the saved choice stays.
                        actions.pin(request.athlete, if (block != null) request.notify else notify) { say(full) }
                        actions.dismiss()
                    },
                    onUnpin = {
                        actions.unpin(request.athlete.id)
                        actions.dismiss()
                    },
                )
            }
        }
    }
}

/** Why alerts can't reach the user. */
internal enum class AlertsBlock {
    /** Notifications are off for the whole app. */
    APP,

    /** The "Pinned cards" channel is off. */
    CHANNEL,

    /** Alerts were on, and the notification permission was taken back since (API 33+). */
    PERMISSION,
}

/** The platform side of the pin sheet's alert switch: the notification permission and settings. */
internal interface PinAlerts {
    /** Changes when an asynchronous read of the notification settings completes (iOS); 0 on Android. */
    val revision: Int

    /** Whether turning alerts on has to ask for the notification permission first. */
    fun needsPermission(): Boolean

    /** Asks for the permission; the answer goes to the callback given to [rememberPinAlerts]. */
    fun requestPermission()

    /**
     * What stops alerts for a pin, or null when nothing does. A missing permission only counts when
     * alerts were [wanted]; otherwise turning the switch on asks for it.
     */
    fun block(wanted: Boolean): AlertsBlock?

    /** The system's notification settings for the app, or for the alerts' channel when that is what is off. */
    fun openSettings(block: AlertsBlock?)

    /** Reads the notification settings again (the screen was resumed). */
    fun refresh()
}

/** The platform's [PinAlerts]; [onPermissionResult] gets the answer to [PinAlerts.requestPermission]. */
@Composable
internal expect fun rememberPinAlerts(onPermissionResult: (granted: Boolean) -> Unit): PinAlerts

/** Dims the screen and swallows its touches; a tap puts the sheet away. */
@Composable
private fun Scrim(onDismiss: () -> Unit) {
    val label = stringResource(Res.string.pin_sheet_close)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = PinSpec.SCRIM_ALPHA))
            .pointerInput(onDismiss) { detectTapGestures { onDismiss() } }
            .semantics {
                onClick(label) {
                    onDismiss()
                    true
                }
            },
    )
}

/** The sheet itself: a mini card, the alert switch and the pin button. */
@Composable
private fun PinSheet(
    request: PinRequest,
    notify: Boolean,
    block: AlertsBlock?,
    onOpenSettings: () -> Unit,
    onNotifyChange: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onUnpin: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val title =
        stringResource(
            if (request.pinned) Res.string.pin_sheet_title_pinned else Res.string.pin_sheet_title,
            request.athlete.name,
        )
    Column(
        Modifier
            .fillMaxWidth()
            .background(
                colors.onSurface.copy(alpha = PinSpec.SHEET_TINT).compositeOver(colors.surface),
                RoundedCornerShape(topStart = PinSpec.CornerSheet, topEnd = PinSpec.CornerSheet),
            )
            // Taps on the sheet's own background must not reach the scrim.
            .pointerInput(Unit) { detectTapGestures {} }
            .semantics { paneTitle = title }
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, top = 10.dp, end = 20.dp, bottom = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(PinSpec.GrabWidth, PinSpec.GrabHeight).background(colors.outline, CircleShape))
        Spacer(Modifier.height(14.dp))
        Heading(request.athlete, title)
        AlertSwitch(notify && block == null, onNotifyChange, enabled = block == null)
        if (block != null) Blocked(block, onOpenSettings)
        Button(
            onClick = onConfirm,
            modifier = Modifier.fillMaxWidth().heightIn(min = PinSpec.CtaHeight).testTag("pin-confirm-button"),
        ) {
            Text(
                text = stringResource(if (request.pinned) Res.string.pin_sheet_save else Res.string.pin_sheet_pin),
                style = SheetText.Button,
            )
        }
        if (request.pinned) {
            TextButton(
                onClick = onUnpin,
                modifier = Modifier.padding(top = 6.dp).heightIn(min = PinSpec.Touch).testTag("pin-unpin-button"),
            ) {
                Text(stringResource(Res.string.pin_sheet_unpin), style = SheetText.Link)
            }
        }
    }
}

@Composable
private fun Heading(
    athlete: Athlete,
    title: String,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // Decoration: the title names the athlete.
        TableCard(
            athlete,
            PinSpec.MiniCard,
            Modifier.graphicsLayer { rotationZ = PinSpec.MINI_TILT }.clearAndSetSemantics {},
        )
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = SheetText.Title, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = stringResource(Res.string.pin_sheet_subtitle),
                modifier = Modifier.padding(top = 4.dp),
                style = SheetText.Subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The whole row is the switch, so TalkBack reads its label with its state. */
@Composable
private fun AlertSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier =
            Modifier
                .padding(top = 18.dp, bottom = 16.dp)
                .fillMaxWidth()
                .background(colors.onSurface.copy(alpha = PinSpec.SHEET_TINT), RoundedCornerShape(PinSpec.CornerRow))
                .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
                .testTag("pin-alerts-switch")
                .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.pin_sheet_alerts),
                style = SheetText.Label,
                color = colors.onSurface,
            )
            Text(
                text = stringResource(Res.string.pin_sheet_alerts_detail),
                modifier = Modifier.padding(top = 3.dp),
                style = SheetText.Detail,
                color = colors.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = colors.onPrimary,
                    checkedTrackColor = colors.primary,
                    uncheckedThumbColor = colors.onSurfaceVariant,
                    uncheckedTrackColor = colors.surfaceVariant,
                    uncheckedBorderColor = colors.outline,
                ),
        )
    }
}

/** Alerts are off in the system: says so, with a way to the settings that turn them back on. */
@Composable
private fun ColumnScope.Blocked(
    block: AlertsBlock,
    onOpenSettings: () -> Unit,
) {
    Text(
        text =
            stringResource(
                when (block) {
                    AlertsBlock.APP -> Res.string.pin_sheet_blocked_app
                    AlertsBlock.CHANNEL -> Res.string.pin_sheet_blocked_channel
                    AlertsBlock.PERMISSION -> Res.string.pin_sheet_blocked_permission
                },
            ),
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        style = SheetText.Detail,
        color = MaterialTheme.colorScheme.onSurface,
    )
    TextButton(
        onClick = onOpenSettings,
        modifier = Modifier.align(Alignment.Start).padding(bottom = 10.dp).heightIn(min = PinSpec.Touch),
    ) {
        Text(stringResource(Res.string.pin_sheet_open_settings), style = SheetText.Link)
    }
}

/** The sheet's type sizes (`.sh1`, `.sh2`, `.swl`, `.cta`). */
private object SheetText {
    val Title = black(17.sp)
    val Button = black(15.sp)
    val Link = black(14.sp)
    val Label = black(13.sp)
    val Subtitle = regular(12.sp)
    val Detail = regular(11.sp)

    private fun black(size: TextUnit) = of(size, FontWeight.Black)

    private fun regular(size: TextUnit) = of(size, FontWeight.Normal)

    private fun of(
        size: TextUnit,
        weight: FontWeight,
    ) = TextStyle(fontFamily = TableTokens.CardFont, fontSize = size, fontWeight = weight)
}

/**
 * While [source] is pressed, an amber ring fills over the card and the card comes up a little
 * (`.holdring`, `.card.hold`). With [reduceMotion] only the ring is drawn.
 */
@Composable
internal fun Modifier.holdRing(
    source: InteractionSource,
    reduceMotion: Boolean,
): Modifier {
    val pressed by source.collectIsPressedAsState()
    val progress = remember { Animatable(0f) }
    LaunchedEffect(pressed) {
        if (pressed) {
            val millis = PinSpec.HOLD_MILLIS.toInt() - PinSpec.RING_DELAY_MILLIS
            progress.animateTo(1f, tween(millis, PinSpec.RING_DELAY_MILLIS, LinearEasing))
        } else {
            progress.snapTo(0f)
        }
    }
    return this
        .zIndex(if (pressed) 1f else 0f)
        .graphicsLayer {
            val scale = if (reduceMotion) 1f else lerp(1f, PinSpec.HOLD_SCALE, progress.value)
            scaleX = scale
            scaleY = scale
        }.drawWithContent {
            drawContent()
            if (progress.value > 0f) {
                val diameter = (PinSpec.RingSize - PinSpec.RingWidth).toPx()
                drawArc(
                    color = TableTokens.FoilBright,
                    startAngle = PinSpec.TOP_OF_RING,
                    sweepAngle = PinSpec.FULL_TURN * progress.value,
                    useCenter = false,
                    topLeft = Offset((size.width - diameter) / 2, (size.height - diameter) / 2),
                    size = Size(diameter, diameter),
                    style = Stroke(PinSpec.RingWidth.toPx()),
                )
            }
        }
}
