package com.code7.fandeck.ui.table

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.content.ContentSource
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.Pack
import com.code7.fandeck.data.model.PackRef
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.Signal
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.table.Dealer
import com.code7.fandeck.ui.until
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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
import java.util.Random

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TableViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val json = Json { ignoreUnknownKeys = true }
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db =
        Room.inMemoryDatabaseBuilder(context, FanDeckDatabase::class.java).allowMainThreadQueries().build()
    private val user = UserRepository(db.userDao())
    private val interests = InterestRepository(db.interestDao(), io = dispatcher)
    private val ready = MutableStateFlow(false)

    private val reviewed = (1..14).map { athlete(it, reviewed = true) }
    private val unreviewed = (15..16).map { athlete(it, reviewed = false) }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        db.close()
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
            File(context.cacheDir, "table-test-${System.nanoTime()}"),
            json,
            dispatcher,
        )
    }

    private fun test(
        athletes: List<Athlete> = reviewed + unreviewed,
        block: suspend TestScope.(TableViewModel) -> Unit,
    ) = runTest(dispatcher) {
        val content = content(athletes)
        content.load()
        block(TableViewModel(content, user, interests, Dealer(Random(1)), ready, random = Random(2)))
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
            assertEquals(TableViewModel.WILDCARDS, deal.cards.count { it.wildcard })
            assertTrue(deal.cards.none { it.pinned })
            assertEquals(TableNotice.RANDOM_DEAL, deal.notice)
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
}
