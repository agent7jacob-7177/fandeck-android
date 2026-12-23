package com.code7.fandeck.ui.pin

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import com.code7.fandeck.data.model.Athlete

/**
 * What a screen needs to show and step a pin: the state of each card, the line that names a new
 * state, and [step], which the button, a hold and the accessibility actions all call.
 */
@Stable
class PinControl internal constructor(
    private val states: Map<String, PinState>,
    val status: PinStatus?,
    private val onStep: (Athlete, PinSource) -> Unit,
) {
    /** The state of the card named by [key] (a `CardKey`); [fallback] when the host knows none yet. */
    fun stateOf(
        key: String,
        fallback: PinState = PinState.OFF,
    ): PinState = states[key] ?: fallback

    fun step(
        athlete: Athlete,
        source: PinSource,
    ) = onStep(athlete, source)

    companion object {
        /** No host: every card is `OFF` and a step does nothing (previews, tests of one screen). */
        val None = PinControl(emptyMap(), null) { _, _ -> }
    }
}

/** The [PinControl] of the nearest [PinHost]. */
val LocalPinControl = staticCompositionLocalOf { PinControl.None }
