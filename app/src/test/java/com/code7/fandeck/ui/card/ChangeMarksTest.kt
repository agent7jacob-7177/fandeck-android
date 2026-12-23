package com.code7.fandeck.ui.card

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.user.RecordedChange
import com.code7.fandeck.domain.CardMarks
import com.code7.fandeck.domain.ChangeNote
import com.code7.fandeck.domain.RailRow
import com.code7.fandeck.domain.TimelineBuilder
import com.code7.fandeck.domain.cardMarks
import com.code7.fandeck.domain.railRows
import com.code7.fandeck.ui.feedback.CardFeedback
import com.code7.fandeck.ui.feedback.FeedbackEvent
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.pin.PinState
import com.code7.fandeck.ui.theme.FanDeckTheme
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class ChangeMarksTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val json = Json { ignoreUnknownKeys = true }
    private val multi = json.decodeFromString<ContentIndex>(fixture("multi_sport/index_example.json")).sports
    private val soccer = json.decodeFromString<ContentIndex>(fixture("index.json")).sports
    private val athletes: Map<String, Athlete> =
        (
            listOf("cricket", "basketball", "tennis", "baseball", "american_football")
                .map { json.decodeFromString(Athlete.serializer(), fixture("multi_sport/$it.json")) } +
                json.decodeFromString(ListSerializer(Athlete.serializer()), fixture("multi_sport/card_athletes.json")) +
                json.decodeFromString(Athlete.serializer(), fixture("expected/athlete_Q615.json"))
        ).associateBy { it.id }

    private fun fixture(path: String): String =
        checkNotNull(javaClass.classLoader?.getResource("fixtures/$path")).readText()

    private class FakeCardFeedback : CardFeedback {
        val events = mutableListOf<FeedbackEvent>()

        override fun play(event: FeedbackEvent) {
            events += event
        }
    }

    private fun marksOf(
        athlete: Athlete,
        vararg changes: RecordedChange,
    ): CardMarks {
        val entries = TimelineBuilder.build(athlete)
        val config = (multi + soccer).first { it.id == athlete.sport }
        return cardMarks(athlete, config, entries, railRows(entries), changes.toList())
    }

    private fun career(
        scope: String,
        key: String,
        old: String,
        new: String,
    ) = RecordedChange(RecordedChange.KIND_CAREER, 1L, scope = scope, key = key, old = old, new = new)

    private fun show(
        athlete: Athlete,
        marks: CardMarks,
        reduceMotion: Boolean = true,
    ) {
        val config = (multi + soccer).first { it.id == athlete.sport }
        composeTestRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                FanDeckTheme { BigCard(athlete, config, null, reduceMotion = reduceMotion, marks = marks) }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun marked() = composeTestRule.onAllNodesWithTag(ChangeMark.TAG, useUnmergedTree = true)

    @Test
    fun aNumberOfEachSportIsMarkedOnItsCard() {
        val cases =
            listOf(
                "Q615" to
                    RecordedChange(
                        RecordedChange.KIND_STAT,
                        1L,
                        team = "Inter Miami CF",
                        key = "goals",
                        old = "67",
                        new = "68",
                    ),
                "Q213854" to career("Test", "hundreds", "29", "30"),
                "Q36159" to career("NBA", "games", "1621", "1622"),
                "Q85518537" to career("Singles", "wimbledon_titles", "1", "2"),
                "Q30935992" to career("MLB", "strikeouts", "480", "488"),
                "Q19667998" to career("NFL", "passing_yards", "39000", "39489"),
            )
        var shown by mutableStateOf<Pair<Athlete, CardMarks>?>(null)
        composeTestRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                FanDeckTheme {
                    shown?.let { (athlete, marks) ->
                        BigCard(
                            athlete,
                            (multi + soccer).first { it.id == athlete.sport },
                            null,
                            reduceMotion = true,
                            marks = marks,
                        )
                    }
                }
            }
        }
        cases.forEach { (id, change) ->
            val athlete = athletes.getValue(id)
            val marks = marksOf(athlete, change)
            assertTrue("$id: nothing marked", marks.numbers.isNotEmpty() || marks.totals.isNotEmpty())
            composeTestRule.runOnIdle { shown = athlete to marks }
            composeTestRule.waitForIdle()
            assertEquals("$id: marked boxes", 1, marked().fetchSemanticsNodes().size)
        }
    }

    @Test
    fun anUnmarkedCardHasNoMarkedBox() {
        show(athletes.getValue("Q213854"), CardMarks.None)

        assertEquals(0, marked().fetchSemanticsNodes().size)
    }

    @Test
    fun reducedMotionHasNoGlowAndFullMotionPulsesThreeTimes() {
        assertEquals(0, pulses(reduceMotion = true))
        assertEquals(3, pulses(reduceMotion = false))
        show(
            athletes.getValue("Q213854"),
            marksOf(athletes.getValue("Q213854"), career("Test", "hundreds", "29", "30")),
        )

        assertEquals(1, marked().fetchSemanticsNodes().size)
    }

    @Test
    fun theRailMarksItsRowsAndShowsTheFirstOneWithoutScrolling() {
        val rows = (0 until 30).map { RailRow(year = 2025 - it, label = "Club $it") }
        composeTestRule.setContent {
            FanDeckTheme(darkTheme = true) {
                Box(Modifier.width(240.dp).height(260.dp)) {
                    CareerRail(rows, null, {}, markedYears = listOf(2003, 1999))
                }
            }
        }
        composeTestRule.waitForIdle()

        // The rail opened on the first (latest) marked year, far down the list.
        composeTestRule.onNodeWithTag("card-year-22").assertIsDisplayed()
        val marked =
            (0 until 30).filter {
                val config = composeTestRule.onNodeWithTag("card-year-$it").fetchSemanticsNode().config
                SemanticsProperties.StateDescription in config &&
                    config[SemanticsProperties.StateDescription] == "New"
            }
        assertEquals(listOf(22, 26), marked)
    }

    // The sound is the overlay's: once, when the marks of a card opened from an alert show.
    private fun overlay(
        feedback: FakeCardFeedback,
        state: () -> CardOverlayUiState,
    ) {
        composeTestRule.setContent {
            FanDeckTheme {
                CompositionLocalProvider(LocalCardFeedback provides feedback) {
                    CardOverlay(
                        state = state(),
                        actions = CardOverlayActions({}, {}, {}, {}, {}),
                        reduceMotion = true,
                    ) { Box(Modifier) }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private val teamMarks =
        CardMarks(rowYears = listOf(2003), notes = listOf(ChangeNote.Team("FC Barcelona C")))

    private fun open(
        marks: CardMarks,
        fromAlert: Boolean,
    ) = CardOverlayUiState.Open(
        athlete = athletes.getValue("Q615"),
        sport = soccer.first { it.id == "soccer" },
        rows = railRows(TimelineBuilder.build(athletes.getValue("Q615"))),
        year = null,
        pin = PinState.QUIET,
        marks = marks,
        fromAlert = fromAlert,
    )

    @Test
    fun anAlertCardWithMarksPlaysAlertLandedOnceAndNamesTheChange() {
        val feedback = FakeCardFeedback()
        var state by mutableStateOf<CardOverlayUiState>(open(teamMarks, fromAlert = true))
        overlay(feedback) { state }

        assertEquals(listOf(FeedbackEvent.PICK_UP, FeedbackEvent.ALERT_LANDED), feedback.events)
        assertEquals(
            "New: team FC Barcelona C",
            composeTestRule
                .onNodeWithTag("card-marks-line", useUnmergedTree = true)
                .fetchSemanticsNode()
                .config[SemanticsProperties.ContentDescription]
                .single(),
        )

        // A turn of the card does not play it again.
        state = (state as CardOverlayUiState.Open).copy(year = 2009)
        composeTestRule.waitForIdle()
        assertEquals(1, feedback.events.count { it == FeedbackEvent.ALERT_LANDED })
    }

    @Test
    fun whatIsNotOnTheCardIsWrittenUnderItInPlaceOfTheHint() {
        val messi = athletes.getValue("Q615")
        val goal =
            RecordedChange(RecordedChange.KIND_STAT, 1L, team = "Inter Miami CF", key = "goals", old = "68", new = "69")
        var state by mutableStateOf<CardOverlayUiState>(open(marksOf(messi, goal), fromAlert = true))
        overlay(FakeCardFeedback()) { state }

        composeTestRule.onNodeWithTag("card-news-line", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Tap a year to turn the card to it").assertDoesNotExist()
        assertEquals(0, marked().fetchSemanticsNodes().size)

        state = open(teamMarks, fromAlert = true)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Tap a year to turn the card to it").assertExists()
    }

    @Test
    fun aCardOpenedAnyOtherWayShowsTheMarksWithoutTheSound() {
        val feedback = FakeCardFeedback()
        overlay(feedback) { open(teamMarks, fromAlert = false) }

        assertEquals(listOf(FeedbackEvent.PICK_UP), feedback.events)
        composeTestRule.onNodeWithTag("card-marks-line", useUnmergedTree = true).assertExists()
    }

    @Test
    fun anAlertCardWithoutMarksPlaysNoSoundAndHasNoLine() {
        val feedback = FakeCardFeedback()
        overlay(feedback) { open(CardMarks.None, fromAlert = true) }

        assertEquals(listOf(FeedbackEvent.PICK_UP), feedback.events)
        assertEquals(
            0,
            composeTestRule.onAllNodesWithTag("card-marks-line", useUnmergedTree = true).fetchSemanticsNodes().size,
        )
    }
}
