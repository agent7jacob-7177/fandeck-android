package com.code7.fandeck.ui.table

import android.content.Context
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
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.InterestKind
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.Signal
import com.code7.fandeck.data.user.TableSpot
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.JavaRandom
import com.code7.fandeck.domain.table.Dealer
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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TableViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val json = Json { ignoreUnknownKeys = true }
    private val context = ApplicationProvider.getApplicationContext<Context>()

    // Room's default executor is a real thread pool: its threads would resume viewModelScope on
    // Dispatchers.Main at any time, including while tearDown resets it. Keep it on the test scheduler.
    private val db =
        Room
            .inMemoryDatabaseBuilder(context, FanDeckDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryCoroutineContext(dispatcher)
            .build()
    private val user = UserRepository(db.userDao())
    private val interests = InterestRepository(db.interestDao(), io = dispatcher)
    private val ready = MutableStateFlow(false)

    private val reviewed = (1..14).map { athlete(it, reviewed = true) }
    private val unreviewed = (15..16).map { athlete(it, reviewed = false) }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun athlete(
        n: Int,
        reviewed: Boolean,
    ) = Athlete(
        id = "Q$n",
        name = "Athlete $n",
        sport = "soccer",
        reviewed = reviewed,
        positions = listOf(if (n % 2 == 0) "forward" else "goalkeeper"),
        countries = listOf("Country $n"),
    )

    private fun content(athletes: List<Athlete>): ContentRepository {
        val index = ContentIndex(packs = listOf(PackRef("soccer", 1, athletes.size, "soccer/pack.json")))
        val pack = Pack(packVersion = 1, sport = "soccer", athletes = athletes)
        val files =
            mapOf(
                "index.json" to json.encodeToString(ContentIndex.serializer(), index),
                "soccer/pack.json" to json.encodeToString(Pack.serializer(), pack),
            )
        return ContentRepository(
            ContentSource { path -> checkNotNull(files[path]) },
            Path(File(context.cacheDir, "table-test-${System.nanoTime()}").path),
            json,
            dispatcher,
        )
    }

    private fun test(
        athletes: List<Athlete> = reviewed + unreviewed,
        cardCount: Int = TableViewModel.PHONE_CARDS,
        live: suspend (String) -> Athlete? = { null },
        bannerHidden: MutableStateFlow<Boolean> = MutableStateFlow(false),
        block: suspend TestScope.(TableViewModel) -> Unit,
    ) = runTest(dispatcher) {
        val content = content(athletes)
        content.load()
        // A ViewModelStore, so that viewModelScope is cancelled before the test ends.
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
                        cardCount = cardCount,
                        random = JavaRandom(2),
                        live = live,
                        bannerHidden = bannerHidden,
                        saveBannerHidden = { bannerHidden.value = it },
                    )
                }
            }
        try {
            block(ViewModelProvider.create(store, factory)[TableViewModel::class])
        } finally {
            store.clear()
        }
    }

    /** Everything runs on the test scheduler, so once it is idle the condition holds or never will. */
    private fun TestScope.until(condition: () -> Boolean) {
        testScheduler.advanceUntilIdle()
        check(condition()) { "condition not reached" }
    }

    private fun TableViewModel.dealt() = state.value as TableUiState.Dealt

    private fun TestScope.dealtNumber(
        vm: TableViewModel,
        number: Int,
    ): TableUiState.Dealt {
        until { (vm.state.value as? TableUiState.Dealt)?.number == number }
        return vm.dealt()
    }

    @Test
    fun `waits for content, then deals ten reviewed cards at random`() =
        test { vm ->
            testScheduler.advanceUntilIdle()
            assertEquals(TableUiState.Loading, vm.state.value)

            ready.value = true
            val deal = dealtNumber(vm, 1)

            assertEquals(TableViewModel.PHONE_CARDS, deal.cards.size)
            assertEquals(
                deal.cards.size,
                deal.cards
                    .map { it.athlete.id }
                    .toSet()
                    .size,
            )
            assertTrue(deal.cards.all { it.athlete.reviewed })
            // A random deal has nothing to be wild against: no card is tagged Wildcard.
            assertEquals(0, deal.cards.count { it.wildcard })
            assertTrue(deal.cards.none { it.pinned })
            assertEquals(TableNotice.RANDOM_DEAL, deal.notice)
        }

    @Test
    fun `a pin never moved whose slot is off the grid takes a free place, not a new card's`() =
        test { vm ->
            user.pin(reviewed[0], notify = false)
            user.setSlot(reviewed[0].id, 99)
            user.pin(reviewed[1], notify = false)
            user.setSpot(reviewed[1].id, TableSpot(0f, 1f))
            vm.tableWindow = TableWindow(411f, 800f)
            ready.value = true
            val deal = dealtNumber(vm, 1)

            val places = checkNotNull(deal.places)
            // Every card but the moved pin has a place of its own.
            assertEquals(deal.cards.size - 1, places.of.size)
            assertEquals(
                places.of.size,
                places.of.values
                    .toSet()
                    .size,
            )
        }

    @Test
    fun `reset clears the weights and the next deal is random`() =
        test { vm ->
            interests.record(reviewed[0], Signal.OPEN)
            ready.value = true
            val first = dealtNumber(vm, 1)
            assertTrue(first.personalised)
            assertEquals(TableViewModel.WILDCARDS, first.cards.count { it.wildcard })
            until { vm.dealt().interests.isNotEmpty() }

            vm.resetInterests()
            until { vm.dealt().interests.isEmpty() }
            assertTrue(interests.weights.first().isEmpty())

            vm.dealAgain()
            val next = dealtNumber(vm, 2)
            assertEquals(false, next.personalised)
            assertEquals(0, next.cards.count { it.wildcard })
            assertEquals(TableNotice.RANDOM_DEAL, next.notice)
        }

    @Test
    fun `while the catalogue has one sport, interests leave sport out`() =
        test { vm ->
            interests.record(reviewed[0], Signal.PIN)
            ready.value = true
            dealtNumber(vm, 1)
            until { vm.dealt().interests.isNotEmpty() }
            assertTrue(vm.dealt().interests.none { it.kind == InterestKind.SPORT })
        }

    @Test
    fun `with two sports in the catalogue, interests show the sport`() =
        test(athletes = reviewed + reviewed[1].copy(id = "Q99", sport = "cricket")) { vm ->
            interests.record(reviewed[0], Signal.PIN)
            ready.value = true
            dealtNumber(vm, 1)
            until { vm.dealt().interests.isNotEmpty() }
            assertTrue(vm.dealt().interests.any { it.kind == InterestKind.SPORT })
        }

    @Test
    fun `dealing again keeps the pins and deals them first`() =
        test { vm ->
            user.pin(reviewed[3], notify = false)
            user.pin(reviewed[9], notify = true)
            ready.value = true
            val first = dealtNumber(vm, 1)
            val pinned = setOf("Q4", "Q10")
            until { vm.dealt().cards.count { it.pinned } == 2 }
            assertEquals(
                listOf("Q10"),
                vm
                    .dealt()
                    .cards
                    .filter { it.alertsOn }
                    .map { it.athlete.id },
            )
            assertEquals(
                pinned,
                first.cards
                    .take(2)
                    .map { it.athlete.id }
                    .toSet(),
            )

            repeat(3) { round ->
                vm.dealAgain()
                val again = dealtNumber(vm, round + 2)
                until { vm.dealt().cards.count { it.pinned } == 2 }
                val cards = vm.dealt().cards
                assertEquals(pinned, cards.take(2).map { it.athlete.id }.toSet())
                assertTrue(cards.take(2).all { it.pinned && !it.wildcard })
                assertEquals(TableViewModel.PHONE_CARDS, again.cards.size)
            }
        }

    @Test
    fun `a pin made while cards are on the table shows without a new deal`() =
        test { vm ->
            ready.value = true
            val deal = dealtNumber(vm, 1)
            val target = deal.cards[5].athlete
            user.pin(target, notify = false)
            user.setBadge(target.id, "+2 goals")
            until { vm.dealt().cards[5].badge == "+2 goals" }
            assertEquals(1, vm.dealt().number)
            assertEquals(deal.seed, vm.dealt().seed)
            assertTrue(vm.dealt().cards[5].pinned)
        }

    @Test
    fun `a returning user gets the tip once, and no toast`() =
        test { vm ->
            interests.record(reviewed[0], Signal.OPEN)
            ready.value = true
            assertEquals(TableNotice.TIP, dealtNumber(vm, 1).notice)

            vm.dealAgain()
            assertNull(dealtNumber(vm, 2).notice)
        }

    @Test
    fun `dismissing the notice keeps the deal`() =
        test { vm ->
            ready.value = true
            val deal = dealtNumber(vm, 1)
            vm.dismissNotice()
            testScheduler.advanceUntilIdle()
            assertNull(vm.dealt().notice)
            assertEquals(deal.cards, vm.dealt().cards)
        }

    @Test
    fun `a pinned card's dropped spot is kept across deals and a restart, an unpinned one's is not (task 555)`() =
        test { vm ->
            user.pin(reviewed[0], notify = false)
            ready.value = true
            val deal = dealtNumber(vm, 1)
            val unpinned =
                deal.cards
                    .first { !it.pinned }
                    .athlete.id

            vm.keepSpot("Q1", TableSpot(0.25f, 0.6f))
            vm.keepSpot(unpinned, TableSpot(0.5f, 0.5f))
            until {
                vm
                    .dealt()
                    .cards
                    .first()
                    .spot != null
            }
            assertEquals(
                TableSpot(0.25f, 0.6f),
                vm
                    .dealt()
                    .cards
                    .first()
                    .spot,
            )
            assertNull(
                vm
                    .dealt()
                    .cards
                    .first { it.athlete.id == unpinned }
                    .spot,
            )

            vm.dealAgain()
            val next = dealtNumber(vm, 2)
            assertEquals(TableSpot(0.25f, 0.6f), next.cards.single { it.athlete.id == "Q1" }.spot)
            // A restart reads the pins from the database again.
            assertEquals(
                TableSpot(0.25f, 0.6f),
                user.pins
                    .first()
                    .single()
                    .spot,
            )
        }

    @Test
    fun `dealing again shows the rest of the deck before repeating a card (task 556)`() =
        test(athletes = (1..30).map { athlete(it, reviewed = true) }) { vm ->
            ready.value = true
            val shown = mutableListOf(dealtNumber(vm, 1).cards.map { it.athlete.id })
            (2..3).forEach { number ->
                vm.dealAgain()
                shown += dealtNumber(vm, number).cards.map { it.athlete.id }
            }
            assertEquals(30, shown.flatten().toSet().size)
            // The round starts again, without the cards of the deal before.
            vm.dealAgain()
            val fourth = dealtNumber(vm, 4).cards.map { it.athlete.id }
            assertTrue(fourth.none { it in shown.last() })
        }

    @Test
    fun `keepSlot saves a pinned card's position`() =
        test { vm ->
            user.pin(reviewed[0], notify = false)
            ready.value = true
            dealtNumber(vm, 1)
            vm.keepSlot("Q1", 4)
            until {
                vm
                    .dealt()
                    .cards
                    .first()
                    .slot == 4
            }
            assertEquals(
                4,
                user.pins
                    .first()
                    .single()
                    .slot,
            )
        }

    @Test
    fun `no reviewed athletes means an empty table`() =
        test(athletes = unreviewed) { vm ->
            ready.value = true
            until { vm.state.value == TableUiState.Empty }
            vm.dealAgain()
            until { vm.state.value == TableUiState.Empty }
        }

    @Test
    fun `tablets deal sixteen`() {
        assertEquals(TableViewModel.PHONE_CARDS, TableViewModel.cardCount(411))
        assertEquals(TableViewModel.TABLET_CARDS, TableViewModel.cardCount(600))
    }

    @Test
    fun `the card count the screen sets is used from the next deal (task 554)`() =
        test(athletes = (1..30).map { athlete(it, reviewed = true) }) { vm ->
            ready.value = true
            assertEquals(10, dealtNumber(vm, 1).cards.size)

            vm.cardCount = 20
            assertEquals(10, vm.dealt().cards.size)
            vm.dealAgain()
            val bigger = dealtNumber(vm, 2)
            assertEquals(20, bigger.cards.size)
            assertEquals(20 - TableViewModel.WILDCARDS, bigger.forYou)

            vm.cardCount = 0 // ignored
            vm.dealAgain()
            assertEquals(20, dealtNumber(vm, 3).cards.size)
        }

    @Test
    fun `a card put down from the overlay goes into a free slot and the deal stays`() =
        test { vm ->
            ready.value = true
            val deal = dealtNumber(vm, 1)
            val outsider = unreviewed[0]

            vm.putDown(outsider)
            until { vm.dealt().cards.size == 11 }
            val after = vm.dealt()
            assertEquals(deal.cards, after.cards.take(10))
            assertEquals(10, after.dealtCount)
            assertEquals(outsider, after.cards.last().athlete)
            assertEquals(1, after.cards.last().landings)
            assertEquals(deal.number, after.number)
        }

    @Test
    fun `a card that was on the table lands back in its place`() =
        test { vm ->
            ready.value = true
            val deal = dealtNumber(vm, 1)
            val target = deal.cards[4].athlete

            vm.putDown(target)
            until { vm.dealt().cards[4].landings == 1 }
            vm.putDown(target)
            until { vm.dealt().cards[4].landings == 2 }
            assertEquals(deal.cards.map { it.athlete }, vm.dealt().cards.map { it.athlete })
        }

    @Test
    fun `on a full table the card takes the place of the last card neither pinned nor put down`() =
        test(cardCount = 12) { vm ->
            ready.value = true
            val deal = dealtNumber(vm, 1)
            assertEquals(12, deal.cards.size) // 4 full rows of 3
            user.pin(deal.cards[11].athlete, notify = false)

            vm.putDown(unreviewed[0])
            until { vm.dealt().cards.any { it.athlete == unreviewed[0] } }
            var cards = vm.dealt().cards
            assertEquals(12, cards.size)
            assertEquals(unreviewed[0], cards[10].athlete)
            assertEquals(deal.cards[11].athlete, cards[11].athlete)

            vm.putDown(unreviewed[1])
            until { vm.dealt().cards.any { it.athlete == unreviewed[1] } }
            cards = vm.dealt().cards
            assertEquals(unreviewed[0], cards[10].athlete)
            assertEquals(unreviewed[1], cards[9].athlete)

            vm.dealAgain()
            assertTrue(dealtNumber(vm, 2).cards.none { it.landings > 0 })
        }

    @Test
    fun `nothing is put down before the first deal`() =
        test { vm ->
            vm.putDown(reviewed[0])
            testScheduler.advanceUntilIdle()
            assertEquals(TableUiState.Loading, vm.state.value)
        }

    @Test
    fun `a pinned athlete outside the pack is fetched and lies on the table`() =
        test(live = { id -> unreviewed.firstOrNull { it.id == id } }) { vm ->
            user.pin(unreviewed[1], notify = false)
            user.pin(Athlete(id = "Q404", name = "Gone", sport = "soccer", reviewed = false), notify = false)
            ready.value = true
            val deal = dealtNumber(vm, 1)
            until { vm.dealt().cards.count { it.pinned } == 1 }

            assertEquals(TableViewModel.PHONE_CARDS, deal.cards.size)
            assertEquals(unreviewed[1], deal.cards.first().athlete)
            assertTrue(
                vm
                    .dealt()
                    .cards
                    .first()
                    .pinned,
            )
            assertEquals(1, deal.cards.count { !it.athlete.reviewed })
        }

    @Test
    fun `columns follow the screen width`() {
        assertEquals(4, TableViewModel.columns(411))
        assertEquals(4, TableViewModel.columns(360))
        assertEquals(3, TableViewModel.columns(320))
        assertEquals(4, TableViewModel.columns(600))
    }

    @Test
    fun `the Dealt for you banner hides, stays hidden for new deals, and comes back`() {
        val hidden = MutableStateFlow(false)
        test(bannerHidden = hidden) { vm ->
            interests.record(reviewed[1], Signal.PIN)
            ready.value = true
            val deal = dealtNumber(vm, 1)
            assertTrue(deal.banner)
            vm.setBannerHidden(true)
            until { vm.dealt().bannerHidden }
            assertTrue(hidden.value)
            assertTrue(!vm.dealt().banner)
            vm.dealAgain()
            assertTrue(dealtNumber(vm, 2).bannerHidden)
            vm.setBannerHidden(false)
            until { vm.dealt().banner }
        }
    }
}
