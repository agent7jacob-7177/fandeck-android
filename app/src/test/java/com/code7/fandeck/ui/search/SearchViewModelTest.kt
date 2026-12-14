package com.code7.fandeck.ui.search

import com.code7.fandeck.ui.RepositoryHarness
import com.code7.fandeck.ui.until
import com.code7.fandeck.ui.withClearedViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Uses a real [com.code7.fandeck.data.athlete.AthleteRepository] over MockEngine and the recorded fixtures. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SearchViewModelTest {
    private val harness = RepositoryHarness()

    @Before
    fun setUp() = Dispatchers.setMain(harness.dispatcher)

    @After
    fun tearDown() {
        harness.close()
        Dispatchers.resetMain()
    }

    private fun test(block: suspend kotlinx.coroutines.test.TestScope.(SearchViewModel) -> Unit) =
        runTest(harness.dispatcher) {
            harness.content.load()
            withClearedViewModel({ SearchViewModel(harness.repository, harness.readyFlow, harness.content) }) {
                block(it)
            }
        }

    @Test
    fun `no request before 400 ms and a search after`() =
        test { vm ->
            // Hold the answer, so the search is seen in flight: the mock engine runs on the test scheduler.
            val gate = CompletableDeferred<Unit>()
            harness.searchHook = { gate.await() }
            vm.onTermChange("Messi")
            assertEquals("Messi", vm.state.value.term)
            advanceTimeBy(399)
            runCurrent()
            assertEquals(0, harness.requests.get())
            assertEquals(SearchUiState.Status.Idle, vm.state.value.status)
            advanceTimeBy(1)
            runCurrent()
            assertEquals(SearchUiState.Status.Loading, vm.state.value.status)
            gate.complete(Unit)
            until { vm.state.value.status is SearchUiState.Status.Results }
            assertTrue(harness.requests.get() > 0)
        }

    @Test
    fun `blank term is idle without a request`() =
        test { vm ->
            vm.onTermChange("   ")
            advanceTimeBy(1000)
            runCurrent()
            assertEquals(SearchUiState.Status.Idle, vm.state.value.status)
            assertEquals(0, harness.requests.get())
        }

    @Test
    fun `clearing the term cancels a pending search`() =
        test { vm ->
            vm.onTermChange("Messi")
            advanceTimeBy(200)
            vm.onTermChange("")
            advanceTimeBy(1000)
            runCurrent()
            assertEquals(SearchUiState.Status.Idle, vm.state.value.status)
            assertEquals(0, harness.requests.get())
        }

    @Test
    fun `results list featured matches first`() =
        test { vm ->
            vm.onTermChange("Messi")
            advanceTimeBy(400)
            until { vm.state.value.status is SearchUiState.Status.Results }
            val hits = (vm.state.value.status as SearchUiState.Status.Results).hits
            assertEquals("Q615", hits.first().id)
            assertEquals("Lionel Messi", hits.first().label)
        }

    @Test
    fun `no hits is empty`() =
        test { vm ->
            harness.emptySearch = true
            vm.onTermChange("zzz")
            advanceTimeBy(400)
            until { vm.state.value.status == SearchUiState.Status.Empty }
        }

    @Test
    fun `error then retry`() =
        test { vm ->
            harness.down = true
            vm.onTermChange("zzz")
            advanceTimeBy(400)
            until { vm.state.value.status == SearchUiState.Status.Error }
            harness.down = false
            harness.emptySearch = true
            vm.retry()
            until { vm.state.value.status == SearchUiState.Status.Empty }
            assertEquals("zzz", vm.state.value.term)
        }

    @Test
    fun `a slow older search never overwrites a newer one`() =
        test { vm ->
            harness.setReady(true)
            val gate = CompletableDeferred<Unit>()
            harness.searchHook = { term -> if ("slowterm" in term) gate.await() }
            vm.onTermChange("slowterm")
            advanceTimeBy(500)
            advanceUntilIdle()
            runCurrent()
            until { harness.requests.get() == 1 }
            vm.onTermChange("Messi")
            advanceTimeBy(500)
            // The newer search answers while the older one is still held.
            until { vm.state.value.status is SearchUiState.Status.Results }
            gate.complete(Unit)
            advanceUntilIdle()
            assertTrue(vm.state.value.status is SearchUiState.Status.Results)
            assertEquals("Messi", vm.state.value.term)
            val hits = (vm.state.value.status as SearchUiState.Status.Results).hits
            assertEquals("Q615", hits.first().id)
        }

    @Test
    fun `nothing starts before ready`() =
        test { vm ->
            harness.readyFlow.value = false
            vm.onTermChange("Messi")
            advanceTimeBy(2000)
            runCurrent()
            assertEquals(0, harness.requests.get())
            assertEquals(SearchUiState.Status.Loading, vm.state.value.status)
            harness.readyFlow.value = true
            until { vm.state.value.status is SearchUiState.Status.Results }
        }

    @Test
    fun `results include featured ids`() =
        test { vm ->
            vm.onTermChange("Messi")
            advanceTimeBy(400)
            until { vm.state.value.status is SearchUiState.Status.Results }
            val results = vm.state.value.status as SearchUiState.Status.Results
            assertTrue(results.featuredIds.isNotEmpty())
            assertTrue("Q615" in results.featuredIds)
        }

    @Test
    fun `featured results carry their pack athletes, so the cards match the table`() =
        test { vm ->
            vm.onTermChange("Messi")
            advanceTimeBy(400)
            until { vm.state.value.status is SearchUiState.Status.Results }
            val results = vm.state.value.status as SearchUiState.Status.Results
            assertEquals(results.featuredIds, results.athletes.keys)
            assertEquals(harness.content.featured("Q615"), results.athletes["Q615"])
        }

    @Test
    fun `offline, a pack athlete is still found, ignoring accents and case`() =
        test { vm ->
            harness.down = true
            vm.onTermChange("MÉSSI")
            advanceTimeBy(400)
            until { vm.state.value.status is SearchUiState.Status.Results }
            val results = vm.state.value.status as SearchUiState.Status.Results
            assertTrue(results.offline)
            assertEquals(listOf("Q615"), results.hits.map { it.id })
            assertEquals(setOf("Q615"), results.featuredIds)
            assertEquals(harness.content.featured("Q615"), results.athletes["Q615"])
        }

    @Test
    fun `online results are not marked offline`() =
        test { vm ->
            vm.onTermChange("Messi")
            advanceTimeBy(400)
            until { vm.state.value.status is SearchUiState.Status.Results }
            assertEquals(false, (vm.state.value.status as SearchUiState.Status.Results).offline)
        }
}
