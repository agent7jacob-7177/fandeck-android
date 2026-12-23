package com.code7.fandeck.ui.pin

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.user.Favorite
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.Signal
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.table.CardKey
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.ui.table.AlertsBlock
import com.code7.fandeck.ui.table.PinAlerts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** What a card's pin is: not pinned, pinned with alerts, or pinned without. Every control steps to the next. */
enum class PinState {
    OFF,
    ALERTS,
    QUIET,
    ;

    /** `OFF` -> `ALERTS` -> `QUIET` -> `OFF`. */
    fun next(): PinState =
        when (this) {
            OFF -> ALERTS
            ALERTS -> QUIET
            QUIET -> OFF
        }

    companion object {
        /** The state of [pin]: [Pin.notify] stays the stored field. */
        fun of(pin: Pin?): PinState =
            when {
                pin == null -> OFF
                pin.notify -> ALERTS
                else -> QUIET
            }
    }
}

/** What stepped the pin: the button on the open card (which shows [PinStatus] itself), or a hold. */
enum class PinSource { BUTTON, HOLD }

/** The line that names a card's new state for a moment ("Pinned · alerts on"). [serial] tells repeats apart. */
data class PinStatus(
    val key: String,
    val state: PinState,
    val source: PinSource,
    val serial: Int,
)

/** What the host tells the user in a snackbar. */
internal sealed interface PinEvent {
    /** The pin was removed; [PinStepper.undo] with [token] brings it back. */
    data class Unpinned(
        val token: Int,
    ) : PinEvent

    /** The table has [UserRepository.MAX_PINS] pins. */
    data object Full : PinEvent

    /** The system's permission request was refused. */
    data object Refused : PinEvent

    /** Alerts can't be sent because of the system's settings. */
    data class Blocked(
        val block: AlertsBlock,
    ) : PinEvent
}

/**
 * The one place that steps a card's pin (`OFF` -> `ALERTS` -> `QUIET` -> `OFF`), whichever control
 * asked: the button, a hold on the table or in search, or their accessibility actions.
 *
 * Every [tap] is queued and applied in order, each to the state saved by the one before, so fast
 * taps never skip a state. [shown] is the saved state, or the one being saved, which is one step
 * ahead of it. Going to `ALERTS` without the notification permission saves `QUIET` and asks the
 * system once; the answer arrives in [permissionResult]. When the system's settings block alerts it
 * stays `QUIET`. Unpinning keeps the whole row, so [undo] restores every column.
 */
class PinStepper(
    private val user: UserRepository,
    private val interests: InterestRepository,
    private val scope: CoroutineScope,
    private val statusMillis: Long = STATUS_MILLIS,
) {
    /** The platform's permission and settings; set by the host while it is shown. */
    internal var alerts: PinAlerts? = null

    private val inFlight = MutableStateFlow<Map<String, PinState>>(emptyMap())
    private val queue = Channel<Op>(Channel.UNLIMITED)
    private val eventChannel = Channel<PinEvent>(Channel.UNLIMITED)
    private val statusFlow = MutableStateFlow<PinStatus?>(null)
    private var statusJob: Job? = null
    private var serial = 0
    private var removed: Removed? = null
    private var asked: Athlete? = null

    /** The state of each pinned card by [key]; a card not in it is `OFF`. */
    val shown: StateFlow<Map<String, PinState>> =
        combine(user.pins, inFlight) { pins, flight ->
            pins.associate { it.key to PinState.of(it) } + flight
        }.stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** The line naming the last new state, for about [STATUS_MILLIS]. */
    val status: StateFlow<PinStatus?> = statusFlow

    internal val events: Flow<PinEvent> = eventChannel.receiveAsFlow()

    init {
        scope.launch { for (op in queue) run(op) }
    }

    /** Steps [athlete]'s pin to its next state. */
    fun tap(
        athlete: Athlete,
        source: PinSource = PinSource.BUTTON,
    ) {
        queue.trySend(Op.Step(athlete, source))
    }

    /** Brings back the pin that [PinEvent.Unpinned] named, with its slot, spot, snapshot, badge and the rest. */
    internal fun undo(token: Int) {
        queue.trySend(Op.Undo(token))
    }

    /** The answer to the system's permission request: alerts go on if it was granted and the pin still waits. */
    internal fun permissionResult(granted: Boolean) {
        val athlete = asked ?: return
        asked = null
        if (granted) queue.trySend(Op.Grant(athlete)) else eventChannel.trySend(PinEvent.Refused)
    }

    private suspend fun run(op: Op) {
        when (op) {
            is Op.Step -> step(op.athlete, op.source)
            is Op.Grant -> grant(op.athlete)
            is Op.Undo -> restore(op.token)
        }
    }

    private suspend fun step(
        athlete: Athlete,
        source: PinSource,
    ) {
        asked = null
        val key = athlete.key
        val from = savedState(key)
        var to = from.next()
        var block: AlertsBlock? = null
        var ask = false
        if (to == PinState.ALERTS) {
            alerts?.let {
                block = it.block(wanted = false)
                ask = block == null && it.needsPermission()
                if (block != null || ask) to = PinState.QUIET
            }
        }
        inFlight.update { it + (key to to) }
        if (to == PinState.OFF) {
            val row = user.takeOut(athlete.id)
            settle(key, to)
            statusFlow.value = null
            if (row != null) {
                val token = ++serial
                removed = Removed(token, row)
                eventChannel.trySend(PinEvent.Unpinned(token))
            }
            return
        }
        if (!user.pin(athlete, notify = to == PinState.ALERTS)) {
            inFlight.update { it - key }
            eventChannel.trySend(PinEvent.Full)
            return
        }
        if (from == PinState.OFF) interests.record(athlete, Signal.PIN)
        settle(key, to)
        say(key, to, source)
        block?.let { eventChannel.trySend(PinEvent.Blocked(it)) }
        if (ask) {
            asked = athlete
            alerts?.requestPermission()
        }
    }

    private suspend fun grant(athlete: Athlete) {
        val key = athlete.key
        if (savedState(key) != PinState.QUIET) return
        inFlight.update { it + (key to PinState.ALERTS) }
        if (user.pin(athlete, notify = true)) {
            settle(key, PinState.ALERTS)
            say(key, PinState.ALERTS, PinSource.BUTTON)
        } else {
            inFlight.update { it - key }
        }
    }

    private suspend fun restore(token: Int) {
        val taken = removed?.takeIf { it.token == token } ?: return
        removed = null
        val key = CardKey.of(taken.row.sport, taken.row.athleteId)
        val to = if (taken.row.notify) PinState.ALERTS else PinState.QUIET
        inFlight.update { it + (key to to) }
        if (user.restore(taken.row)) {
            settle(key, to)
        } else {
            inFlight.update { it - key }
            eventChannel.trySend(PinEvent.Full)
        }
    }

    private suspend fun savedState(key: String): PinState = PinState.of(user.pins.first().firstOrNull { it.key == key })

    /** Keeps showing [to] until the saved pins say it too, so the control does not flicker back. */
    private suspend fun settle(
        key: String,
        to: PinState,
    ) {
        withTimeoutOrNull(SETTLE_MILLIS) {
            user.pins.first { pins ->
                PinState.of(pins.firstOrNull { it.key == key }) ==
                    to
            }
        }
        inFlight.update { it - key }
    }

    private fun say(
        key: String,
        state: PinState,
        source: PinSource,
    ) {
        statusFlow.value = PinStatus(key, state, source, ++serial)
        statusJob?.cancel()
        statusJob =
            scope.launch {
                delay(statusMillis)
                statusFlow.value = null
            }
    }

    private sealed interface Op {
        data class Step(
            val athlete: Athlete,
            val source: PinSource,
        ) : Op

        data class Grant(
            val athlete: Athlete,
        ) : Op

        data class Undo(
            val token: Int,
        ) : Op
    }

    private class Removed(
        val token: Int,
        val row: Favorite,
    )

    companion object {
        /** How long the line naming the new state stays. */
        const val STATUS_MILLIS = 2_000L

        private const val SETTLE_MILLIS = 1_000L
    }
}
