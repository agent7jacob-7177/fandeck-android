package com.code7.fandeck.ui.card

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.Signal
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.CardMarks
import com.code7.fandeck.domain.RailRow
import com.code7.fandeck.domain.TimelineBuilder
import com.code7.fandeck.domain.cardMarks
import com.code7.fandeck.domain.railRows
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.ui.pin.PinState
import com.code7.fandeck.ui.pin.PinStepper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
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
        val pin: PinState,
        val closing: Boolean = false,
        /** What the changes recorded for this card mark on it (CARD_FEEL section 3). */
        val marks: CardMarks = CardMarks.None,
        /** Opened from a tapped alert: the card plays `ALERT_LANDED` when its [marks] show. */
        val fromAlert: Boolean = false,
    ) : CardOverlayUiState
}

/**
 * The lifted card (`main.html` screens 4–7): opens an athlete, turns the card to a rail year and
 * back, and closes it. Its [pinning] saves the pin for this card or one held on the table or in
 * search. Opening clears the card's badge and records an open signal; a card that stays open for
 * [dwellMillis] also records a dwell signal, once per opening.
 *
 * [loadAthlete] returns the athlete (featured pack first, then live) or null when it can't be had.
 * When [newNumbers] emits, a new `stats.json` is merged into the packs, and an open pack card takes what
 * [packAthlete] then has.
 */
class CardOverlayViewModel(
    private val loadAthlete: suspend (String) -> Athlete?,
    private val sport: (String) -> SportConfig?,
    private val user: UserRepository,
    private val interests: InterestRepository,
    private val dwellMillis: Long = DWELL_MILLIS,
    newNumbers: Flow<Unit> = emptyFlow(),
    private val packAthlete: (String) -> Athlete? = { null },
) : ViewModel() {
    private val card = MutableStateFlow<CardOverlayUiState>(CardOverlayUiState.Closed)
    private var opening: Job? = null
    private var dwell: Job? = null

    /** The one place that steps a pin, for the button on the card, a hold on the table and in search. */
    val pinning = PinStepper(user, interests, viewModelScope)

    /** Every pin. */
    val pins: StateFlow<List<Pin>> = user.pins.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val state: StateFlow<CardOverlayUiState> =
        combine(card, user.pins) { card, pins ->
            if (card is CardOverlayUiState.Open) {
                card.copy(pin = PinState.of(pins.firstOrNull { it.key == card.athlete.key }))
            } else {
                card
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, CardOverlayUiState.Closed)

    init {
        viewModelScope.launch { newNumbers.collect { takeNewNumbers() } }
    }

    /**
     * Lifts the card named by [id], a `CardKey` (a bare QID for soccer). Does nothing while another card is open.
     * [fromAlert] is true for a card opened from a tapped alert.
     */
    fun open(
        id: String,
        fromAlert: Boolean = false,
    ) {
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
                val entries = TimelineBuilder.build(athlete)
                val rows = railRows(entries, listAwards(athlete, config))
                val marks = cardMarks(athlete, config, entries, rows, user.recordedChanges(athlete.id))
                card.value =
                    CardOverlayUiState.Open(
                        athlete,
                        config,
                        rows,
                        year = null,
                        pin = PinState.OFF,
                        marks = marks,
                        fromAlert = fromAlert,
                    )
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

    // The card stays up and turned as it is; only what it shows is the new athlete's.
    private suspend fun takeNewNumbers() {
        // A card being lifted may have been read before the new file: it is taken again once it is up.
        card.first { it !is CardOverlayUiState.Loading }
        val current = card.value as? CardOverlayUiState.Open ?: return
        val athlete = packAthlete(current.athlete.key)?.takeIf { it != current.athlete } ?: return
        val entries = TimelineBuilder.build(athlete)
        val rows = railRows(entries, listAwards(athlete, current.sport))
        val marks = cardMarks(athlete, current.sport, entries, rows, user.recordedChanges(athlete.id))
        card.update { shown ->
            if (shown is CardOverlayUiState.Open && shown.athlete.key == athlete.key && !shown.closing) {
                val year = shown.year?.takeIf { year -> rows.any { it.year == year } }
                shown.copy(athlete = athlete, rows = rows, year = year, marks = marks)
            } else {
                shown
            }
        }
    }

    // Without teams (tennis) the titles are the career, so the rail names them; others count them.
    private fun listAwards(
        athlete: Athlete,
        sport: SportConfig?,
    ) = athlete.teams.isEmpty() && sport?.teamStatKeys?.isEmpty() == true

    /**
     * An alert for the card that is already up: shows what was recorded since it opened and lets
     * it play `ALERT_LANDED` again.
     */
    fun alertLanded() {
        val current = card.value as? CardOverlayUiState.Open ?: return
        if (current.closing) return
        viewModelScope.launch {
            val entries = TimelineBuilder.build(current.athlete)
            val marks =
                cardMarks(
                    current.athlete,
                    current.sport,
                    entries,
                    current.rows,
                    user.recordedChanges(current.athlete.id),
                )
            card.update {
                if (it is CardOverlayUiState.Open && it.athlete.key == current.athlete.key && !it.closing) {
                    it.copy(marks = marks, fromAlert = true)
                } else {
                    it
                }
            }
        }
    }

    /** Turns the card to [year]'s face (a rail row was tapped). */
    fun selectYear(year: Int) = updateOpen { it.copy(year = year) }

    /** "Back to today": turns the card back to its front. */
    fun backToToday() = updateOpen { it.copy(year = null) }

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
                // The marks are gone with the card: the next opening has none.
                if (!current.marks.isEmpty) viewModelScope.launch { user.clearRecordedChanges(current.athlete.id) }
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
