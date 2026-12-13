package com.code7.fandeck.ui.table

import android.content.Context
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.content.ContentSource
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.settings.DeckChoice
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.JavaRandom
import com.code7.fandeck.domain.table.Dealer
import com.code7.fandeck.domain.table.InMemorySeenCards
import com.code7.fandeck.domain.table.SeenCards
import com.code7.fandeck.ui.until
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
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

/** The table's deck choice over the fixture packs: featured (3 reviewed) and World Cup 2026 (5, task 534). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TableDeckViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val json = Json { ignoreUnknownKeys = true }
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db =
        Room
            .inMemoryDatabaseBuilder(context, FanDeckDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryCoroutineContext(dispatcher)
            .build()
    private lateinit var content: ContentRepository
    private val user = UserRepository(db.userDao())
    private val interests = InterestRepository(db.interestDao(), io = dispatcher)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        db.close()
    }

    private fun fixture(path: String) = checkNotNull(javaClass.getResource("/fixtures/$path")).readText()

    private fun test(
        installWc: Boolean = true,
        stored: DeckChoice = DeckChoice(),
        seen: SeenCards = InMemorySeenCards(),
        block: suspend TestScope.(TableViewModel, MutableStateFlow<DeckChoice>) -> Unit,
    ) = runTest(dispatcher) {
        val store = ViewModelStore()
        val files =
            mapOf(
                "index.json" to fixture("wc2026/index.json"),
                "soccer/pack.json" to fixture("soccer/pack.json"),
            )
        content =
            ContentRepository(
                ContentSource { path -> checkNotNull(files[path]) },
                Path(File(context.cacheDir, "deck-test-${System.nanoTime()}").path),
                json,
                dispatcher,
            )
        content.load()
        if (installWc) {
            val ref = json.decodeFromString<ContentIndex>(files.getValue("index.json")).extraPacks.single()
            assertTrue(content.installExtraPack(ref, fixture("soccer/wc2026.json")))
        }
        val saved = MutableStateFlow(stored)
        val vm =
            TableViewModel(
                content,
                user,
                interests,
                Dealer(JavaRandom(1)),
                MutableStateFlow(true),
                random = JavaRandom(2),
                deck = saved,
                saveDeck = { saved.value = it },
                seen = seen,
            )
        // The deck options are shared while subscribed, as the screen does.
        store.put("table", vm)
        val watch = backgroundScope.launch { vm.decks.collect {} }
        block(vm, saved)
        dispatcher.scheduler.advanceUntilIdle()
        watch.cancel()
        store.clear()
    }

    private fun TestScope.deal(
        vm: TableViewModel,
        number: Int,
    ): TableUiState.Dealt {
        until { (vm.state.value as? TableUiState.Dealt)?.number == number }
        return vm.state.value as TableUiState.Dealt
    }

    private val TableUiState.Dealt.ids get() = cards.map { it.athlete.id }.toSet()

    @Test
    fun `the featured deck stays the default and deals reviewed cards only`() =
        test { vm, _ ->
            val deal = deal(vm, 1)
            assertEquals(setOf("Q615", "Q260725", "Q561004"), deal.ids)
            assertTrue(deal.cards.all { it.athlete.reviewed })
            assertNull(deal.deck)
        }

    @Test
    fun `no deck choice is offered until an extra pack is installed`() =
        test(installWc = false) { vm, _ ->
            deal(vm, 1)
            assertNull(vm.decks.value)
        }

    @Test
    fun `the deck choice offers World Cup 2026 and its teams`() =
        test { vm, _ ->
            deal(vm, 1)
            until { vm.decks.value != null }
            val pack =
                vm.decks.value!!
                    .packs
                    .single()
            assertEquals("World Cup 2026", pack.title)
            assertEquals(listOf("Argentina", "England", "France", "United States"), pack.teams)
            assertEquals(DeckChoice(), vm.decks.value!!.current)
        }

    @Test
    fun `choosing World Cup 2026 deals its cards, unreviewed included, and keeps the choice`() =
        test { vm, saved ->
            deal(vm, 1)
            vm.chooseDeck(DeckChoice("soccer-wc2026"))
            val deal = deal(vm, 2)
            assertEquals(setOf("Q615", "Q21484126", "Q21621995", "Q22279773", "Q969725"), deal.ids)
            assertTrue(deal.cards.any { !it.athlete.reviewed })
            // Messi is in both packs: the featured, reviewed card is dealt.
            assertTrue(
                deal.cards
                    .single { it.athlete.id == "Q615" }
                    .athlete.reviewed,
            )
            assertEquals(DeckLabel("World Cup 2026", null), deal.deck)
            assertEquals(DeckChoice("soccer-wc2026"), saved.value)
        }

    @Test
    fun `every team deals only its own players`() =
        test { vm, _ ->
            deal(vm, 1)
            val expected =
                mapOf(
                    "Argentina" to setOf("Q615", "Q21484126"),
                    "England" to setOf("Q969725"),
                    "France" to setOf("Q21621995"),
                    "United States" to setOf("Q22279773"),
                )
            expected.entries.forEachIndexed { i, (team, ids) ->
                vm.chooseDeck(DeckChoice("soccer-wc2026", team))
                val deal = deal(vm, i + 2)
                assertEquals(team, ids, deal.ids)
                assertEquals(DeckLabel("World Cup 2026", team), deal.deck)
            }
        }

    @Test
    fun `a stored team deck is dealt at start, and choosing Featured goes back`() =
        test(stored = DeckChoice("soccer-wc2026", "France")) { vm, saved ->
            assertEquals(setOf("Q21621995"), deal(vm, 1).ids)
            vm.chooseDeck(DeckChoice())
            val back = deal(vm, 2)
            assertEquals(setOf("Q615", "Q260725", "Q561004"), back.ids)
            assertNull(back.deck)
            assertEquals(DeckChoice(), saved.value)
        }

    @Test
    fun `a stored deck whose pack is gone deals the featured deck`() =
        test(installWc = false, stored = DeckChoice("soccer-wc2026", "France")) { vm, _ ->
            val deal = deal(vm, 1)
            assertNotNull(deal)
            assertEquals(setOf("Q615", "Q260725", "Q561004"), deal.ids)
            assertNull(deal.deck)
        }

    @Test
    fun `each deck keeps its own seen cards (task 556)`() {
        val seen = InMemorySeenCards()
        test(seen = seen) { vm, _ ->
            deal(vm, 1)
            vm.chooseDeck(DeckChoice("soccer-wc2026", "Argentina"))
            deal(vm, 2)
            // Each fixture deck is smaller than a deal, so every deal shows it all and a round holds that deal.
            assertEquals(setOf("Q615", "Q260725", "Q561004"), seen.get(DeckChoice()))
            assertEquals(setOf("Q615", "Q21484126"), seen.get(DeckChoice("soccer-wc2026", "Argentina")))
            assertEquals(emptySet<String>(), seen.get(DeckChoice("soccer-wc2026")))
        }
    }

    @Test
    fun `the Champions League deck deals the clubs' players from the league packs, once each (task 819)`() =
        test(installWc = false) { vm, saved ->
            deal(vm, 1)
            val index = fixture("leagues/index.json")
            for (ref in json.decodeFromString<ContentIndex>(index).extraPacks) {
                assertTrue(content.installExtraPack(ref, fixture(ref.path)))
            }
            assertTrue(content.installIndex(index))
            until {
                val options = vm.decks.value
                options != null && options.packs.any { it.packId == "soccer-ucl" }
            }

            vm.chooseDeck(DeckChoice("soccer-ucl"))
            val deal = deal(vm, 2)
            assertEquals(4, deal.cards.size)
            assertEquals(setOf("Q615", "Q22279773", "Q21621995", "Q900003"), deal.ids)
            assertEquals(DeckLabel("Champions League", null), deal.deck)
            assertEquals(DeckChoice("soccer-ucl"), saved.value)
        }
}
