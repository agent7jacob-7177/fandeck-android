package com.code7.fandeck.ui.table

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.table.Dealer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Random

/** One card on the table, in deal order. [slot] is the saved table position of a pinned card. */
data class TableCardUi(
    val athlete: Athlete,
    val wildcard: Boolean,
    val pinned: Boolean,
    val badge: String?,
    val slot: Int?,
)

/** What the table says after a deal: the first-launch toast (screen 1) or the gesture tip (screen 2). */
enum class TableNotice {
    /** "Dealt n cards at random": the deal had no interests to go on. */
    RANDOM_DEAL,

    /** "Tap to pick up · hold to pin · deck deals again", for a returning user's first deal. */
    TIP,
}

sealed interface TableUiState {
    /** Content is not loaded yet. */
    data object Loading : TableUiState

    /** Content is loaded but no reviewed athlete can be dealt. */
    data object Empty : TableUiState

    /**
     * A deal on the table. [number] counts deals (it keys the deal animation) and [seed] places
     * the cards with `layoutTable`.
     */
    data class Dealt(
        val number: Int,
        val seed: Long,
        val cards: List<TableCardUi>,
        val notice: TableNotice?,
    ) : TableUiState
}

/**
 * The card table (Home). Deals [cardCount] cards from the reviewed pack athletes once content is
 * [ready], and again on [dealAgain]. Pinned cards are dealt every time (they count toward
 * [cardCount]); pin and badge changes update the cards on the table without a new deal.
 */
class TableViewModel(
    private val content: ContentRepository,
    private val user: UserRepository,
    private val interests: InterestRepository,
    private val dealer: Dealer,
    ready: StateFlow<Boolean>,
    private val cardCount: Int = PHONE_CARDS,
    private val random: Random = Random(),
) : ViewModel() {
    private data class Deal(
        val number: Int,
        val seed: Long,
        val cards: List<Pair<Athlete, Boolean>>,
        val notice: TableNotice?,
    )

    private sealed interface Table {
        data object Loading : Table

        data object Empty : Table

        data class Dealt(
            val deal: Deal,
        ) : Table
    }

    private val table = MutableStateFlow<Table>(Table.Loading)
    private var dealing: Job? = null

    val state: StateFlow<TableUiState> =
        combine(table, user.pins) { table, pins ->
            when (table) {
                Table.Loading -> TableUiState.Loading
                Table.Empty -> TableUiState.Empty
                is Table.Dealt -> table.deal.toUi(pins.associateBy { it.athleteId })
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, TableUiState.Loading)

    init {
        dealing =
            viewModelScope.launch {
                ready.first { it }
                deal()
            }
    }

    /** Tapping the deck, or the "Deal again" accessibility action. */
    fun dealAgain() {
        if (dealing?.isActive == true) return
        dealing = viewModelScope.launch { deal() }
    }

    /** Hides the toast or the tip. */
    fun dismissNotice() {
        table.update { if (it is Table.Dealt) Table.Dealt(it.deal.copy(notice = null)) else it }
    }

    /** Saves the table position a pinned card was given, so it keeps it at the next deal. */
    fun keepSlot(
        athleteId: String,
        slot: Int,
    ) {
        viewModelScope.launch { user.setSlot(athleteId, slot) }
    }

    private suspend fun deal() {
        val pool =
            content.packs.value.values
                .flatMap { it.athletes }
                .filter { it.reviewed }
                .distinctBy { it.id }
        if (pool.isEmpty()) {
            table.value = Table.Empty
            return
        }
        val pins = user.pins.first().mapTo(mutableSetOf()) { it.athleteId }
        val weights = interests.weights.first()
        val dealt = dealer.deal(pool, pins, weights, cardCount, WILDCARDS)
        val previous = (table.value as? Table.Dealt)?.deal
        val notice =
            when {
                weights.isEmpty() -> TableNotice.RANDOM_DEAL
                previous == null -> TableNotice.TIP
                else -> null
            }
        table.value =
            Table.Dealt(
                Deal(
                    number = (previous?.number ?: 0) + 1,
                    seed = random.nextLong(),
                    cards = dealt.map { it.athlete to it.wildcard },
                    notice = notice,
                ),
            )
    }

    private fun Deal.toUi(pins: Map<String, Pin>) =
        TableUiState.Dealt(
            number = number,
            seed = seed,
            cards =
                cards.map { (athlete, wildcard) ->
                    val pin = pins[athlete.id]
                    TableCardUi(athlete, wildcard, pinned = pin != null, badge = pin?.badge, slot = pin?.slot)
                },
            notice = notice,
        )

    companion object {
        /** Cards per deal on phones and on tablets (PLAN.md section 11, decision 2). */
        const val PHONE_CARDS = 10
        const val TABLET_CARDS = 16
        const val WILDCARDS = 2
        const val TABLET_MIN_WIDTH_DP = 600

        fun cardCount(smallestWidthDp: Int): Int =
            if (smallestWidthDp >=
                TABLET_MIN_WIDTH_DP
            ) {
                TABLET_CARDS
            } else {
                PHONE_CARDS
            }
    }
}
