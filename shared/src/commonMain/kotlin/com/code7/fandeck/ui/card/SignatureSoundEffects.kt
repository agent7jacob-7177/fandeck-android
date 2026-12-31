package com.code7.fandeck.ui.card

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.code7.fandeck.domain.CardMarks
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.feedback.SignatureMoment

/**
 * Starts the lifted card's signature [soundId] by itself and stops it when the card starts to close,
 * goes away, or the app leaves the screen (CARD_FEEL section 5). Nothing when [soundId] is null.
 */
@Composable
internal fun SignatureSoundEffects(
    state: CardOverlayUiState.Open,
    soundId: String?,
) {
    if (soundId == null) return
    val feedback = LocalCardFeedback.current
    val moment = remember(feedback) { SignatureMoment(feedback) }
    val current by rememberUpdatedState(state)
    // Saved, so a screen turn after the start was decided does not decide it again.
    var decided by rememberSaveable(state.athlete.key) { mutableStateOf(false) }
    LaunchedEffect(moment, state.athlete.key, soundId, state.closing) {
        if (state.closing) {
            moment.stop()
        } else if (!decided) {
            moment.startByItself(
                athleteKey = current.athlete.key,
                soundId = soundId,
                fromAlert = { current.fromAlert },
                hasMarks = { current.marks != CardMarks.None },
            )
            decided = true
        }
    }
    DisposableEffect(moment, state.athlete.key) { onDispose { moment.stop() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        moment.stop() // Also drops a start that is still waiting.
    }
}
