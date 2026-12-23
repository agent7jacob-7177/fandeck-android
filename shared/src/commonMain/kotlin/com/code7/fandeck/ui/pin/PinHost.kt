package com.code7.fandeck.ui.pin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.pin_blocked_app
import com.code7.fandeck.resources.pin_blocked_channel
import com.code7.fandeck.resources.pin_blocked_permission
import com.code7.fandeck.resources.pin_full
import com.code7.fandeck.resources.pin_refused
import com.code7.fandeck.resources.pin_settings
import com.code7.fandeck.resources.pin_status_alerts
import com.code7.fandeck.resources.pin_status_quiet
import com.code7.fandeck.resources.pin_undo
import com.code7.fandeck.resources.pin_unpinned
import com.code7.fandeck.ui.feedback.FeedbackEvent
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.layout.tabletWidth
import com.code7.fandeck.ui.table.AlertsBlock
import com.code7.fandeck.ui.table.PinAlerts
import com.code7.fandeck.ui.table.rememberPinAlerts
import com.code7.fandeck.ui.theme.TableTokens
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * [content] with the pin control in [LocalPinControl], and what goes with it: the notification
 * permission, the snackbars ("Unpinned" with Undo, a full table, alerts refused or blocked, each
 * with "Settings" where that helps) and the line that names a new state after a hold.
 */
@Composable
fun PinHost(
    stepper: PinStepper,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    val alerts = rememberPinAlerts { granted -> stepper.permissionResult(granted) }
    DisposableEffect(stepper, alerts) {
        stepper.alerts = alerts
        onDispose { if (stepper.alerts === alerts) stepper.alerts = null }
    }
    // Read again on each resume: the user may come back from the system's notification settings.
    LifecycleResumeEffect(alerts) {
        alerts.refresh()
        onPauseOrDispose {}
    }
    PinMessages(stepper, alerts, snackbar)
    PinFeedback(stepper)
    val states by stepper.shown.collectAsStateWithLifecycle()
    val status by stepper.status.collectAsStateWithLifecycle()
    val control = remember(states, status, stepper) { PinControl(states, status) { a, s -> stepper.tap(a, s) } }
    Box(modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalPinControl provides control) { content() }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().tabletWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // A hold has no button to show the line under, so it lies above the snackbar.
            status?.takeIf { it.source == PinSource.HOLD }?.let { PinStatusLine(it) }
            SnackbarHost(snackbar)
        }
    }
}

/** "Pinned · alerts on", in a pill; [modifier] places it. */
@Composable
fun PinStatusLine(
    status: PinStatus,
    modifier: Modifier = Modifier,
) {
    val text =
        when (status.state) {
            PinState.ALERTS -> stringResource(Res.string.pin_status_alerts)
            PinState.QUIET -> stringResource(Res.string.pin_status_quiet)
            PinState.OFF -> return
        }
    val colors = MaterialTheme.colorScheme
    Text(
        text = text,
        modifier =
            modifier
                .padding(8.dp)
                .background(colors.background.copy(alpha = 0.8f), RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        style =
            TextStyle(
                fontFamily = TableTokens.CardFont,
                fontWeight = FontWeight.Black,
                fontSize = 12.5.sp,
            ),
        color = colors.onBackground,
        textAlign = TextAlign.Center,
    )
}

/** Plays each state that was saved, once. Unpinning has no status line: [PinMessages] plays that, and Undo. */
@Composable
private fun PinFeedback(stepper: PinStepper) {
    val feedback by rememberUpdatedState(LocalCardFeedback.current)
    LaunchedEffect(stepper) {
        // The line may still be up when the screen is made again: it was heard then.
        var heard = stepper.status.value?.serial
        stepper.status.collect { status ->
            if (status == null || status.serial == heard) return@collect
            heard = status.serial
            when (status.state) {
                PinState.ALERTS -> feedback.play(FeedbackEvent.PIN_ALERTS)
                PinState.QUIET -> feedback.play(FeedbackEvent.PIN_QUIET)
                PinState.OFF -> Unit
            }
        }
    }
}

/** Shows what [PinStepper.events] says in [snackbar], with Undo or Settings as the action. One at a time. */
@Composable
private fun PinMessages(
    stepper: PinStepper,
    alerts: PinAlerts,
    snackbar: SnackbarHostState,
) {
    val scope = rememberCoroutineScope()
    val feedback by rememberUpdatedState(LocalCardFeedback.current)
    val unpinned = stringResource(Res.string.pin_unpinned)
    val full = stringResource(Res.string.pin_full, UserRepository.MAX_PINS)
    val refused = stringResource(Res.string.pin_refused)
    val blockedApp = stringResource(Res.string.pin_blocked_app)
    val blockedChannel = stringResource(Res.string.pin_blocked_channel)
    val blockedPermission = stringResource(Res.string.pin_blocked_permission)
    val settings = stringResource(Res.string.pin_settings)
    val undo = stringResource(Res.string.pin_undo)
    LaunchedEffect(stepper, alerts) {
        stepper.events.collect { event ->
            if (event is PinEvent.Unpinned) feedback.play(FeedbackEvent.UNPIN)
            // A new message replaces the last, and a stale Undo goes with it.
            snackbar.currentSnackbarData?.dismiss()
            val (text, action) =
                when (event) {
                    is PinEvent.Unpinned -> {
                        unpinned to undo
                    }

                    PinEvent.Full -> {
                        full to null
                    }

                    PinEvent.Refused -> {
                        refused to settings
                    }

                    is PinEvent.Blocked -> {
                        when (event.block) {
                            AlertsBlock.APP -> blockedApp
                            AlertsBlock.CHANNEL -> blockedChannel
                            AlertsBlock.PERMISSION -> blockedPermission
                        } to settings
                    }
                }
            scope.launch {
                val result = snackbar.showSnackbar(text, action, duration = SnackbarDuration.Long)
                if (result != SnackbarResult.ActionPerformed) return@launch
                if (event is PinEvent.Unpinned) {
                    feedback.play(FeedbackEvent.UNPIN)
                    stepper.undo(
                        event.token,
                    )
                } else {
                    alerts.openSettings((event as? PinEvent.Blocked)?.block)
                }
            }
        }
    }
}
