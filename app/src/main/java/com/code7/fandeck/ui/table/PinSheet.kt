package com.code7.fandeck.ui.table

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import androidx.core.content.ContextCompat
import com.code7.fandeck.R
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.ui.theme.TableTokens
import kotlinx.coroutines.launch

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
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val denied = stringResource(R.string.pin_sheet_denied)
    val full = stringResource(R.string.pin_sheet_full, UserRepository.MAX_PINS)
    val say: (String) -> Unit = { text ->
        scope.launch { snackbar.showSnackbar(text, duration = SnackbarDuration.Long) }
    }
    // Saved, like the launcher's own key, so an answer given after a rotation still lands.
    var notify by rememberSaveable(request?.athlete?.id, request?.notify) { mutableStateOf(request?.notify == true) }
    // The launcher is remembered here, not in the sheet, so it is registered whether or not one is up.
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notify = granted
            if (!granted) say(denied)
        }
    Box(modifier.fillMaxSize()) {
        Box(if (request != null) Modifier.clearAndSetSemantics {} else Modifier) { content() }
        if (request != null) {
            BackHandler(onBack = actions.dismiss)
            Scrim(actions.dismiss)
        }
        Column(Modifier.align(Alignment.BottomCenter).statusBarsPadding()) {
            SnackbarHost(snackbar)
            if (request != null) {
                PinSheet(
                    request = request,
                    notify = notify,
                    onNotifyChange = { on ->
                        if (on && needsPermission(context)) {
                            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            notify = on
                        }
                    },
                    onConfirm = {
                        actions.pin(request.athlete, notify) { say(full) }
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

private fun needsPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED

/** Dims the screen and swallows its touches; a tap puts the sheet away. */
@Composable
private fun Scrim(onDismiss: () -> Unit) {
    val label = stringResource(R.string.pin_sheet_close)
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
    onNotifyChange: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onUnpin: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val title =
        stringResource(
            if (request.pinned) R.string.pin_sheet_title_pinned else R.string.pin_sheet_title,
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
        AlertSwitch(notify, onNotifyChange)
        Button(onClick = onConfirm, modifier = Modifier.fillMaxWidth().heightIn(min = PinSpec.CtaHeight)) {
            Text(
                text = stringResource(if (request.pinned) R.string.pin_sheet_save else R.string.pin_sheet_pin),
                style = SheetText.Button,
            )
        }
        if (request.pinned) {
            TextButton(onClick = onUnpin, modifier = Modifier.padding(top = 6.dp).heightIn(min = PinSpec.Touch)) {
                Text(stringResource(R.string.pin_sheet_unpin), style = SheetText.Link)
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
                text = stringResource(R.string.pin_sheet_subtitle),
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
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier =
            Modifier
                .padding(top = 18.dp, bottom = 16.dp)
                .fillMaxWidth()
                .background(colors.onSurface.copy(alpha = PinSpec.SHEET_TINT), RoundedCornerShape(PinSpec.CornerRow))
                .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
                .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.pin_sheet_alerts),
                style = SheetText.Label,
                color = colors.onSurface,
            )
            Text(
                text = stringResource(R.string.pin_sheet_alerts_detail),
                modifier = Modifier.padding(top = 3.dp),
                style = SheetText.Detail,
                color = colors.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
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
