package com.code7.fandeck.ui.feedback

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SignatureMomentTest {
    private class Fake : CardFeedback {
        val calls = mutableListOf<String>()
        var audible = true
        var screenReader = false
        val prepared = mutableListOf<String>()

        override fun prepareSignature(id: String) {
            prepared += id
        }

        override fun play(event: FeedbackEvent) = Unit

        override fun hasSignature(id: String) = id in SignatureSounds.ids

        override fun signatureAudible() = audible

        override fun screenReaderOn() = screenReader

        override fun playSignature(id: String) {
            calls += "play $id"
        }

        override fun stopSignature() {
            calls += "stop"
        }
    }

    private val fake = Fake()
    private val heard = mutableSetOf<String>()
    private val moment = SignatureMoment(fake, heard)

    private suspend fun open(
        athlete: String = "soccer:a",
        sound: String = SOUND,
        fromAlert: Boolean = false,
        hasMarks: Boolean = false,
        on: SignatureMoment = moment,
    ) = on.startByItself(athlete, sound, { fromAlert }, { hasMarks })

    @Test
    fun startsThreeHundredAndTwentyMillisAfterTheLift() =
        runTest {
            val started = async { open() }
            advanceTimeBy(319)
            runCurrent()
            assertEquals(emptyList(), fake.calls)
            assertEquals(listOf(SOUND), fake.prepared)
            advanceTimeBy(1)
            runCurrent()
            assertEquals(listOf("play $SOUND"), fake.calls)
            assertTrue(started.await())
            assertEquals(320, currentTime)
        }

    @Test
    fun byItselfOncePerAthleteAndProcess() =
        runTest {
            assertTrue(open())
            assertFalse(open())
            assertTrue(open(athlete = "soccer:b"))
            // A turned screen builds a new moment over the same process memory.
            assertFalse(open(on = SignatureMoment(fake, heard)))
            assertEquals(2, fake.calls.size)
        }

    @Test
    fun theDefaultMemoryIsSharedByEveryMomentOfTheProcess() =
        runTest {
            assertTrue(open(athlete = "soccer:process", on = SignatureMoment(fake)))
            assertFalse(open(athlete = "soccer:process", on = SignatureMoment(fake)))
        }

    @Test
    fun neverFromAnAlert() = refused { open(fromAlert = true) }

    @Test
    fun neverWithMarks() = refused { open(hasMarks = true) }

    @Test
    fun neverWithAScreenReader() {
        fake.screenReader = true
        refused { open() }
    }

    @Test
    fun notWithSoundsOffOrOnASilentPhoneAndThatDoesNotCountAsHeard() {
        fake.audible = false
        refused { open() }
        fake.audible = true
        runTest { assertTrue(open()) }
    }

    @Test
    fun aSoundTheAppDoesNotHaveDoesNothing() = refused { open(sound = "missing") }

    @Test
    fun aStopWhileWaitingDropsTheStartAndItCanPlayNextTime() =
        runTest {
            val started = async { open() }
            advanceTimeBy(100)
            moment.stop()
            assertFalse(started.await())
            assertEquals(listOf("stop"), fake.calls)
            assertTrue(open())
        }

    @Test
    fun replayAlwaysPlaysAndStopStops() =
        runTest {
            open()
            moment.replay(SOUND)
            moment.replay(SOUND)
            moment.stop()
            assertEquals(listOf("play $SOUND", "play $SOUND", "play $SOUND", "stop"), fake.calls)
        }

    @Test
    fun theSoundsAreTheFilesOfTheSignatureFolder() {
        val dir = File("src/commonMain/composeResources/${SignatureSounds.DIR}")
        assertEquals(SignatureSounds.ids.map(SignatureSounds::file).toSet(), dir.list()?.toSet())
    }

    private fun refused(open: suspend () -> Boolean) =
        runTest {
            assertFalse(open())
            assertEquals(emptyList(), fake.calls)
            assertEquals(emptySet<String>(), heard)
        }

    private companion object {
        const val SOUND = "crowd_siuuu"
    }
}
