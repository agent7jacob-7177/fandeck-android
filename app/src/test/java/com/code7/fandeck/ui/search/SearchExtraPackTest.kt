package com.code7.fandeck.ui.search

import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.ui.RepositoryHarness
import com.code7.fandeck.ui.until
import com.code7.fandeck.ui.withClearedViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** An extra pack's unreviewed athletes are found offline and listed like live hits (task 534). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SearchExtraPackTest {
    private val harness = RepositoryHarness()
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() = Dispatchers.setMain(harness.dispatcher)

    @After
    fun tearDown() {
        harness.close()
        Dispatchers.resetMain()
    }

    private fun fixture(path: String) = checkNotNull(javaClass.getResource("/fixtures/$path")).readText()

    private fun results(term: String): SearchUiState.Status.Results {
        var status: SearchUiState.Status? = null
        runTest(harness.dispatcher) {
            harness.content.load()
            val ref = json.decodeFromString<ContentIndex>(fixture("wc2026/index.json")).extraPacks.single()
            assertTrue(harness.content.installExtraPack(ref, fixture("soccer/wc2026.json")))
            harness.down = true
            withClearedViewModel(
                { SearchViewModel(harness.repository, MutableStateFlow(true), harness.content) },
            ) { vm ->
                vm.onTermChange(term)
                until { vm.state.value.status is SearchUiState.Status.Results }
                status = vm.state.value.status
            }
        }
        return status as SearchUiState.Status.Results
    }

    @Test
    fun `offline, an unreviewed extra-pack athlete is a live hit, not a featured card`() {
        val results = results("Lautaro")
        assertTrue(results.offline)
        assertEquals(listOf("Q21484126"), results.hits.map { it.id })
        assertFalse("Q21484126" in results.featuredIds)
        assertTrue(results.athletes.isEmpty())
    }

    @Test
    fun `offline, a QID in both packs is featured once, as the reviewed card`() {
        val results = results("Messi")
        assertEquals(listOf("Q615"), results.hits.map { it.id })
        assertEquals(setOf("Q615"), results.featuredIds)
        assertTrue(results.athletes.getValue("Q615").reviewed)
    }

    @Test
    fun `opening an extra-pack athlete offline uses the pack, unreviewed`() {
        runTest(harness.dispatcher) {
            harness.content.load()
            val ref = json.decodeFromString<ContentIndex>(fixture("wc2026/index.json")).extraPacks.single()
            harness.content.installExtraPack(ref, fixture("soccer/wc2026.json"))
            harness.down = true
            val athlete = harness.repository.athlete("Q21621995").getOrThrow()
            assertEquals("France", athlete.team)
            assertFalse(athlete.reviewed)
            assertEquals(0, harness.requests.get())
        }
    }
}
