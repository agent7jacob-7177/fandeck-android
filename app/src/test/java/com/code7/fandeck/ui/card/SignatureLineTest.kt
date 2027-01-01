package com.code7.fandeck.ui.card

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.code7.fandeck.domain.CardMarks
import com.code7.fandeck.domain.ChangeNote
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val LINE = "card-signature-line"
private const val HINT = "Tap a year to turn the card to it"

/** The line under the card: when it is there, what a tap does and what a screen reader gets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class SignatureLineTest {
    @get:Rule
    val rule = createComposeRule()

    private val fake = SignatureFeedback()
    private var state by mutableStateOf<CardOverlayUiState>(CardOverlayUiState.Closed)
    private var window by mutableStateOf<DpSize?>(null)

    private fun show(
        open: CardOverlayUiState.Open,
        reduceMotion: Boolean = false,
    ) {
        rule.mainClock.autoAdvance = false
        state = open
        rule.setContent {
            CompositionLocalProvider(LocalCardFeedback provides fake) {
                FanDeckTheme {
                    Box(window?.let { Modifier.requiredSize(it) } ?: Modifier) {
                        CardOverlay(
                            state = state,
                            actions = CardOverlayActions({}, {}, {}, {}, {}),
                            reduceMotion = reduceMotion,
                            signature = (state as? CardOverlayUiState.Open)?.athlete?.signature,
                        ) { Box(Modifier) }
                    }
                }
            }
        }
    }

    private fun at(millis: Long) {
        rule.mainClock.advanceTimeBy(millis)
        rule.waitForIdle()
    }

    private fun line() = rule.onNodeWithTag(LINE)

    private fun lines() = rule.onAllNodesWithTag(LINE).fetchSemanticsNodes().size

    private fun SemanticsNodeInteraction.centre() = getBoundsInRoot().let { (it.left + it.right) / 2 }

    @Test
    fun theWordsComeInUnderTheLiftedCardOnlyOnceTheSoundStartsAndEndUnderTheRestingOne() {
        show(SignatureFixture.open(SignatureFixture.shout, id = "line-entrance"))
        at(200)
        assertEquals(0, lines())
        at(300) // The sound has started; the card is still lifting.
        assertEquals(listOf("PICK_UP", "play crowd_siuuu"), fake.calls)
        // Centred on the screen.
        assertEquals(205.5f, line().centre().value, 1f)
        val lifted = line().getBoundsInRoot()
        at(2_600)
        val rest = line().getBoundsInRoot()
        assertTrue("$lifted $rest", lifted.top > rest.top + 100.dp)
        // 13 dp under the resting card (top 88 dp, 292 dp high, at 1.25) and centred on it.
        val restScale = (411f * 0.75f - 38f - 8f - 4f) / 206f
        assertEquals(88f + 292f * restScale + 13f, rest.top.value, 1f)
        assertEquals(8f + 206f * restScale / 2, line().centre().value, 1f)
        // The hint sits below it.
        assertTrue(rule.onNodeWithText(HINT).getBoundsInRoot().top > rest.bottom)
    }

    @Test
    fun withoutASoundByItselfTheLineFadesInWithTheHint() {
        fake.audible = false
        show(SignatureFixture.open(SignatureFixture.shout, id = "line-silent"))
        at(1_000)
        assertEquals(0, lines())
        at(2_600)
        line().assertHasClickAction()
        assertEquals(listOf("PICK_UP"), fake.calls)
    }

    @Test
    fun reducedMotionHasNoEntranceButStillTheSound() {
        show(SignatureFixture.open(SignatureFixture.shout, id = "line-reduced"), reduceMotion = true)
        at(100)
        val early = line().getBoundsInRoot()
        at(900)
        assertEquals(early, line().getBoundsInRoot())
        assertEquals(listOf("PICK_UP", "play crowd_siuuu"), fake.calls)
    }

    @Test
    fun aTapPlaysAgain() {
        show(SignatureFixture.open(SignatureFixture.soft, id = "line-tap"))
        at(3_500)
        line().performClick()
        at(100)
        line().performClick()
        at(100)
        assertEquals(listOf("PICK_UP", "play crowd_siuuu", "play crowd_siuuu", "play crowd_siuuu"), fake.calls)
    }

    @Test
    @Config(qualifiers = "w474dp-h524dp")
    fun aTapSwellsTheLineAlsoWhereThereIsNoRoomForAnEntrance() {
        fake.audible = false
        show(SignatureFixture.open(SignatureFixture.soft, id = "line-swell"))
        at(3_500)
        val still = line().fetchSemanticsNode().boundsInRoot.width
        line().performClick()
        at(250)
        assertTrue(line().fetchSemanticsNode().boundsInRoot.width > still * 1.05f)
    }

    @Test
    fun aScreenReaderGetsOneElementWithTheWordsAndTheExplanation() {
        show(SignatureFixture.open(SignatureFixture.shout, id = "line-reader"), reduceMotion = true)
        at(1_000)
        val config = line().fetchSemanticsNode().config
        assertEquals(
            listOf("Signature: HEY NOW!, Their shout after every goal"),
            config[SemanticsProperties.ContentDescription],
        )
        assertEquals("Play signature sound", config[SemanticsActions.OnClick].label)
        assertTrue(line().fetchSemanticsNode().children.isEmpty())
        assertTrue(SemanticsProperties.LiveRegion !in config)
    }

    @Test
    fun aSoundTheAppLacksHasNoActionAndATapDoesNotCloseTheCard() {
        lacksASound("line-lacking", "no_such_sound")
    }

    @Test
    fun aSignatureWithoutASoundHasNoActionEither() {
        lacksASound("line-quiet", null)
    }

    private fun lacksASound(
        id: String,
        sound: String?,
    ) {
        show(SignatureFixture.open(SignatureFixture.shout.copy(sound = sound), id = id), reduceMotion = true)
        at(1_000)
        line().assertHasNoClickAction()
        line().performClick()
        at(500)
        assertEquals(listOf("PICK_UP"), fake.calls)
    }

    @Test
    fun aYearFaceHidesTheLineAndBackToTodayStandsWhereItDoes() {
        show(SignatureFixture.open(SignatureFixture.shout, id = "line-year"), reduceMotion = true)
        at(1_000)
        rule.runOnUiThread { state = SignatureFixture.open(SignatureFixture.shout, id = "line-year", year = 2019) }
        at(100)
        at(1_000)
        assertEquals(0, lines())
        val restScale = (411f * 0.75f - 38f - 8f - 4f) / 206f
        val back = rule.onNodeWithTag("card-back-to-today-button").getBoundsInRoot()
        assertEquals(88f + 292f * restScale + 14f, back.top.value, 1f)
    }

    @Test
    fun newsTakesTheSignaturesPlace() {
        val open = SignatureFixture.open(SignatureFixture.shout, id = "line-news")
        show(open.copy(marks = CardMarks(offCard = listOf(ChangeNote.Team("Eastside")))), reduceMotion = true)
        at(1_000)
        assertEquals(0, lines())
        rule.onNodeWithTag("card-news-line").assertExists()
    }

    @Test
    fun closingFadesTheLineOut() {
        show(SignatureFixture.open(SignatureFixture.shout, id = "line-close"))
        at(600)
        rule.runOnUiThread { state = (state as CardOverlayUiState.Open).copy(closing = true) }
        at(400)
        assertEquals(0, lines())
        assertEquals(listOf("PICK_UP", "play crowd_siuuu", "stop"), fake.calls)
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land")
    fun landscapeHasNoRoomForIt() {
        show(SignatureFixture.open(SignatureFixture.shout, id = "line-land"), reduceMotion = true)
        at(1_000)
        assertEquals(0, lines())
    }

    @Test
    @Config(qualifiers = "w891dp-h891dp")
    fun aWindowThatGrowsAfterTheSoundShowsTheLineAtRest() {
        window = DpSize(891.dp, 411.dp)
        show(SignatureFixture.open(SignatureFixture.soft, id = "line-grows"))
        at(4_000)
        assertEquals(0, lines())
        assertEquals(listOf("PICK_UP", "play crowd_siuuu"), fake.calls)
        rule.runOnIdle { window = DpSize(411.dp, 891.dp) }
        rule.mainClock.advanceTimeByFrame()
        rule.waitForIdle()
        at(525) // Where the card would rock the most.
        val card = rule.onAllNodes(hasContentDescription("Rowan Vale", substring = true)).onFirst()
        val soon = card.fetchSemanticsNode().boundsInRoot
        line().assertExists()
        at(3_000)
        assertEquals(card.fetchSemanticsNode().boundsInRoot, soon)
    }

    @Test
    @Config(qualifiers = "w474dp-h524dp")
    fun aCoverScreenLosesTheHintFirst() {
        show(SignatureFixture.open(SignatureFixture.shout, id = "line-cover"), reduceMotion = true)
        at(1_000)
        line().assertExists()
        rule.onNodeWithText(HINT).assertDoesNotExist()
        assertTrue(line().getBoundsInRoot().bottom <= 524.dp)
    }
}
