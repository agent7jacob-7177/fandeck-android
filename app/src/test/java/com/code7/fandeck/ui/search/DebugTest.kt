package com.code7.fandeck.ui.search

import com.code7.fandeck.ui.RepositoryHarness
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DebugTest {
    private val harness = RepositoryHarness()

    @Before
    fun setUp() = kotlinx.coroutines.Dispatchers.setMain(harness.dispatcher)

    @After
    fun tearDown() {
        kotlinx.coroutines.Dispatchers.resetMain()
        harness.close()
    }

    @Test
    fun `debug no hits`() {
        runTest(harness.dispatcher) {
            harness.content.load()
            val vm = SearchViewModel(harness.repository, harness.readyFlow, harness.content)
            
            harness.emptySearch = true
            vm.onTermChange("zzz")
            
            advanceTimeBy(400)
            runCurrent()
            println("Step1: status=${vm.state.value.status} reqs=${harness.requests.get()}")
            
            // Advance coroutines until idle (harness uses UnconfinedTestDispatcher)
            repeat(20) { runCurrent() }
            println("Step2 (after runCurrent loop): status=${vm.state.value.status} reqs=${harness.requests.get()}")
            
            advanceTimeBy(1)
            runCurrent()
            println("Step3: status=${vm.state.value.status} reqs=${harness.requests.get()}")
            
            repeat(20) { runCurrent() }
            println("Step4: status=${vm.state.value.status} reqs=${harness.requests.get()}")
        }
    }
}
