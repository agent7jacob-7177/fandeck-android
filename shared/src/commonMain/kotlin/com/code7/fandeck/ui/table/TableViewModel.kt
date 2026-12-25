package com.code7.fandeck.ui.table

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.content.SportPackDownload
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
import com.code7.fandeck.domain.table.PlaceRect
import com.code7.fandeck.domain.table.SeenCards
import com.code7.fandeck.domain.table.WindowDp
import com.code7.fandeck.domain.table.evenSlots
import com.code7.fandeck.domain.table.freePlaces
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
        val places: TablePlaces? = null,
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
 * [cardCount]); pin and badge changes update the cards on the table without a new deal.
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

    /**
     * The table as last measured, a guess from the window before that (task 2515). The next deal
     * finds its free places on it; the cards on the table stay.
     */
    var tableWindow: TableWindow? = tableWindow

    /** The drop being saved: a deal asked for right after it must see it (task 2515). */
    private var spotSave: Job? = null

    /** Hides the "Dealt for you" banner, or with false brings it back; the choice is kept. */
    fun setBannerHidden(hidden: Boolean) {
        viewModelScope.launch { saveBannerHidden(hidden) }
    }

    private data class Card(
        val athlete: Athlete,
        val wildcard: Boolean,
        val landings: Int = 0,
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
        val places: TablePlaces? = null,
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
    }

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
     * takes the place of the last card that is neither pinned nor put down. A card put down while
     * a deal is being made waits for it; with no table to lie on, nothing happens.
     */
    fun putDown(athlete: Athlete) {
        viewModelScope.launch {
            // A linked card can be closed before the first deal is on the table.
            dealing?.join()
            val pins = user.pins.first()
            val pinned = pins.mapTo(mutableSetOf()) { it.key }
            val spotted = pins.filter { it.spot != null }.mapTo(mutableSetOf()) { it.key }
            table.update { table ->
                if (table is Table.Dealt) Table.Dealt(table.deal.putDown(athlete, pinned, spotted)) else table
            }
        }
    }

    private fun Deal.putDown(
        athlete: Athlete,
        pinned: Set<String>,
        spotted: Set<String>,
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
        val landed = Card(athlete, wildcard = false, landings = 1)
        // The grid has room for a full deal, rounded up to whole rows (10 cards: 12 slots on phones).
        val capacity = (maxOf(cards.size, size) + columns - 1) / columns * columns
        val replaced =
            cards.indices.take(dealtCount).lastOrNull { i ->
                cards[i].landings == 0 && cards[i].athlete.key !in pinned
            }
        // Pins moved off the grid take no slot, however many of them there are.
        val offGrid =
            places?.let { grid ->
                cards.count { it.athlete.key in spotted && it.athlete.key !in grid.of }
            } ?: 0
        return when {
            cards.size - offGrid < capacity || replaced == null -> {
                copy(cards = cards + landed)
            }

            else -> {
                val old = cards[replaced].athlete.key
                copy(
                    cards = cards.toMutableList().also { it[replaced] = landed },
                    places =
                        places?.let { grid ->
                            val place = grid.of[old] ?: return@let grid
                            grid.copy(of = grid.of - old + (athlete.key to place))
                        },
                )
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
        spotSave?.join()
        // A pin of a switched-off sport is kept but not dealt; it comes back with the sport.
        val pinned =
            user.pins
                .first()
                .filter { it.sport in followed }
                .associateBy { it.key }
        val pins = pinned.keys
        val poolIds = pool.mapTo(mutableSetOf()) { it.key }
        val size = cardCount
        val livePins = pins.filter { it !in poolIds }.mapNotNull { live(it) }.take(size)
        val weights = interests.weights.first()
        val seenBefore = seen.get(used)
        val onTable = livePins.mapNotNull { pinned[it.key] } + pinned.values.filter { it.key in poolIds }
        val free = freeGrid(size, onTable)
        val count = dealerCount(size, free, livePins.size)
        val dealt = dealer.deal(pool, pins, weights, count, WILDCARDS, seenBefore)
        seen.set(used, Dealer.nextSeen(pool, pins, seenBefore, dealt))
        val previous = (table.value as? Table.Dealt)?.deal
        val notice = dealNotice(random = weights.isEmpty(), first = previous == null)
        table.value =
            Table.Dealt(
                Deal(
                    number = (previous?.number ?: 0) + 1,
                    seed = random.nextLong(),
                    cards =
                        livePins.map { Card(it, wildcard = false) } +
                            // A deal with no interests to go on is all random: no card is a wildcard.
                            dealt.map { Card(it.athlete, wildcard = it.wildcard && weights.isNotEmpty()) },
                    notice = notice,
                    personalised = weights.isNotEmpty(),
                    deck = used,
                    size = size,
                    chips = chips,
                    places = free?.let { tablePlaces(size, it, livePins + dealt.map { card -> card.athlete }, pinned) },
                ),
            )
    }

    /** Every card on the table but the pins that keep a slot or lie off the grid gets a free place. */
    private fun tablePlaces(
        size: Int,
        grid: FreeGrid,
        cards: List<Athlete>,
        pins: Map<String, Pin>,
    ): TablePlaces {
        val placed =
            cards.map { it.key }.filter { key ->
                pins[key]?.let { it.spot == null && key !in grid.heldKeys } ?: true
            }
        return TablePlaces(size, placed.zip(grid.places).toMap())
    }

    /**
     * The cards the dealer picks, the deck's pins among them: one for each free place and each pin
     * that needs none, or with no [free] grid the deal's [size]; less the pins outside the deck.
     */
    private fun dealerCount(
        size: Int,
        free: FreeGrid?,
        livePins: Int,
    ): Int = ((free?.let { it.places.size + it.heldKeys.size + it.moved } ?: size) - livePins).coerceAtLeast(0)

    /**
     * The places free for the new cards and for any pin without a slot on this grid, the pins that
     * keep their slot, and how many pins were [moved] off the grid.
     */
    private data class FreeGrid(
        val places: List<Int>,
        val heldKeys: Set<String>,
        val moved: Int,
    )

    /**
     * The free places among [size] grid places, with [pins] on the table (task 2515). A pin never
     * moved keeps its slot; a moved one hides what it lies on. Null while no pin was moved (or the
     * table was never measured): the deal then counts every pin against [size], as before.
     */
    private fun freeGrid(
        size: Int,
        pins: List<Pin>,
    ): FreeGrid? {
        val spots = pins.mapNotNull { it.spot }
        val window = tableWindow?.takeIf { spots.isNotEmpty() && it.width > 0f && it.height > 0f } ?: return null
        val columns =
            TableGeometry.columns(window.width, window.height, size, window.fontScale, window.bottom)
        val area = TableArea(window.width, window.height, columns, window.bottom)
        val cardWidth = TableGeometry.cardWidth(size, area)
        val slots = evenSlots(size, columns)
        val places = slots.map { (column, row) -> TableGeometry.placeRect(column, row, size, area) }
        val moved =
            spots.map { spot ->
                val (x, y) = TableGeometry.fromSpot(spot, 0f, cardWidth, area)
                PlaceRect(x, y, cardWidth, cardWidth * TableSpec.CARD_ASPECT)
            }
        val rows = TableGeometry.rows(size, area)
        val held =
            pins.filter { pin -> pin.spot == null && pin.slot?.let { it >= 0 && it / columns < rows } == true }
        val still =
            held.map { pin ->
                val slot = checkNotNull(pin.slot)
                TableGeometry.placeRect(slot % columns, slot / columns, size, area)
            }
        // A pin never moved whose slot is not on this grid (it shrank) takes one of the free places.
        val slotless = pins.size - held.size - moved.size
        val free =
            freePlaces(
                places,
                moved + still,
                atLeast = size - pins.size + slotless,
                atMost = size - held.size,
            )
        return FreeGrid(free, held.mapTo(mutableSetOf()) { it.key }, moved.size)
    }

    /** The note after a deal: a [random] one says so; else the [first] one gives the tip. */
    private fun dealNotice(
        random: Boolean,
        first: Boolean,
    ): TableNotice? =
        when {
            random -> TableNotice.RANDOM_DEAL
            first -> TableNotice.TIP
            else -> null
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
                )
            },
        notice = notice,
        dealtCount = dealtCount,
        personalised = personalised,
        interests = interestRows(weights, withSports = sportCount(content) > 1) { content.sport(it)?.name },
        forYou = maxOf(size, dealtCount) - WILDCARDS,
        places = places,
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

        /** The table of a window of [window]'s size before it is measured: less a guess at the system bars. */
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
