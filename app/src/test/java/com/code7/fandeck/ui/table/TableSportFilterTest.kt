package com.code7.fandeck.ui.table

import android.content.Context
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.content.ContentSource
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.Pack
import com.code7.fandeck.data.model.PackRef
import com.code7.fandeck.data.model.SportPackRef
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.JavaRandom
import com.code7.fandeck.domain.table.Dealer
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.ui.theme.FanDeckTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.io.files.Path
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** The table's sport chips, and one QID that is a card in two sports (task 2042). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class TableSportFilterTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val dispatcher = StandardTestDispatcher()
    private val json = Json { ignoreUnknownKeys = true }
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db =
        Room
            .inMemoryDatabaseBuilder(context, FanDeckDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryCoroutineContext(dispatcher)
            .build()
    private val user = UserRepository(db.userDao())
    private val interests = InterestRepository(db.interestDao(), io = dispatcher)
    private val ready = MutableStateFlow(false)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun athlete(
        id: String,
        sport: String,
    ) = Athlete(id = id, name = "$sport $id", sport = sport, reviewed = true, countries = listOf("Country"))

    /** One QID, Q7, as a soccer, a cricket and a tennis card, and one more card of each of those sports. */
    private val soccer = listOf(athlete("Q7", "soccer"), athlete("Q1", "soccer"))
    private val cricket = listOf(athlete("Q7", "cricket"), athlete("Q2", "cricket"))
    private val tennis = listOf(athlete("Q7", "tennis"), athlete("Q3", "tennis"))

    private fun ref(
        sport: String,
        version: Int = 1,
    ) = SportPackRef(sport, "$sport-stars", version, 2, "$sport/stars.json", "$sport stars", featured = true)

    private val refs = listOf(ref("cricket"), ref("tennis"))

    /** Installs the star pack of [sport] at [version], as the updater does. */
    private suspend fun ContentRepository.install(
        sport: String,
        version: Int = 1,
    ) {
        val athletes = if (sport == "cricket") cricket else tennis
        val pack = Pack(packVersion = version, sport = sport, athletes = athletes, packId = "$sport-stars")
        check(installSportPack(ref(sport, version), json.encodeToString(Pack.serializer(), pack)))
    }

    private suspend fun content(installed: List<String> = listOf("cricket", "tennis")): ContentRepository {
        val index =
            ContentIndex(packs = listOf(PackRef("soccer", 1, soccer.size, "soccer/pack.json")), sportPacks = refs)
        val files =
            mapOf(
                "index.json" to json.encodeToString(ContentIndex.serializer(), index),
                "soccer/pack.json" to
                    json.encodeToString(Pack.serializer(), Pack(packVersion = 1, sport = "soccer", athletes = soccer)),
            )
        val content =
            ContentRepository(
                ContentSource { path -> checkNotNull(files[path]) },
                Path(File(context.cacheDir, "sport-filter-${System.nanoTime()}").path),
                json,
                dispatcher,
            )
        content.load()
        installed.forEach { content.install(it) }
        return content
    }

    private fun test(
        followed: Set<String> = Sports.ALL.toSet(),
        stored: String? = null,
        saved: MutableList<String?> = mutableListOf(),
        installed: List<String> = listOf("cricket", "tennis"),
        followedFlow: MutableStateFlow<Set<String>> = MutableStateFlow(followed),
        live: suspend (String) -> Athlete? = { null },
        block: suspend TestScope.(TableViewModel, ContentRepository) -> Unit,
    ) = runTest(dispatcher) {
        val content = content(installed)
        content.followed.value = followedFlow.value
        val store = ViewModelStore()
        val factory =
            viewModelFactory {
                initializer {
                    TableViewModel(
                        content,
                        user,
                        interests,
                        Dealer(JavaRandom(1)),
                        ready,
                        random = JavaRandom(2),
                        live = live,
                        followedSports = followedFlow,
                        sportFilter = kotlinx.coroutines.flow.flowOf(stored),
                        saveSportFilter = { saved += it },
                    )
                }
            }
        try {
            block(ViewModelProvider.create(store, factory)[TableViewModel::class], content)
        } finally {
            store.clear()
        }
    }

    private fun TestScope.dealt(vm: TableViewModel): TableUiState.Dealt {
        ready.value = true
        testScheduler.advanceUntilIdle()
        return vm.state.value as TableUiState.Dealt
    }

    @Test
    fun `one QID in three sports is three cards, and a pin holds only its own`() =
        test { vm, _ ->
            user.pin(cricket.first(), notify = false)
            val deal = dealt(vm)

            assertEquals(6, deal.cards.size)
            assertEquals(
                6,
                deal.cards
                    .map { it.athlete.key }
                    .toSet()
                    .size,
            )
            assertEquals(3, deal.cards.count { it.athlete.id == "Q7" })
            val pinned = deal.cards.filter { it.pinned }.map { it.athlete.key }
            assertEquals(listOf("cricket/Q7"), pinned)
        }

    @Test
    fun `chips list the sports in the deck, and a choice deals that sport only and is kept`() {
        val saved = mutableListOf<String?>()
        test(saved = saved) { vm, _ ->
            val all = dealt(vm)
            assertEquals(SportChips(listOf("soccer", "cricket", "tennis"), selected = null), all.sportChips)
            assertEquals(6, all.cards.size)

            vm.chooseSport("tennis")
            testScheduler.advanceUntilIdle()
            val tennisOnly = vm.state.value as TableUiState.Dealt
            assertEquals(setOf("tennis"), tennisOnly.cards.map { it.athlete.sport }.toSet())
            assertEquals(2, tennisOnly.cards.size)
            assertEquals("tennis", tennisOnly.sportChips?.selected)
            assertEquals(listOf<String?>("tennis"), saved)
        }
    }

    @Test
    fun `the stored sport is dealt at the first deal`() =
        test(stored = "cricket") { vm, _ ->
            val deal = dealt(vm)
            assertEquals(setOf("cricket"), deal.cards.map { it.athlete.sport }.toSet())
            assertEquals("cricket", deal.sportChips?.selected)
        }

    @Test
    fun `only followed sports are dealt and offered, and with one there are no chips`() =
        test(followed = setOf("soccer")) { vm, _ ->
            val deal = dealt(vm)
            assertEquals(setOf("soccer"), deal.cards.map { it.athlete.sport }.toSet())
            assertNull(deal.sportChips)
        }

    @Test
    fun `a stored sport that is not followed counts as All`() =
        test(followed = setOf("soccer", "tennis"), stored = "cricket") { vm, _ ->
            val deal = dealt(vm)
            assertEquals(SportChips(listOf("soccer", "tennis"), selected = null), deal.sportChips)
            assertEquals(4, deal.cards.size)
        }

    @Test
    fun `a pin of a switched-off sport is not dealt, and its pin is kept and deals again with the sport`() {
        val followed = MutableStateFlow(Sports.ALL.toSet())
        val asked = mutableListOf<String>()
        test(followedFlow = followed, live = {
            asked += it
            null
        }) { vm, content ->
            user.pin(tennis.last(), notify = true)
            assertEquals(listOf("tennis/Q3"), dealt(vm).cards.filter { it.pinned }.map { it.athlete.key })

            followed.set(content, setOf("soccer", "cricket"))
            testScheduler.advanceTimeBy(TableViewModel.DEAL_DEBOUNCE_MS + 1)
            testScheduler.advanceUntilIdle()

            assertEquals(emptyList<String>(), (vm.state.value as TableUiState.Dealt).cards.filter { it.pinned })
            // Not even fetched as a pin outside the deck.
            assertEquals(emptyList<String>(), asked)
            assertEquals(listOf(true), user.pins.first().map { it.notify })

            followed.set(content, Sports.ALL.toSet())
            testScheduler.advanceTimeBy(TableViewModel.DEAL_DEBOUNCE_MS + 1)
            testScheduler.advanceUntilIdle()
            assertEquals(
                listOf("tennis/Q3"),
                (vm.state.value as TableUiState.Dealt).cards.filter { it.pinned }.map { it.athlete.key },
            )
        }
    }

    /** The followed choice changes the way Settings does: the flow and the repository's copy together. */
    private fun MutableStateFlow<Set<String>>.set(
        content: ContentRepository,
        sports: Set<String>,
    ) {
        content.followed.value = sports
        value = sports
    }

    @Test
    fun `a sport switched off while its chip is chosen falls back to All and loses its cards and chip`() {
        val followed = MutableStateFlow(Sports.ALL.toSet())
        test(stored = "tennis", followedFlow = followed) { vm, content ->
            assertEquals("tennis", dealt(vm).sportChips?.selected)

            followed.set(content, setOf("soccer", "cricket"))
            testScheduler.advanceTimeBy(TableViewModel.DEAL_DEBOUNCE_MS + 1)
            testScheduler.advanceUntilIdle()

            val deal = vm.state.value as TableUiState.Dealt
            assertEquals(2, deal.number)
            assertEquals(SportChips(listOf("soccer", "cricket"), selected = null), deal.sportChips)
            assertEquals(setOf("soccer", "cricket"), deal.cards.map { it.athlete.sport }.toSet())
        }
    }

    @Test
    fun `first start, then the picker, then star packs one by one deal once with the new sports`() {
        val followed = MutableStateFlow(setOf(Sports.SOCCER))
        test(installed = emptyList(), followedFlow = followed) { vm, content ->
            val first = dealt(vm)
            assertEquals(1, first.number)
            assertEquals(setOf("soccer"), first.cards.map { it.athlete.sport }.toSet())

            followed.set(content, Sports.ALL.toSet())
            testScheduler.advanceTimeBy(300)
            content.install("cricket")
            testScheduler.advanceTimeBy(300)
            content.install("tennis")
            testScheduler.advanceTimeBy(TableViewModel.DEAL_DEBOUNCE_MS - 1)
            assertEquals(1, (vm.state.value as TableUiState.Dealt).number)

            testScheduler.advanceTimeBy(2)
            testScheduler.advanceUntilIdle()
            val second = vm.state.value as TableUiState.Dealt
            assertEquals(2, second.number)
            assertEquals(setOf("soccer", "cricket", "tennis"), second.cards.map { it.athlete.sport }.toSet())

            testScheduler.advanceTimeBy(10 * TableViewModel.DEAL_DEBOUNCE_MS)
            assertEquals(2, (vm.state.value as TableUiState.Dealt).number)
        }
    }

    @Test
    fun `a newer version of an installed pack does not deal again`() =
        test { vm, content ->
            assertEquals(1, dealt(vm).number)

            content.install("cricket", version = 2)
            testScheduler.advanceTimeBy(5 * TableViewModel.DEAL_DEBOUNCE_MS)
            testScheduler.advanceUntilIdle()

            assertEquals(1, (vm.state.value as TableUiState.Dealt).number)
        }

    @Test
    fun `no deal by itself while a card is lifted, the next deal picks the change up`() {
        val followed = MutableStateFlow(Sports.ALL.toSet())
        test(followedFlow = followed) { vm, content ->
            dealt(vm)
            vm.lifted = true

            followed.set(content, setOf("soccer"))
            testScheduler.advanceTimeBy(5 * TableViewModel.DEAL_DEBOUNCE_MS)
            testScheduler.advanceUntilIdle()
            assertEquals(1, (vm.state.value as TableUiState.Dealt).number)

            vm.lifted = false
            vm.dealAgain()
            testScheduler.advanceUntilIdle()
            val deal = vm.state.value as TableUiState.Dealt
            assertEquals(2, deal.number)
            assertEquals(setOf("soccer"), deal.cards.map { it.athlete.sport }.toSet())
        }
    }

    @Test
    fun `the table shows two cards of one QID, and a chip chooses its sport`() {
        val cards =
            listOf(cricket.first(), tennis.first(), soccer.first()).map {
                TableCardUi(it, wildcard = false, pinned = false, badge = null, slot = null)
            }
        val state =
            TableUiState.Dealt(
                number = 1,
                seed = 5L,
                cards = cards,
                notice = null,
                sportChips = SportChips(listOf("cricket", "soccer", "tennis"), selected = "tennis"),
            )
        val chosen = mutableListOf<String?>()
        val clicked = mutableListOf<String>()
        composeTestRule.setContent {
            FanDeckTheme(darkTheme = true) {
                TableContent(
                    state = state,
                    onSearch = {},
                    onDealAgain = {},
                    onCardClick = { clicked += it },
                    onDismissNotice = {},
                    reduceMotion = true,
                    onSportChoose = { chosen += it },
                )
            }
        }
        composeTestRule.onNodeWithTag("sport-chip-tennis").assertIsSelected()
        composeTestRule.onNodeWithTag("sport-chip-cricket").performClick()
        composeTestRule.onNodeWithTag("sport-chip-all").performClick()
        assertEquals(listOf<String?>("cricket", null), chosen)
        composeTestRule.onNodeWithText("Cricket").assertExists()
        assertTrue(clicked.isEmpty())
    }

    @Test
    fun `no chips are drawn without a choice of sports`() {
        val state = TableUiState.Dealt(number = 1, seed = 5L, cards = emptyList(), notice = null)
        composeTestRule.setContent {
            FanDeckTheme(darkTheme = true) {
                TableContent(state = state, onSearch = {}, onDealAgain = {}, onCardClick = {}, onDismissNotice = {})
            }
        }
        composeTestRule.onNodeWithTag("sport-chip-all").assertDoesNotExist()
    }
}
