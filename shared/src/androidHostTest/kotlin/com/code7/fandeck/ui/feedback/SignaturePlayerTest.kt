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

        override suspend fun load(id: String): Boolean {
            loads++
            delay(loadMillis)
            check(!fails) { "unreadable" }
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
}
