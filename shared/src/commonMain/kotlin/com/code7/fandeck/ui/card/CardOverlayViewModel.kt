package com.code7.fandeck.ui.card

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.Signal
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.RailRow
import com.code7.fandeck.domain.TimelineBuilder
import com.code7.fandeck.domain.railRows
import com.code7.fandeck.domain.table.key
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the overlay above the table shows. */
sealed interface CardOverlayUiState {
    /** No card is lifted. */
    data object Closed : CardOverlayUiState

    /** The card was tapped and its athlete is still loading (a live athlete from search). */
    data class Loading(
        val id: String,
    ) : CardOverlayUiState

    /** The athlete could not be loaded. */
    data class Failed(
        val id: String,
    ) : CardOverlayUiState

    /**
     * The lifted card. [year] is the year face being shown (null for the front) and [closing] is
     * true while the card drops back onto the table.
     */
    data class Open(
        val athlete: Athlete,
        val sport: SportConfig?,
        val rows: List<RailRow>,
        val year: Int?,
        val pinned: Boolean,
        val closing: Boolean = false,
    ) : CardOverlayUiState
}

/**
 * The lifted card (`main.html` screens 4–7): opens an athlete, turns the card to a rail year and
 * back, and closes it. It also saves the pin sheet's choices, for this card or one held on the
 * table. Opening clears the card's badge and records an open signal; a card that stays open for
 * [dwellMillis] also records a dwell signal, once per opening.
 *
 * [loadAthlete] returns the athlete (featured pack first, then live) or null when it can't be had.
 */
class CardOverlayViewModel(
    private val loadAthlete: suspend (String) -> Athlete?,
    private val sport: (String) -> SportConfig?,
    private val user: UserRepository,
    private val interests: InterestRepository,
    private val dwellMillis: Long = DWELL_MILLIS,
) : ViewModel() {
    private val card = MutableStateFlow<CardOverlayUiState>(CardOverlayUiState.Closed)
    private var opening: Job? = null
    private var dwell: Job? = null

    /** Every pin, for the pin sheet. */
    val pins: StateFlow<List<Pin>> = user.pins.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val state: StateFlow<CardOverlayUiState> =
        combine(card, user.pins) { card, pins ->
            if (card is CardOverlayUiState.Open) {
                card.copy(
                    pinned = pins.any { it.key == card.athlete.key },
                )
            } else {
                card
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, CardOverlayUiState.Closed)

    /** Lifts the card named by [id], a `CardKey` (a bare QID for soccer). Does nothing while another card is open. */
    fun open(id: String) {
        if (card.value !is CardOverlayUiState.Closed) return
        card.value = CardOverlayUiState.Loading(id)
        opening =
            viewModelScope.launch {
                val athlete = loadAthlete(id)
                if (athlete == null) {
                    card.value = CardOverlayUiState.Failed(id)
                    return@launch
                }
                val config = sport(athlete.sport)
                // A sport without per-team numbers names its honours on the rail; soccer counts them.
                val rows =
                    railRows(
                        TimelineBuilder.build(athlete),
                        listAwards =
                            config != null && config.teamStatKeys.isEmpty(),
                    )
                card.value = CardOverlayUiState.Open(athlete, config, rows, year = null, pinned = false)
                // Started before anything suspends, so a close from here on always cancels it.
                dwell =
                    launch {
                        delay(dwellMillis)
                        interests.record(athlete, Signal.DWELL)
                    }
                user.setBadge(athlete.id, null)
                interests.record(athlete, Signal.OPEN)
            }
    }

    /** Turns the card to [year]'s face (a rail row was tapped). */
    fun selectYear(year: Int) = updateOpen { it.copy(year = year) }

    /** "Back to today": turns the card back to its front. */
    fun backToToday() = updateOpen { it.copy(year = null) }

    /**
     * Pins [athlete] with alerts [notify], or changes them on an existing pin. A new pin is an
     * interest signal. Calls [onFull], saving nothing, when no more cards can be pinned.
     */
    fun pin(
        athlete: Athlete,
        notify: Boolean,
        onFull: () -> Unit,
    ) {
        viewModelScope.launch {
            val new = user.pins.first().none { it.key == athlete.key }
            when {
                !user.pin(athlete, notify) -> onFull()
                new -> interests.record(athlete, Signal.PIN)
            }
        }
    }

    fun unpin(athleteId: String) {
        viewModelScope.launch { user.unpin(athleteId) }
    }

    /**
     * Starts putting the card down: it turns back to its front and drops onto the table. Returns
     * the athlete to put on the table, or null when no card is open; [dropped] ends the close.
     * A card that failed to load closes at once.
     */
    fun close(): Athlete? {
        dwell?.cancel()
        return when (val current = card.value) {
            is CardOverlayUiState.Open -> {
                if (current.closing) return null
                card.value = current.copy(year = null, closing = true)
                current.athlete
            }

            is CardOverlayUiState.Loading, is CardOverlayUiState.Failed -> {
                opening?.cancel()
                card.value = CardOverlayUiState.Closed
                null
            }

            CardOverlayUiState.Closed -> {
                null
            }
        }
    }

    /** The card has landed on the table. */
    fun dropped() {
        if ((card.value as? CardOverlayUiState.Open)?.closing == true) card.value = CardOverlayUiState.Closed
    }

    private fun updateOpen(change: (CardOverlayUiState.Open) -> CardOverlayUiState.Open) {
        card.update { if (it is CardOverlayUiState.Open && !it.closing) change(it) else it }
    }

    companion object {
        /** An open card that stays up this long counts as dwell time (T6). */
        const val DWELL_MILLIS = 5_000L

        /** Share is out of scope for now (PLAN.md section 11, decision 9); its button stays hidden. */
        const val SHARE_ENABLED = false
    }
}
