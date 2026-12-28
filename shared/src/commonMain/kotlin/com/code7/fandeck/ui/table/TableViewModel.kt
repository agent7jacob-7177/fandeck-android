package com.code7.fandeck.ui.table

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.content.SportPackDownload
import com.code7.fandeck.data.content.packAthlete
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Pack
import com.code7.fandeck.data.settings.DeckChoice
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.data.user.Interest
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.TableSpot
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.JavaRandom
import com.code7.fandeck.domain.table.CardKey
import com.code7.fandeck.domain.table.Dealer
import com.code7.fandeck.domain.table.DeckOptions
import com.code7.fandeck.domain.table.Decks
import com.code7.fandeck.domain.table.InMemorySeenCards
import com.code7.fandeck.domain.table.SeenCards
import com.code7.fandeck.domain.table.WindowDp
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.ui.theme.sportStyle
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * One card on the table, in deal order. [slot] is the saved table position of a pinned card, and
 * [spot] where it was last dropped by hand, normalised to the table (task 555).
 * [landings] counts the times the card was put back down from the overlay since the deal; each one
 * plays the landing (overshoot and glow).
 */
data class TableCardUi(
    val athlete: Athlete,
    val wildcard: Boolean,
    val pinned: Boolean,
    val badge: String?,
    val slot: Int?,
    val landings: Int = 0,
    val spot: TableSpot? = null,
    val alertsOn: Boolean = false,
    /** The grid place this card was dealt into, an index into `evenSlots` (task 2518). */
    val place: Int? = null,
    /** Where this card lies when it takes no grid place: a pin moved before the deal (task 2518). */
    val offGrid: TableSpot? = null,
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
     * the cards with `layoutTable`. The first [dealtCount] cards were dealt; the rest were put
     * down from the overlay since, each into a free slot.
     *
     * [personalised] is true when the deal had interests to go on. [interests] are the strongest
     * ones as they are now, and [forYou] is how many cards of a deal are not wildcards.
     * [bannerHidden] is true when the user has hidden the "Dealt for you" banner.
     * [deck] names the extra deck the cards came from (task 534); null for the featured deck.
     * [places] is set on a deal made while pins lay moved (task 2518): the number of grid places,
     * which sets the columns, rows and card size however many cards there are. [givenUp] are those
     * left empty so no card buries a moved pin (task 2565).
     */
    data class Dealt(
        val number: Int,
        val seed: Long,
        val cards: List<TableCardUi>,
        val notice: TableNotice?,
        val dealtCount: Int = cards.size,
        val personalised: Boolean = false,
        val interests: List<InterestRow> = emptyList(),
        val forYou: Int = TableViewModel.PHONE_CARDS - TableViewModel.WILDCARDS,
        val bannerHidden: Boolean = false,
        val deck: DeckLabel? = null,
        val sportChips: SportChips? = null,
        val places: Int? = null,
        val givenUp: List<Int> = emptyList(),
    ) : TableUiState {
        /** Whether the table shows the "Dealt for you" banner: a personalised deal it is not hidden on. */
        val banner: Boolean get() = personalised && interests.isNotEmpty() && !bannerHidden
    }
}

/**
 * The table's sport chips (MULTI_SPORT.md section 3.3): the [sports] to choose from, in the picker's
 * order, and the [selected] one; null is "All". Only there are two or more sports to choose from.
 */
data class SportChips(
    val sports: List<String>,
    val selected: String?,
)

/** The extra deck a deal came from: the pack's [title], and [team] when the deck is one team's. */
data class DeckLabel(
    val title: String,
    val team: String?,
)

/** State of an on-demand sport pack download triggered from the deck sheet (task 2043). */
sealed interface DeckDownloadState {
    data object Idle : DeckDownloadState

    data class Downloading(
        val packId: String,
    ) : DeckDownloadState

    data class Failed(
        val packId: String,
    ) : DeckDownloadState
}

/**
 * The card table (Home). Deals [cardCount] cards from the reviewed pack athletes once content is
 * [ready], and again on [dealAgain]. Pinned cards are dealt every time (they count toward
 * [cardCount] until one is moved, see [tableWindow]); pin and badge changes update the cards on the
 * table without a new deal.
 * A pinned athlete outside the reviewed pack is not dealt (decision 3) but still lies on the
 * table: [live] fetches it (the app passes `AthleteRepository.athlete`).
 *
 * [columns] is the table's column count until the screen reports the one it laid out
 * (it sets [columns]); [putDown] uses it to tell whether a free slot is left.
 *
 * [bannerHidden] is the stored choice to hide the "Dealt for you" banner, and [saveBannerHidden]
 * stores a new one (the app passes `SettingsRepository`; task 418).
 *
 * [online] says whether there is a network; [offline] drives the table's note (task 428).
 *
 * [deck] is the stored deck choice and [saveDeck] stores a new one (task 534). The featured deck
 * deals reviewed athletes only; an extra pack's deck deals its athletes, reviewed or not.
 *
 * [followedSports] are the sports the user follows (never empty); the table deals from those only. With
 * two or more of them in the deck, [sportFilter] is the stored chip choice (null is "All") and
 * [saveSportFilter] stores a new one; see [chooseSport].
 *
 * [seen] keeps each deck's cards already dealt in this round (task 556): a deal shows the deck's
 * unseen cards first, and the round starts again once the whole deck has been shown.
 *
 * [tableWindow] is a first guess at the table's size, until the screen reports the one it measured.
 * A deal made while pinned cards lie moved fills the places they leave free on it ([placePlan]).
 * Before the screen has measured, such a deal uses the table of the last start if it still fits the
 * window: [measuredTable] holds it and [saveMeasuredTable] stores a new one (task 2565).
 */
@Suppress("TooManyFunctions") // one entry point per table action; the deal rules live in Dealer and Decks
class TableViewModel(
    private val content: ContentRepository,
    private val user: UserRepository,
    private val interests: InterestRepository,
    private val dealer: Dealer,
    ready: StateFlow<Boolean>,
    cardCount: Int = PHONE_CARDS,
    private val random: JavaRandom = JavaRandom(),
    private val live: suspend (String) -> Athlete? = { null },
    columns: Int = PHONE_COLUMNS,
    bannerHidden: Flow<Boolean> = flowOf(false),
    private val saveBannerHidden: suspend (Boolean) -> Unit = {},
    online: Flow<Boolean> = flowOf(true),
    private val deck: Flow<DeckChoice> = flowOf(DeckChoice()),
    private val saveDeck: suspend (DeckChoice) -> Unit = {},
    private val seen: SeenCards = InMemorySeenCards(),
    private val followedSports: Flow<Set<String>> = flowOf(Sports.ALL.toSet()),
    private val sportFilter: Flow<String?> = flowOf(null),
    private val saveSportFilter: suspend (String?) -> Unit = {},
    private val downloadSportPack: suspend (String) -> SportPackDownload = { SportPackDownload.Unknown },
    tableWindow: TableWindow? = null,
    private val measuredTable: Flow<String?> = flowOf(null),
    private val saveMeasuredTable: suspend (String) -> Unit = {},
) : ViewModel() {
    /** The deck the user chose in this session; null until it is read from [deck]. */
    private val chosen = MutableStateFlow<DeckChoice?>(null)

    private val _deckDownload = MutableStateFlow<DeckDownloadState>(DeckDownloadState.Idle)

    /** Progress or failure of an on-demand league sport pack download from the deck sheet. */
    val deckDownload: StateFlow<DeckDownloadState> = _deckDownload
    private var deckDownloadJob: Job? = null

    /** What the deck choice offers; null while no extra pack or sport pack is listed. */
    val decks: StateFlow<DeckOptions?> =
        combine(
            combine(content.extraPacks, content.sportPacks, content.packs) { extras, sportPacks, packs ->
                Triple(extras, sportPacks, packs)
            },
            combine(content.index, followedSports, chosen) { index, followed, choice ->
                Triple(index, followed, choice)
            },
        ) { (extras, sportPacks, packs), (index, followed, choice) ->
            val available = Decks.available(extras, index?.clubDecks.orEmpty())
            Decks.groupedOptions(
                choice = choice ?: DeckChoice(),
                extras = available,
                sportPackRefs = index?.sportPacks.orEmpty(),
                sportPacks = sportPacks,
                featuredSoccer = packs[Sports.SOCCER],
                followed = followed,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    /**
     * Deals from [choice] at once and keeps it for the next start. When [choice] names a sport pack
     * not yet installed, fetches it with [downloadSportPack] first and invokes [onReady] on success.
     */
    fun chooseDeck(
        choice: DeckChoice,
        onReady: () -> Unit = {},
    ) {
        val packId = choice.packId
        if (packId != null && needsSportPackDownload(packId)) {
            startSportPackDownload(choice, packId, onReady)
            return
        }
        cancelDeckDownload()
        applyDeck(choice)
        onReady()
    }

    /** Cancels any in-flight sport pack download and clears any failed download error. */
    fun cancelDeckDownload() {
        deckDownloadJob?.cancel()
        deckDownloadJob = null
        _deckDownload.value = DeckDownloadState.Idle
    }

    private fun needsSportPackDownload(packId: String): Boolean =
        packId !in content.sportPacks.value &&
            packId !in content.extraPacks.value &&
            content.index.value
                ?.sportPacks
                .orEmpty()
                .any { it.usable && it.sport != Sports.SOCCER && it.packId == packId }

    private fun startSportPackDownload(
        choice: DeckChoice,
        packId: String,
        onReady: () -> Unit,
    ) {
        deckDownloadJob?.cancel()
        _deckDownload.value = DeckDownloadState.Downloading(packId)
        deckDownloadJob =
            viewModelScope.launch {
                when (downloadSportPack(packId)) {
                    SportPackDownload.Installed, SportPackDownload.AlreadyInstalled -> {
                        _deckDownload.value = DeckDownloadState.Idle
                        applyDeck(choice)
                        dealing?.join()
                        onReady()
                    }

                    SportPackDownload.Failed, SportPackDownload.Unknown -> {
                        _deckDownload.value = DeckDownloadState.Failed(packId)
                    }
                }
            }
    }

    private fun applyDeck(choice: DeckChoice) {
        chosen.value = choice
        viewModelScope.launch { saveDeck(choice) }
        val previous = dealing
        dealing =
            viewModelScope.launch {
                previous?.join()
                deal()
            }
    }

    /** The sport chosen in this session; null until it is read from [sportFilter], then a [SportPick]. */
    private val pickedSport = MutableStateFlow<SportPick?>(null)

    private data class SportPick(
        val sport: String?,
    )

    /** Deals from [sport] only (null: all sports) at once and keeps it for the next start. */
    fun chooseSport(sport: String?) {
        pickedSport.value = SportPick(sport)
        viewModelScope.launch { saveSportFilter(sport) }
        val previous = dealing
        dealing =
            viewModelScope.launch {
                previous?.join()
                deal()
            }
    }

    val offline: StateFlow<Boolean> =
        online.map { !it }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false)

    /** The table's column count; the table screen sets the one it picked from the window (task 419). */
    var columns: Int = columns
        set(value) {
            if (value > 0) field = value
        }

    /**
     * Cards per deal: the device's baseline until the table screen sets the number its window holds
     * (task 554). A new number takes effect at the next deal; the cards on the table stay.
     */
    var cardCount: Int = cardCount
        set(value) {
            if (value > 0) field = value
        }

    /** [cardCount] for a deal under the sport chips, where a short window holds fewer (task 2882). */
    var chipsCardCount: Int? = null

    /** The table as last measured; like [cardCount], a new one takes effect at the next deal. */
    var tableWindow: TableWindow? = tableWindow
        set(value) {
            field = value
            if (value != null) remember(value)
        }

    /** The tilts the pinned cards lie at on the screen, by card key: they keep them at the next deal. */
    var pinTilts: Map<String, Float> = emptyMap()

    /** Whether the screen has reported a table yet; until then [tableWindow] is the first guess. */
    private var measured = false

    /** The band at the bottom the last note took, in dp; the deck strip while no note was seen. */
    private var noteBottom = TableSpec.DECK_STRIP
    private var tableSave: Job? = null

    private fun remember(window: TableWindow) {
        measured = true
        if (window.bottom > TableSpec.DECK_STRIP) noteBottom = window.bottom
        val table = MeasuredTable(window.width, window.height, window.fontScale, noteBottom, cardCount)
        val previous = tableSave
        tableSave =
            viewModelScope.launch {
                previous?.join()
                saveMeasuredTable(table.encode())
            }
    }

    /**
     * The table and the limit a deal with moved pins is planned on: the measured one, and before
     * that the last start's if it fits, else the guess. Its bottom is what [notice] will take.
     */
    private suspend fun planTable(notice: TableNotice?): Pair<TableWindow, Int>? {
        val window = tableWindow ?: return null
        val last =
            if (measured) null else MeasuredTable.decode(measuredTable.first())?.takeIf { it.fits(window) }
        last?.let { noteBottom = it.noteBottom }
        val table = last?.let { window.copy(height = it.height) } ?: window
        val bottom = if (notice == null) TableSpec.DECK_STRIP else maxOf(table.bottom, noteBottom)
        return table.copy(bottom = bottom) to (last?.limit ?: cardCount)
    }

    /** The latest drop being saved, after the ones before it: a deal waits for it. */
    private var spotSave: Job? = null

    /** Hides the "Dealt for you" banner, or with false brings it back; the choice is kept. */
    fun setBannerHidden(hidden: Boolean) {
        viewModelScope.launch { saveBannerHidden(hidden) }
    }

    private data class Card(
        val athlete: Athlete,
        val wildcard: Boolean,
        val landings: Int = 0,
        val place: Int? = null,
        val offGrid: TableSpot? = null,
    )

    private data class Deal(
        val number: Int,
        val seed: Long,
        val cards: List<Card>,
        val notice: TableNotice?,
        val dealtCount: Int = cards.size,
        val personalised: Boolean = false,
        val deck: DeckChoice = DeckChoice(),
        val size: Int = cards.size,
        val chips: SportChips? = null,
        val places: Int? = null,
        val givenUp: List<Int> = emptyList(),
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
        combine(table, user.pins, interests.weights, bannerHidden) { table, pins, weights, hidden ->
            when (table) {
                Table.Loading -> {
                    TableUiState.Loading
                }

                Table.Empty -> {
                    TableUiState.Empty
                }

                is Table.Dealt -> {
                    table.deal
                        .toUi(
                            pins.associateBy { it.key },
                            weights,
                        ).copy(bannerHidden = hidden)
                }
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, TableUiState.Loading)

    /**
     * The sports the featured deck dealt last (null before the first deal): what [dealableSports] said
     * then, and the effective deck last dealt. A change deals again once (task 2158 / 2043).
     */
    private var dealtSports: Set<String>? = null
    private var dealtDeck: DeckChoice? = null

    /** Whether a card is lifted off the table; the table screen sets it. The table does not deal by itself then. */
    var lifted: Boolean = false

    init {
        dealing =
            viewModelScope.launch {
                ready.first { it }
                deal()
            }
        viewModelScope.launch {
            ready.first { it }
            dealableChanges().collect { (followed, sports) ->
                dealing?.join()
                if (shouldRedealOnChange(followed, sports)) {
                    // Kept like a user's deal, so one that is asked for meanwhile waits for this one.
                    dealing = viewModelScope.launch { deal() }
                }
            }
        }
        // A new stats.json changes numbers, not the deal: the cards on the table take them where they lie.
        viewModelScope.launch {
            content.stats.drop(1).collect {
                dealing?.join()
                table.update { if (it is Table.Dealt) Table.Dealt(it.deal.withNewNumbers()) else it }
            }
        }
    }

    private fun Deal.withNewNumbers(): Deal =
        copy(cards = cards.map { it.copy(athlete = content.packAthlete(it.athlete.key) ?: it.athlete) })

    private fun shouldRedealOnChange(
        followed: Set<String>,
        sports: Set<String>,
    ): Boolean {
        if (lifted) return false
        val packId = dealtDeck?.packId
        return if (packId == null) sports != dealtSports else packId !in currentInstalledDecks(followed)
    }

    private fun currentInstalledDecks(followed: Set<String>): Map<String, Pack> {
        val clubDecks =
            content.index.value
                ?.clubDecks
                .orEmpty()
        val extras = Decks.available(content.extraPacks.value, clubDecks)
        return Decks.installedDecks(
            extras = extras,
            sportPackRefs =
                content.index.value
                    ?.sportPacks
                    .orEmpty(),
            sportPacks = content.sportPacks.value,
            featuredSoccer = content.packs.value[Sports.SOCCER],
            followed = followed,
        )
    }

    /**
     * The sports the featured deck can deal now: followed ones that have an installed featured pack
     * (soccer: its bundled pack). Several star packs arrive one after another, so a change is
     * taken after [DEAL_DEBOUNCE_MS] of quiet; a newer version of an installed pack changes nothing.
     */
    @OptIn(FlowPreview::class)
    private fun dealableChanges(): Flow<Pair<Set<String>, Set<String>>> =
        combine(followedSports, content.packs, content.sportPacks, content.index) { followed, _, _, _ ->
            followed to dealableSports(followed)
        }.distinctUntilChanged().debounce(DEAL_DEBOUNCE_MS)

    private fun dealableSports(followed: Set<String>): Set<String> {
        val installed = featuredSportPacks().mapTo(mutableSetOf()) { it.sport }
        if (Sports.SOCCER in content.packs.value) installed += Sports.SOCCER
        return followed.filterTo(mutableSetOf()) { it in installed }
    }

    /** Tapping the deck, or the "Deal again" accessibility action. */
    fun dealAgain() {
        if (dealing?.isActive == true) return
        dealing = viewModelScope.launch { deal() }
    }

    /** Forgets every learned interest. The cards stay; the next deal is random. */
    fun resetInterests() {
        viewModelScope.launch { interests.reset() }
    }

    /** Hides the toast or the tip. */
    fun dismissNotice() {
        table.update { if (it is Table.Dealt) Table.Dealt(it.deal.copy(notice = null)) else it }
    }

    /**
     * Puts [athlete]'s card down after the overlay closes. A card already on the table lands back
     * in its place. Another goes into a free slot of the table's grid (sized for [cardCount]); when the grid is full it
     * takes the place of the last card that is neither pinned nor put down. Cards that take no grid
     * place (moved pins) do not fill it. A card put down while
     * a deal is being made waits for it; with no table to lie on, nothing happens.
     */
    fun putDown(athlete: Athlete) {
        viewModelScope.launch {
            // A linked card can be closed before the first deal is on the table.
            dealing?.join()
            val pins = user.pins.first().associateBy { it.key }
            table.update { table ->
                if (table is Table.Dealt) Table.Dealt(table.deal.putDown(athlete, pins)) else table
            }
        }
    }

    private fun Deal.putDown(
        athlete: Athlete,
        pins: Map<String, Pin>,
    ): Deal {
        val index = cards.indexOfFirst { it.athlete.key == athlete.key }
        if (index >= 0) {
            return copy(
                cards =
                    cards.toMutableList().also {
                        it[index] =
                            it[index].copy(landings = it[index].landings + 1)
                    },
            )
        }
        // A moved pin lands where it was left and takes no grid place.
        val spot = places?.let { pins[athlete.key]?.spot }
        val landed = Card(athlete, wildcard = false, landings = 1, offGrid = spot)
        // The grid has room for a full deal, rounded up to whole rows (10 cards: 12 slots on phones).
        // A place given up to keep a moved pin in sight counts as taken.
        val taken = cards.count { it.offGrid == null } + givenUp.size
        val capacity = (maxOf(taken, size) + columns - 1) / columns * columns
        val replaced =
            cards.indices.take(dealtCount).lastOrNull { i ->
                cards[i].landings == 0 && cards[i].offGrid == null && cards[i].athlete.key !in pins
            }
        return when {
            landed.offGrid != null || taken < capacity || replaced == null -> {
                copy(cards = cards + landed)
            }

            else -> {
                val inItsPlace = landed.copy(place = cards[replaced].place)
                copy(cards = cards.toMutableList().also { it[replaced] = inItsPlace })
            }
        }
    }

    /** Saves the table position a pinned card was given, so it keeps it at the next deal. */
    fun keepSlot(
        athleteId: String,
        slot: Int,
    ) {
        viewModelScope.launch { user.setSlot(CardKey.idOf(athleteId), slot) }
    }

    /**
     * Saves where card [athleteId] was dropped (task 555), so a pinned card lies there again after
     * a restart or the next deal. Kept only for pinned cards; an unpinned card's drop is ignored.
     */
    fun keepSpot(
        athleteId: String,
        spot: TableSpot,
    ) {
        val previous = spotSave
        spotSave =
            viewModelScope.launch {
                previous?.join()
                user.setSpot(CardKey.idOf(athleteId), spot)
            }
    }

    private suspend fun deal() {
        val choice = chosen.value ?: deck.first().also { chosen.compareAndSet(null, it) }
        val followed = followedSports.first()
        val installedDecks = currentInstalledDecks(followed)
        val used = Decks.effective(choice, installedDecks)
        dealtDeck = used
        dealtSports = if (used.packId == null) dealableSports(followed) else dealtSports
        val deckPool =
            Decks
                .pool(used, content.packs.value.values, installedDecks, featuredSportPacks())
                .filter { it.sport in followed }
        val pick = pickedSport.value ?: SportPick(sportFilter.first()).also { pickedSport.compareAndSet(null, it) }
        val chips = sportChips(deckPool, pick.sport)
        val pool = chips?.selected?.let { sport -> deckPool.filter { it.sport == sport } } ?: deckPool
        if (pool.isEmpty()) {
            table.value = Table.Empty
            return
        }
        val weights = interests.weights.first()
        val previous = (table.value as? Table.Dealt)?.deal
        val notice =
            when {
                weights.isEmpty() -> TableNotice.RANDOM_DEAL
                previous == null -> TableNotice.TIP
                else -> null
            }
        val seed = random.nextLong()
        val hand = dealCards(pool, followed, used, weights, Look(notice, seed, limit(chips)))
        table.value =
            Table.Dealt(
                Deal(
                    number = (previous?.number ?: 0) + 1,
                    seed = seed,
                    cards = hand.cards,
                    notice = notice,
                    personalised = weights.isNotEmpty(),
                    deck = used,
                    size = hand.size,
                    chips = chips,
                    places = hand.places,
                    givenUp = hand.givenUp,
                ),
            )
    }

    private fun limit(chips: SportChips?): Int = chips?.let { chipsCardCount } ?: cardCount

    /** What a deal shows besides its cards, and so what they are planned with. */
    private data class Look(
        val notice: TableNotice?,
        val seed: Long,
        val limit: Int,
    )

    /** A deal's [cards], its limit, and how they lie on places; see [Deal]. */
    private data class Hand(
        val cards: List<Card>,
        val size: Int,
        val places: Int? = null,
        val givenUp: List<Int> = emptyList(),
    )

    /**
     * The cards of a new deal from [pool], the pins first. Once a pinned card lies moved they are
     * laid on grid places (task 2518), as the table will draw them with [look].
     */
    private suspend fun dealCards(
        pool: List<Athlete>,
        followed: Set<String>,
        used: DeckChoice,
        weights: List<Interest>,
        look: Look,
    ): Hand {
        // A card dropped just before this deal must be seen where it was dropped.
        spotSave?.join()
        // A pin of a switched-off sport is kept but not dealt; it comes back with the sport.
        val pinned =
            user.pins
                .first()
                .filter { it.sport in followed }
                .associateBy { it.key }
        val pins = pinned.keys
        val poolIds = pool.mapTo(mutableSetOf()) { it.key }
        val fetched = pins.filter { it !in poolIds }.mapNotNull { key -> live(key)?.let { key to it } }.toMap()
        // Pins in the order they are dealt: those outside the pool first, then the pool's.
        val onTable = (fetched.keys + pool.map { it.key }.filter { it in pins }).mapNotNull { pinned[it] }
        // Only moved pins change the deal; until one is, every pin takes one of the `size` places.
        val planned = if (onTable.any { it.spot != null }) planTable(look.notice) else null
        // A low window deals fewer cards (task 2882), but still every pin a phone's deal would.
        val size = maxOf(planned?.second ?: look.limit, minOf(onTable.size, PHONE_CARDS))
        val plan = planned?.let { placePlan(size, it.first, onTable, look.seed, pinTilts) }
        val leftOut = plan?.leftOut.orEmpty()
        val outside = fetched.filterKeys { it !in leftOut }.values
        val livePins = if (plan == null) outside.take(size) else outside.toList()
        // The dealer's count covers the pool's pins and the new cards.
        val count = plan?.let { onTable.size - leftOut.size - livePins.size + it.newCards } ?: (size - livePins.size)
        val seenBefore = seen.get(used)
        val dealt = dealer.deal(pool.filter { it.key !in leftOut }, pins, weights, count, WILDCARDS, seenBefore)
        seen.set(used, Dealer.nextSeen(pool, pins, seenBefore, dealt))
        val cards =
            livePins.map { Card(it, wildcard = false) } +
                // A deal with no interests to go on is all random: no card is a wildcard.
                dealt.map { Card(it.athlete, wildcard = it.wildcard && weights.isNotEmpty()) }
        return if (plan == null) {
            Hand(cards, size)
        } else {
            Hand(placed(cards, plan, pinned), size, places = size, givenUp = plan.givenUp)
        }
    }

    /** [cards] with where each lies under [plan]: a moved pin at its spot, a kept one in its slot, the rest placed. */
    private fun placed(
        cards: List<Card>,
        plan: PlacePlan,
        pins: Map<String, Pin>,
    ): List<Card> {
        val open = plan.open.iterator()
        return cards.map { card ->
            val pin = pins[card.athlete.key]
            when {
                pin?.spot != null -> card.copy(offGrid = pin.spot)
                pin != null && pin.key !in plan.unplaced -> card
                else -> card.copy(place = open.next())
            }
        }
    }

    /** The installed featured sport packs, by `pack_id`: what the featured deal draws the five other sports from. */
    private fun featuredSportPacks(): List<Pack> {
        val featured =
            content.index.value
                ?.sportPacks
                .orEmpty()
                .filter { it.featured }
                .mapTo(mutableSetOf()) { it.packId }
        return content.sportPacks.value.entries
            .filter { it.key in featured }
            .sortedBy { it.key }
            .map { it.value }
    }

    /**
     * The chips for [pool]'s sports, in the picker's order; null while it holds fewer than two sports the app
     * knows. A [picked] sport that is not in the pool counts as "All".
     */
    private fun sportChips(
        pool: List<Athlete>,
        picked: String?,
    ): SportChips? {
        val present = pool.mapTo(mutableSetOf()) { it.sport }.filter { sportStyle(it) != null }
        val sports = Sports.ALL.filter { it in present }
        return if (sports.size < 2) null else SportChips(sports, picked?.takeIf { it in sports })
    }

    private fun deckTitle(id: String): String =
        if (id == Decks.SOCCER_FEATURED_ID) {
            content.packs.value[Sports.SOCCER]
                ?.title
                .orEmpty()
        } else {
            content.extraPacks.value[id]?.title
                ?: content.sportPacks.value[id]?.title
                ?: content.index.value
                    ?.clubDecks
                    ?.firstOrNull { it.deckId == id }
                    ?.title
                ?: content.index.value
                    ?.sportPacks
                    ?.firstOrNull { it.packId == id }
                    ?.title
                ?: id
        }

    private fun Deal.toUi(
        pins: Map<String, Pin>,
        weights: List<Interest>,
    ) = TableUiState.Dealt(
        number = number,
        seed = seed,
        cards =
            cards.map { card ->
                val pin = pins[card.athlete.key]
                TableCardUi(
                    card.athlete,
                    card.wildcard,
                    pinned = pin != null,
                    badge = pin?.badge,
                    slot = pin?.slot,
                    landings = card.landings,
                    spot = pin?.spot,
                    alertsOn = pin?.notify == true,
                    place = card.place,
                    offGrid = card.offGrid,
                )
            },
        notice = notice,
        dealtCount = dealtCount,
        personalised = personalised,
        interests = interestRows(weights, withSports = sportCount(content) > 1) { content.sport(it)?.name },
        forYou = maxOf(size, dealtCount) - WILDCARDS,
        places = places,
        givenUp = givenUp,
        deck =
            deck.packId?.let { id ->
                DeckLabel(deckTitle(id), deck.team)
            },
        sportChips = chips,
    )

    companion object {
        /**
         * Cards per deal on phones and on tablets (PLAN.md section 11, decision 2): the baseline.
         * A window with room for more roomy cards deals more (task 554, `TableGeometry.capacity`).
         */
        const val PHONE_CARDS = 10
        const val TABLET_CARDS = 16
        const val WILDCARDS = 2
        const val DEAL_DEBOUNCE_MS = 1_000L
        const val TABLET_MIN_WIDTH_DP = 600
        const val PHONE_COLUMNS = 4
        const val NARROW_COLUMNS = 3

        /** Phones at least this wide (dp) lay the table out in four columns (task 419). */
        const val FOUR_COLUMN_MIN_WIDTH_DP = 336

        /**
         * A first guess at the table's columns before the screen sets [columns]:
         * four, or three on a phone narrower than [FOUR_COLUMN_MIN_WIDTH_DP].
         */
        fun columns(smallestWidthDp: Int): Int =
            if (smallestWidthDp < FOUR_COLUMN_MIN_WIDTH_DP) NARROW_COLUMNS else PHONE_COLUMNS

        /** The system bars a window's height includes, guessed (dp), until the table is measured. */
        private const val BARS_GUESS_DP = 80

        /** The table of a window of [window]'s size before it is measured, less a guess at the system bars. */
        fun firstTableWindow(window: WindowDp): TableWindow =
            TableWindow(
                window.widthDp.toFloat(),
                (window.heightDp - BARS_GUESS_DP).toFloat(),
                fontScale = window.fontScale,
            )

        /**
         * Cards for the first deal, before the table screen has measured the table: what a window
         * of [window]'s size in dp holds, less a guess at the system bars (task 554).
         */
        fun firstCardCount(window: WindowDp): Int =
            TableGeometry.capacity(
                window.widthDp.toFloat(),
                (window.heightDp - BARS_GUESS_DP).toFloat(),
                cardCount(window.smallestWidthDp),
                window.fontScale,
            )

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

/** How many sports the packs have athletes for: while it is one, interests leave sport out. */
private fun sportCount(content: ContentRepository): Int =
    content.packs.value.values
        .flatMap { it.athletes }
        .mapTo(mutableSetOf()) { it.sport }
        .size
