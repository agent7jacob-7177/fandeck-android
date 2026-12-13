package com.code7.fandeck.data.content

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LaunchContentUpdateTest {
    private val ok =
        UpdateResult(
            indexUpdated = true,
            packsUpdated = emptyList(),
            failed = false,
            extraPacksUpdated = listOf("soccer-wc2026"),
        )
    private val fail = UpdateResult(indexUpdated = false, packsUpdated = emptyList(), failed = true)

    @Test
    fun waitsForReadyAndOnline_thenUpdatesOnce() =
        runTest {
            val ready = MutableStateFlow(false)
            val online = MutableStateFlow(false)
            var calls = 0
            val job =
                launch {
                    LaunchContentUpdate.run(ready, online, {
                        calls++
                        ok
                    })
                }

            runCurrent()
            assertEquals(0, calls, "not before the bundled content is loaded")
            ready.value = true
            runCurrent()
            assertEquals(0, calls, "not while offline")
            online.value = true
            advanceUntilIdle()
            assertEquals(1, calls)
            assertTrue(job.isCompleted, "done after one successful run")
        }

    @Test
    fun retriesAfterAFailure() =
        runTest {
            val results = ArrayDeque(listOf(fail, ok))
            var calls = 0
            LaunchContentUpdate.run(MutableStateFlow(true), MutableStateFlow(true), {
                calls++
                results.removeFirst()
            })
            assertEquals(2, calls)
        }

    @Test
    fun allAttemptsFail_triesAgainWhenBackOnline() =
        runTest {
            val online = MutableStateFlow(true)
            var calls = 0
            var succeed = false
            val job =
                launch {
                    LaunchContentUpdate.run(MutableStateFlow(true), online, {
                        calls++
                        if (succeed) ok else fail
                    }, attempts = 2, retryDelayMs = 10)
                }
            advanceUntilIdle()
            assertEquals(2, calls)
            assertTrue(job.isActive, "still waiting for the next connection")

            online.value = false
            runCurrent()
            succeed = true
            online.value = true
            advanceUntilIdle()
            assertEquals(3, calls)
            assertTrue(job.isCompleted)
        }
}
