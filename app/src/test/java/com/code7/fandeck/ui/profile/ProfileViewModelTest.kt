package com.code7.fandeck.ui.profile

import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.domain.TimelineKind
import com.code7.fandeck.ui.RepositoryHarness
import com.code7.fandeck.ui.until
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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

/** Uses a real [com.code7.fandeck.data.athlete.AthleteRepository] over MockEngine and the recorded fixtures. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProfileViewModelTest {
    private val harness = RepositoryHarness()
    private val ready = MutableStateFlow(true)

    @Before
    fun setUp() = Dispatchers.setMain(harness.dispatcher)

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        harness.close()
    }

    private fun test(
        id: String,
        block: suspend kotlinx.coroutines.test.TestScope.(ProfileViewModel) -> Unit,
    ) = runTest(harness.dispatcher) {
        harness.content.load()
        val vm =
            ProfileViewModel(id, harness.repository, ready) {
                harness.content.index.value
                    ?.sports
                    .orEmpty()
            }
        block(vm)
    }

    private fun kotlinx.coroutines.test.TestScope.loaded(vm: ProfileViewModel): ProfileUi {
        until { vm.state.value !is ProfileUiState.Loading }
        return (vm.state.value as ProfileUiState.Loaded).profile
    }

    @Test
    fun `featured athlete loads with teams, stats and timeline`() =
        test("Q615") { vm ->
            assertEquals(ProfileUiState.Loading, vm.state.value)
            val profile = loaded(vm)
            assertEquals("Lionel Messi", profile.name)
            assertEquals("Soccer", profile.sportName)
            assertNotNull(profile.photo)
            assertTrue(profile.teams.isNotEmpty())
            assertEquals("2003–2004", profile.teams.first().years)
            assertTrue(profile.stats.isNotEmpty())
            assertEquals("Apps", profile.stats.first().label)
            assertTrue(profile.awards.isNotEmpty())
            assertEquals(TimelineKind.BIRTH, profile.timeline.first().kind)
            assertTrue(profile.timeline.size > profile.teams.size)
            assertEquals(0, harness.requests.get())
        }

    @Test
    fun `team without an end year shows an open range`() =
        test("Q615") { vm ->
            val profile = loaded(vm)
            val open = profile.teams.last()
            assertTrue(open.years.endsWith("–"))
            assertTrue(open.years.length > 1)
        }

    @Test
    fun `unknown sport falls back to the raw key`() =
        runTest(harness.dispatcher) {
            harness.content.load()
            val vm = ProfileViewModel("Q615", harness.repository, ready) { emptyList<SportConfig>() }
            until { vm.state.value !is ProfileUiState.Loading }
            assertEquals("soccer", (vm.state.value as ProfileUiState.Loaded).profile.sportName)
            assertTrue((vm.state.value as ProfileUiState.Loaded).profile.stats.isEmpty())
        }

    @Test
    fun `missing athlete is not found`() =
        test("Q0") { vm ->
            until { vm.state.value !is ProfileUiState.Loading }
            assertEquals(ProfileUiState.Error(notFound = true), vm.state.value)
        }

    @Test
    fun `error then retry`() =
        test("Q213854") { vm ->
            harness.down = true
            vm.retry()
            until { vm.state.value is ProfileUiState.Error }
            assertEquals(ProfileUiState.Error(notFound = false), vm.state.value)
            harness.down = false
            vm.retry()
            assertEquals(ProfileUiState.Loading, vm.state.value)
            val profile = loaded(vm)
            assertNull(profile.photo)
        }

    @Test
    fun `nothing loads before ready`() =
        runTest(harness.dispatcher) {
            harness.content.load()
            ready.value = false
            val vm = ProfileViewModel("Q213854", harness.repository, ready) { emptyList() }
            runCurrent()
            assertEquals(0, harness.requests.get())
            assertEquals(ProfileUiState.Loading, vm.state.value)
            ready.value = true
            until { vm.state.value is ProfileUiState.Loaded }
        }
}
