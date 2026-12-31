package com.code7.fandeck.ui.card

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Signature
import com.code7.fandeck.data.model.SignatureStyle
import com.code7.fandeck.ui.feedback.CardFeedback
import com.code7.fandeck.ui.feedback.FeedbackEvent
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.pin.PinState
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The overlay starts and stops the lifted card's signature. Each test has its own athlete: once per process. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class CardOverlaySignatureTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private class Fake : CardFeedback {
        val calls = mutableListOf<String>()
        var audible = true

        override fun play(event: FeedbackEvent) {
            if (event == FeedbackEvent.PICK_UP) calls += "pick"
        }

        override fun hasSignature(id: String) = true

        override fun signatureAudible() = audible

        override fun playSignature(id: String) {
            calls += "play"
        }

        override fun stopSignature() {
            calls += "stop"
        }
    }

    private val fake = Fake()
    private val owner =
        object : LifecycleOwner {
            override val lifecycle =
                LifecycleRegistry
                    .createUnsafe(
                        this,
                    ).apply { currentState = Lifecycle.State.RESUMED }
        }
    private var state by mutableStateOf<CardOverlayUiState>(CardOverlayUiState.Closed)

    private fun open(id: String) =
        CardOverlayUiState.Open(
            athlete = Athlete(id = id, name = "Test Player", sport = "soccer", reviewed = true),
            sport = null,
            rows = emptyList(),
            year = null,
            pin = PinState.OFF,
        )

    private fun signature(sound: String) =
        Signature("HEY NOW!", "Their shout", SignatureStyle.SHOUT, sound, "https://example.org/a")

    @Composable
    private fun Overlay(sound: String?) {
        FanDeckTheme {
            CompositionLocalProvider(LocalCardFeedback provides fake, LocalLifecycleOwner provides owner) {
                CardOverlay(
                    state = state,
                    actions = CardOverlayActions({}, {}, {}, {}, {}),
                    reduceMotion = false,
                    signature = sound?.let(::signature),
                ) { Box(Modifier) }
            }
        }
    }

    /** Call before the content is set: the card is up from the first frame and the test moves the clock. */
    private fun lift(id: String) {
        composeTestRule.mainClock.autoAdvance = false
        state = open(id)
    }

    private fun after(millis: Long) {
        composeTestRule.mainClock.advanceTimeBy(millis)
        composeTestRule.waitForIdle()
    }

    @Test
    fun withoutASoundNothingIsAsked() {
        lift("sig-none")
        composeTestRule.setContent { Overlay(null) }
        after(1_000)
        assertEquals(listOf("pick"), fake.calls)
    }

    @Test
    fun playsAfterThePickUpAndStopsAsTheCardStartsToClose() {
        lift("sig-close")
        composeTestRule.setContent { Overlay("crowd_siuuu") }
        after(200)
        assertEquals(listOf("pick"), fake.calls)
        after(200)
        assertEquals(listOf("pick", "play"), fake.calls)
        composeTestRule.runOnUiThread { state = open("sig-close").copy(closing = true) }
        after(50)
        assertEquals(listOf("pick", "play", "stop"), fake.calls)
    }

    @Test
    fun closingBeforeTheStartDropsIt() {
        lift("sig-early")
        composeTestRule.setContent { Overlay("crowd_siuuu") }
        after(100)
        composeTestRule.runOnUiThread { state = open("sig-early").copy(closing = true) }
        after(1_000)
        assertEquals(listOf("pick", "stop"), fake.calls)
    }

    @Test
    fun leavingTheScreenStops() {
        lift("sig-leave")
        composeTestRule.setContent { Overlay("crowd_siuuu") }
        after(400)
        composeTestRule.runOnUiThread { owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP) }
        after(50)
        assertEquals(listOf("pick", "play", "stop"), fake.calls)
    }

    @Test
    fun aTurnedScreenDoesNotPlayItAgain() {
        val tester = StateRestorationTester(composeTestRule)
        lift("sig-turn")
        tester.setContent { Overlay("crowd_siuuu") }
        after(400)
        tester.emulateSavedInstanceStateRestore()
        after(1_000)
        assertEquals(1, fake.calls.count { it == "play" })
    }

    @Test
    fun aTurnedScreenDoesNotStartWhatWasSilentAtTheLift() {
        val tester = StateRestorationTester(composeTestRule)
        fake.audible = false
        lift("sig-silent-turn")
        tester.setContent { Overlay("crowd_siuuu") }
        after(400)
        fake.audible = true
        tester.emulateSavedInstanceStateRestore()
        after(1_000)
        assertEquals(0, fake.calls.count { it == "play" })
    }
}
