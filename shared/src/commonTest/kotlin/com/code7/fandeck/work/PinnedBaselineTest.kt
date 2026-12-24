package com.code7.fandeck.work

import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.PinSnapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class PinnedBaselineTest {
    private val ready = MutableStateFlow(true)
    private val online = MutableStateFlow(true)
    private val pins = MutableStateFlow(emptyList<Pin>())
    private val followed = MutableStateFlow(setOf("soccer", "cricket"))
    private var calls = 0
    private var succeed = true

    private fun pin(
        id: String,
        notify: Boolean = true,
        snapshot: PinSnapshot? = null,
        sport: String = "soccer",
    ) = Pin(id, id, sport, addedAt = 0, notify = notify, snapshot = snapshot, slot = null, badge = null)

    /** Runs the helper around [body], which starts once the helper is idle. */
    private fun baselineTest(
        check: suspend () -> Boolean = { succeed },
        body: suspend TestScope.() -> Unit,
    ) = runTest {
        val job =
            launch {
                PinnedBaseline.run(ready, online, pins, followed, {
                    calls++
                    check()
                })
            }
        advanceUntilIdle()
        body()
        job.cancel()
    }

    @Test
    fun newAlertPin_isCheckedOnce() =
        baselineTest {
            assertEquals(0, calls)
            pins.value = listOf(pin("Q1"))
            advanceUntilIdle()
            assertEquals(1, calls)
        }

    @Test
    fun waitsForReady() {
        ready.value = false
        pins.value = listOf(pin("Q1"))
        baselineTest {
            assertEquals(0, calls)
            ready.value = true
            advanceUntilIdle()
            assertEquals(1, calls)
        }
    }

    @Test
    fun pinWithSnapshotOrQuietPin_isNotChecked() =
        baselineTest {
            pins.value = listOf(pin("Q1", snapshot = PinSnapshot()), pin("Q2", notify = false))
            advanceUntilIdle()
            assertEquals(0, calls)
        }

    @Test
    fun offline_checksOnceWhenOnline() {
        online.value = false
        baselineTest {
            pins.value = listOf(pin("Q1"))
            advanceUntilIdle()
            assertEquals(0, calls)
            online.value = true
            advanceUntilIdle()
            assertEquals(1, calls)
        }
    }

    @Test
    fun failure_retriesThenWaitsForAReconnect() {
        succeed = false
        pins.value = listOf(pin("Q1"))
        baselineTest {
            assertEquals(PinnedBaseline.ATTEMPTS, calls)
            online.value = false
            advanceUntilIdle()
            succeed = true
            online.value = true
            advanceUntilIdle()
            assertEquals(PinnedBaseline.ATTEMPTS + 1, calls)
        }
    }

    @Test
    fun failure_triesAgainForANewWaitingPin() {
        succeed = false
        pins.value = listOf(pin("Q1"))
        baselineTest {
            succeed = true
            pins.value = listOf(pin("Q1"), pin("Q2"))
            advanceUntilIdle()
            assertEquals(PinnedBaseline.ATTEMPTS + 1, calls)
        }
    }

    @Test
    fun successWithoutASnapshot_isNotRepeated() =
        baselineTest {
            pins.value = listOf(pin("Q1"))
            advanceUntilIdle()
            online.value = false
            advanceUntilIdle()
            online.value = true
            pins.value = listOf(pin("Q1").copy(badge = "changed"))
            advanceUntilIdle()
            assertEquals(1, calls)
        }

    @Test
    fun alertsSwitchedOffAndOn_checksAgain() =
        baselineTest {
            pins.value = listOf(pin("Q1"))
            advanceUntilIdle()
            pins.value = listOf(pin("Q1", notify = false))
            advanceUntilIdle()
            pins.value = listOf(pin("Q1"))
            advanceUntilIdle()
            assertEquals(2, calls)
        }

    @Test
    fun pinAddedDuringACheck_getsItsOwn() {
        val running = CompletableDeferred<Unit>()
        baselineTest(check = {
            running.await()
            true
        }) {
            pins.value = listOf(pin("Q1"))
            advanceUntilIdle()
            pins.value = listOf(pin("Q1"), pin("Q2"))
            advanceUntilIdle()
            assertEquals(1, calls)
            running.complete(Unit)
            advanceUntilIdle()
            assertEquals(2, calls)
        }
    }

    @Test
    fun switchedOffSport_waitsUntilItIsOn() {
        followed.value = setOf("soccer")
        baselineTest {
            pins.value = listOf(pin("Q1", sport = "cricket"))
            advanceUntilIdle()
            assertEquals(0, calls)
            followed.value = setOf("soccer", "cricket")
            advanceUntilIdle()
            assertEquals(1, calls)
        }
    }
}
