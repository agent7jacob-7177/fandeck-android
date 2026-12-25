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
import com.code7.fandeck.data.settings.DeckChoice
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.Signal
import com.code7.fandeck.data.user.TableSpot
import com.code7.fandeck.data.user.UserDao
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.JavaRandom
import com.code7.fandeck.domain.table.Dealer
import com.code7.fandeck.domain.table.InMemorySeenCards
import com.code7.fandeck.domain.table.key
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.io.files.Path
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Task 2518: the deals made while pinned cards lie moved. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TableMovedPinsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val json = Json { ignoreUnknownKeys = true }
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db =
        Room
            .inMemoryDatabaseBuilder(context, FanDeckDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryCoroutineContext(dispatcher)
            .build()

    /** A disk that takes a while to write a dropped card's spot. */
    private var spotDelay = 0L
    private val dao =
        object : UserDao by db.userDao() {
            override suspend fun setSpot(
                id: String,
                x: Float?,
                y: Float?,
            ) {
                delay(spotDelay)
                db.userDao().setSpot(id, x, y)
            }
        }
    private val user = UserRepository(dao)
    private val interests = InterestRepository(db.interestDao(), io = dispatcher)
    private val seen = InMemorySeenCards()
    private val pool = (1..80).map { MovedPinsSamples.athlete(it) }
    private val phone = TableWindow(411f, 891f)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun content(): ContentRepository {
        val index = ContentIndex(packs = listOf(PackRef("soccer", 1, pool.size, "soccer/pack.json")))
        val files =
            mapOf(
                "index.json" to json.encodeToString(ContentIndex.serializer(), index),
                "soccer/pack.json" to
                    json.encodeToString(Pack.serializer(), Pack(packVersion = 1, sport = "soccer", athletes = pool)),
            )
        return ContentRepository(
            ContentSource { path -> checkNotNull(files[path]) },
            Path(File(context.cacheDir, "moved-test-${System.nanoTime()}").path),
            json,
            dispatcher,
        )
    }

    /** Pins the pool's first cards, one for each of [spots]; a null spot is a pin never moved. */
    private suspend fun pin(
        spots: List<TableSpot?>,
        athletes: List<Athlete> = pool,
    ) {
        spots.forEachIndexed { i, spot ->
            user.pin(athletes[i], notify = false)
            if (spot != null) user.setSpot(athletes[i].id, spot)
        }
    }

    /** What the table saved for the next start. */
    private var stored: String? = null

    private fun test(
        limit: Int = 16,
        window: TableWindow = phone,
        live: suspend (String) -> Athlete? = { null },
        before: suspend () -> Unit = {},
        block: suspend TestScope.(TableViewModel) -> Unit,
    ) = runTest(dispatcher) {
        val content = content()
        content.load()
        before()
        val store = ViewModelStore()
        val factory =
            viewModelFactory {
                initializer {
                    TableViewModel(
                        content,
                        user,
                        interests,
                        Dealer(JavaRandom(1)),
                        MutableStateFlow(true),
                        cardCount = limit,
                        random = JavaRandom(2),
                        live = live,
                        seen = seen,
                        tableWindow = window,
                        measuredTable = flowOf(stored),
                        saveMeasuredTable = { stored = it },
                    )
                }
            }
        try {
            block(ViewModelProvider.create(store, factory)[TableViewModel::class])
        } finally {
            store.clear()
        }
    }

    private fun TestScope.dealt(
        vm: TableViewModel,
        number: Int = 1,
    ): TableUiState.Dealt {
        testScheduler.advanceUntilIdle()
        return (vm.state.value as TableUiState.Dealt).also { assertEquals(number, it.number) }
    }

    private fun TableUiState.Dealt.new() = cards.filter { !it.pinned }

    @Test
    fun `new cards fill the places moved pins leave, two of them wildcards, all counted as seen`() =
        test(before = {
            pin(MovedPinsSamples.pile(6))
            interests.record(pool[70], Signal.OPEN)
        }) { vm ->
            val deal = dealt(vm)

            assertEquals(16, deal.places)
            assertEquals(6, deal.cards.count { it.pinned && it.offGrid != null })
            assertEquals(15, deal.new().size)
            val places = deal.new().mapNotNullTo(mutableSetOf()) { it.place }
            assertEquals(15, places.size)
            assertEquals(2, deal.new().count { it.wildcard })
            val dealtKeys = deal.new().mapTo(mutableSetOf()) { it.athlete.key }
            assertEquals(dealtKeys, seen.get(DeckChoice()))
        }

    @Test
    fun `pins never moved leave the deal as it was`() =
        test(before = { pin(List(6) { null }) }) { vm ->
            val deal = dealt(vm)

            assertNull(deal.places)
            assertEquals(16, deal.cards.size)
            assertTrue(deal.cards.all { it.place == null && it.offGrid == null })
        }

    @Test
    fun `a pin never moved keeps its slot beside moved ones`() =
        test(before = {
            pin(MovedPinsSamples.pile(6) + listOf(null))
            user.setSlot(pool[6].id, 1)
        }) { vm ->
            val kept = dealt(vm).cards.single { it.athlete.key == pool[6].key }

            assertEquals(1, kept.slot)
            assertNull(kept.place)
            assertNull(kept.offGrid)
        }

    @Test
    fun `a card dropped just before dealing again is seen by that deal`() =
        test(before = { pin(listOf(null)) }) { vm ->
            assertNull(dealt(vm).places)
            spotDelay = 1_000L

            vm.keepSpot(pool[0].key, TableSpot(0.1f, 0.9f))
            vm.dealAgain()

            val next = dealt(vm, 2)
            assertEquals(16, next.places)
            assertNotNull(next.cards.single { it.pinned }.offGrid)
        }

    @Test
    fun `more moved pins than the limit all stay, and new cards still come`() =
        test(limit = 10, window = phone.copy(fontScale = 1.15f), before = { pin(MovedPinsSamples.fan(12)) }) { vm ->
            val deal = dealt(vm)

            assertEquals(12, deal.cards.count { it.pinned })
            assertEquals(9, deal.new().size)
        }

    @Test
    fun `moved pins from outside the pack all stay past the limit`() {
        val outside = (101..112).map { MovedPinsSamples.athlete(it) }
        test(
            limit = 10,
            live = { key -> outside.firstOrNull { it.key == key } },
            before = { pin(MovedPinsSamples.fan(12), outside) },
        ) { vm ->
            assertEquals(12, dealt(vm).cards.count { it.pinned })
        }
    }

    @Test
    fun `pins off the grid do not make the table look full`() =
        test(before = { pin(MovedPinsSamples.pile(6)) }) { vm ->
            val before = dealt(vm).cards.size

            vm.putDown(pool[60])

            assertEquals(before + 1, dealt(vm).cards.size)
        }

    @Test
    fun `on a full grid a card put down takes a dealt card's place, never a moved card's`() =
        test(before = { pin(MovedPinsSamples.pile(6)) }) { vm ->
            val first = dealt(vm)
            // One place is left, the next card put down fills it.
            vm.putDown(pool[60])
            // A moved card is unpinned: it takes no place, so it is not the card to replace.
            val unpinned = first.cards.first { it.offGrid != null }
            user.unpin(unpinned.athlete.id)
            // Every dealt card but the first has been up and put back, which leaves it alone.
            val new = first.new()
            new.drop(1).forEach { vm.putDown(it.athlete) }

            vm.putDown(pool[61])

            val after = dealt(vm)
            assertEquals(first.cards.size + 1, after.cards.size)
            assertTrue(after.cards.any { it.athlete.key == unpinned.athlete.key })
            val landed = after.cards.single { it.athlete.key == pool[61].key }
            assertEquals(new[0].place, landed.place)
            assertTrue(after.cards.none { it.athlete.key == new[0].athlete.key })
        }

    @Test
    fun `a moved pin put down lands at its spot and replaces nothing`() =
        test(before = { pin(MovedPinsSamples.pile(6)) }) { vm ->
            val first = dealt(vm)
            vm.putDown(pool[60])
            val spot = TableSpot(0.5f, 0.5f)
            user.pin(pool[61], notify = false)
            user.setSpot(pool[61].id, spot)

            vm.putDown(pool[61])

            val after = dealt(vm)
            assertEquals(first.cards.size + 2, after.cards.size)
            assertEquals(spot, after.cards.single { it.athlete.key == pool[61].key }.offGrid)
        }

    @Test
    fun `a moved card that is unpinned keeps lying off the grid`() =
        test(before = { pin(MovedPinsSamples.pile(6)) }) { vm ->
            val card = dealt(vm).cards.first { it.offGrid != null }
            user.unpin(card.athlete.id)

            val after = dealt(vm).cards.single { it.athlete.key == card.athlete.key }
            assertTrue(!after.pinned)
            assertEquals(card.offGrid, after.offGrid)
        }

    @Test
    fun `a new window size redeals nothing, and the next deal uses it`() =
        test(before = { pin(MovedPinsSamples.pile(6)) }) { vm ->
            val first = dealt(vm)

            vm.tableWindow = TableWindow(891f, 411f)
            vm.cardCount = 10
            val same = dealt(vm)

            assertEquals(first.cards, same.cards)
            assertEquals(16, same.places)
            vm.dealAgain()
            assertEquals(10, dealt(vm, 2).places)
        }

    @Test
    fun `before the table is measured, moved pins are dealt round on the last start's table`() {
        stored = MeasuredTable(411f, 700f, 1f, noteBottom = 140f, limit = 12).encode()
        test(before = { pin(MovedPinsSamples.pile(6)) }) { vm ->
            assertEquals(12, dealt(vm).places)
        }
    }

    @Test
    fun `a table of another window is not dealt on`() {
        stored = MeasuredTable(891f, 320f, 1f, noteBottom = 140f, limit = 12).encode()
        test(before = { pin(MovedPinsSamples.pile(6)) }) { vm ->
            assertEquals(16, dealt(vm).places)
        }
    }

    @Test
    fun `without a moved pin the last start's table changes nothing`() {
        stored = MeasuredTable(411f, 700f, 1f, noteBottom = 140f, limit = 12).encode()
        test(before = { pin(listOf(null)) }) { vm ->
            assertEquals(16, dealt(vm).cards.size)
        }
    }

    @Test
    fun `a measured table is saved, with the room its note took`() =
        test { vm ->
            dealt(vm)
            vm.tableWindow = TableWindow(411f, 700f, bottom = 140f)
            vm.tableWindow = TableWindow(411f, 700f)
            testScheduler.advanceUntilIdle()

            assertEquals(MeasuredTable(411f, 700f, 1f, 140f, 16), MeasuredTable.decode(stored))
        }

    @Test
    fun `a card put down does not take a place given up to keep a pin in sight`() =
        test(limit = 20, before = { pin(MovedPinsSamples.scattered()) }) { vm ->
            // Each deal has its own tilts and jitter; take the first that gives a place up.
            var first = dealt(vm)
            while (first.givenUp.isEmpty() && first.number < 20) {
                vm.dealAgain()
                first = dealt(vm, first.number + 1)
            }
            assertTrue(first.givenUp.isNotEmpty())
            // As many cards as there are places left fill the grid; one more replaces a dealt card.
            val room = 20 - first.givenUp.size - first.cards.count { it.offGrid == null }
            (0 until room).forEach { vm.putDown(pool[60 + it]) }

            vm.putDown(pool[75])

            assertEquals(first.cards.size + room, dealt(vm, first.number).cards.size)
        }

    @Test
    fun `with every dealt card put back, a moved card unpinned is still not replaced`() =
        test(before = { pin(MovedPinsSamples.pile(6)) }) { vm ->
            val first = dealt(vm)
            vm.putDown(pool[60])
            val unpinned = first.cards.first { it.offGrid != null }
            user.unpin(unpinned.athlete.id)
            first.new().forEach { vm.putDown(it.athlete) }

            vm.putDown(pool[61])

            val after = dealt(vm)
            assertEquals(first.cards.size + 2, after.cards.size)
            assertTrue(after.cards.any { it.athlete.key == unpinned.athlete.key })
        }
}
