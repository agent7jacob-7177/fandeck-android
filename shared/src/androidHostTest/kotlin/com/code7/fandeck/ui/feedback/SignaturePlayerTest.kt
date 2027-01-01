package com.code7.fandeck.ui.feedback

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class SignaturePlayerTest {
    private class Voice(
        private val scope: TestScope,
    ) : SignatureVoice {
        val calls = mutableListOf<String>()
        var loadMillis = 0L
        var loads = 0
        var fails = false
        val failing = mutableSetOf<String>()
        val asked = mutableListOf<String>()

        override suspend fun load(id: String): Boolean {
            loads++
            asked += "$id @${scope.currentTime}"
            delay(loadMillis)
            check(!fails && id !in failing) { "unreadable" }
            return true
        }

        override fun start(id: String): SignatureStream {
            calls += "start $id @${scope.currentTime}"
            return object : SignatureStream {
                override fun setLevel(level: Float) {
                    calls += "level $level @${scope.currentTime}"
                }

                override fun stop() {
                    calls += "stop @${scope.currentTime}"
                }
            }
        }

        fun starts() = calls.filter { it.startsWith("start") }
    }

    private fun test(block: suspend TestScope.(Voice, SignaturePlayer) -> Unit) =
        runTest {
            val voice = Voice(this)
            block(voice, SignaturePlayer(voice, this))
        }

    @Test
    fun loadsOnDemandOnceAndPlays() =
        test { voice, player ->
            assertEquals(0, voice.loads)
            player.play("a")
            advanceUntilIdle()
            player.play("a")
            advanceUntilIdle()
            assertEquals(1, voice.loads)
            assertEquals(2, voice.starts().size)
        }

    @Test
    fun aSoundNotReadyInTimeIsDroppedAndReadyTheNextTime() =
        test { voice, player ->
            voice.loadMillis = 300
            player.play("a")
            advanceUntilIdle()
            assertEquals(emptyList(), voice.starts())
            player.play("a")
            advanceUntilIdle()
            assertEquals(listOf("start a @300"), voice.starts())
            assertEquals(1, voice.loads)
        }

    @Test
    fun aSoundPreparedAtTheLiftHasThatMuchLongerToLoad() =
        test { voice, player ->
            voice.loadMillis = 500
            player.prepare("a")
            advanceTimeBy(320)
            player.play("a")
            advanceUntilIdle()
            assertEquals(listOf("start a @500"), voice.starts())
            assertEquals(1, voice.loads)
        }

    @Test
    fun aSoundThatCannotBeLoadedIsSilentAndTriedAgain() =
        test { voice, player ->
            voice.fails = true
            player.play("a")
            advanceUntilIdle()
            voice.fails = false
            player.play("a")
            advanceUntilIdle()
            assertEquals(2, voice.loads)
            assertEquals(1, voice.starts().size)
        }

    @Test
    fun stopFadesOutWithin120Millis() =
        test { voice, player ->
            player.play("a")
            advanceUntilIdle()
            voice.calls.clear()
            player.stop()
            advanceTimeBy(50)
            player.stop() // A second stop does not start the fade over.
            advanceUntilIdle()
            assertEquals(
                listOf("level 0.8 @20", "level 0.6 @40", "level 0.4 @60", "level 0.2 @80", "stop @100"),
                voice.calls,
            )
        }

    @Test
    fun aNewPlayStopsTheOldOneFirstAlsoWhileItFades() =
        test { voice, player ->
            player.play("a")
            runCurrent()
            player.stop()
            advanceTimeBy(30)
            voice.calls.clear()
            player.play("a")
            advanceUntilIdle()
            assertEquals(listOf("stop @30", "start a @30"), voice.calls)
        }

    @Test
    fun stopWhileLoadingDropsTheSound() =
        test { voice, player ->
            voice.loadMillis = 100
            player.play("a")
            advanceTimeBy(50)
            player.stop()
            advanceUntilIdle()
            assertEquals(emptyList(), voice.starts())
        }

    private fun preloadTest(block: suspend TestScope.(Voice, SignaturePlayer) -> Unit) =
        runTest {
            val voice = Voice(this)
            voice.loadMillis = 100
            block(voice, SignaturePlayer(voice, this, all = listOf("a", "b", "c", "d"), after = { delay(50) }))
        }

    @Test
    fun preloadsOneAfterTheOtherWhatIsInViewFirst() =
        preloadTest { voice, player ->
            runCurrent()
            assertEquals(0, voice.loads) // Nothing until the first deal has landed.
            player.preload(listOf("c"))
            advanceUntilIdle()
            assertEquals(listOf("c @50", "a @150", "b @250", "d @350"), voice.asked)
        }

    @Test
    fun whatComesIntoViewJumpsTheQueue() =
        preloadTest { voice, player ->
            player.preload()
            advanceTimeBy(60)
            player.preload(listOf("d", "a")) // "a" is loading already.
            advanceUntilIdle()
            assertEquals(listOf("a @50", "d @150", "b @250", "c @350"), voice.asked)
        }

    @Test
    fun theFirstOpenOfALoadedSoundPlaysAtOnce() =
        preloadTest { voice, player ->
            player.preload()
            advanceUntilIdle()
            player.play("d")
            advanceUntilIdle()
            assertEquals(listOf("start d @450"), voice.starts())
            assertEquals(4, voice.loads)
        }

    @Test
    fun aWantedSoundDoesNotWaitForItsTurnAndTheQueueWaitsForIt() =
        preloadTest { voice, player ->
            player.preload()
            advanceTimeBy(60)
            player.play("d")
            advanceUntilIdle()
            assertEquals(listOf("start d @160"), voice.starts())
            assertEquals(listOf("a @50", "d @60", "b @160", "c @260"), voice.asked)
        }

    @Test
    fun theFirstOpenOfALoadingSoundPlaysWhenItIsLoaded() =
        preloadTest { voice, player ->
            player.preload()
            advanceTimeBy(100)
            player.play("a")
            advanceUntilIdle()
            assertEquals(listOf("start a @150"), voice.starts())
            assertEquals(4, voice.loads)
        }

    @Test
    fun aFailingSoundIsSilentDoesNotEndTheQueueAndIsTriedAgain() =
        preloadTest { voice, player ->
            voice.failing += "a"
            player.preload()
            advanceUntilIdle()
            assertEquals(4, voice.loads)
            player.play("a")
            advanceUntilIdle()
            assertEquals(emptyList(), voice.starts())
            voice.failing.clear()
            player.play("a")
            advanceUntilIdle()
            assertEquals(1, voice.starts().size)
            assertEquals(6, voice.loads)
        }

    @Test
    fun releaseWhileLoadingEndsTheQueueAndDropsTheSound() =
        preloadTest { voice, player ->
            player.preload()
            advanceTimeBy(60)
            player.play("d")
            advanceTimeBy(10)
            player.release()
            player.preload(listOf("b"))
            player.prepare("c")
            player.play("c")
            advanceUntilIdle()
            assertEquals(listOf("a @50", "d @60"), voice.asked)
            assertEquals(emptyList(), voice.starts())
        }
}
