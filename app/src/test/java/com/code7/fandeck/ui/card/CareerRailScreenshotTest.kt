package com.code7.fandeck.ui.card

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.domain.RailRow
import com.code7.fandeck.domain.RailRowType
import com.code7.fandeck.domain.TimelineBuilder
import com.code7.fandeck.domain.railRows
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class CareerRailScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val messi: List<RailRow> by lazy { rowsOf("fixtures/expected/athlete_Q615.json") }

    /** Ada Hegerberg from the bundled pack: her 2021 event has kind `other` (task 427). */
    private val hegerberg: List<RailRow> by lazy { rowsOf("fixtures/pack/athlete_Q129118.json") }

    private fun rowsOf(path: String): List<RailRow> {
        val raw = javaClass.classLoader!!.getResource(path)!!.readText()
        val athlete = Json { ignoreUnknownKeys = true }.decodeFromString(Athlete.serializer(), raw)
        return railRows(TimelineBuilder.build(athlete))
    }

    private val sample =
        // Most recent year first, as railRows gives them (task 417).
        listOf(
            RailRow(year = 2021, label = "Cup", awardCount = 1, type = RailRowType.AWARD),
            RailRow(year = 2020, label = "National Side", type = RailRowType.NATIONAL),
            RailRow(
                year = 2019,
                label = "Home Club",
                awardCount = 3,
                extraTeams = 1,
                type = RailRowType.CLUB,
                loan = true,
            ),
            RailRow(year = 2010, label = "", type = RailRowType.EVENT, events = listOf("Came back after an injury.")),
            RailRow(year = 2001, label = "", type = RailRowType.DEATH),
        )

    @Test
    fun noSelection() = golden("none", messi, selected = null)

    @Test
    fun selected2009() = golden("2009", messi, selected = 2009)

    /** A selected team row with a join count, a loan tag and a star count. */
    @Test
    fun selectedLoanRow() = golden("loan_selected", sample, selected = 2019)

    /** A sport without clubs names its honours of the year, one per line (task 2041). */
    @Test
    fun honoursAreNamedOnePerLine() =
        golden(
            "honours_selected",
            listOf(
                RailRow(2024, "", 2, RailRowType.AWARD, awards = listOf("French Open", "Wimbledon")),
                RailRow(2023, "", 1, RailRowType.AWARD, awards = listOf("Wimbledon")),
            ),
            selected = 2024,
        )

    @Test
    fun hegerbergEventsHaveText() = golden("hegerberg_events", hegerberg, selected = null)

    /** Task 427: every event is drawn with its text, whatever its kind; the birth is not a row. */
    @Test
    fun everyEventIsShownWithItsText() {
        composeTestRule.setContent { CareerRail(hegerberg, null, {}, Modifier.size(WIDTH, HEIGHT)) }

        listOf(
            "Hegerberg made her comeback for Lyon after 21 months on the sideline.",
            "She made her senior debut for the Norway national team in a match against Northern Ireland.",
            "Hegerberg made her debut for the club Kolbotn.",
        ).forEach { text ->
            composeTestRule.onNodeWithText(text, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        }
        composeTestRule.onNodeWithText("1995").assertDoesNotExist()
        composeTestRule.onNodeWithText("Born", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun aDeathRowSaysDied() {
        composeTestRule.setContent { CareerRail(sample, null, {}, Modifier.size(WIDTH, HEIGHT)) }

        composeTestRule.onNodeWithText("Died", useUnmergedTree = true).assertExists()
    }

    @Test
    fun tappingARowSelectsItsYear() {
        var selected by mutableStateOf<Int?>(null)
        composeTestRule.setContent { CareerRail(messi, selected, { selected = it }, Modifier.size(WIDTH, HEIGHT)) }

        // Newest first (task 417): 2009 is below the fold of a rail this short.
        composeTestRule
            .onNodeWithText("2009")
            .performScrollTo()
            .assertIsNotSelected()
            .performClick()

        composeTestRule.onNodeWithText("2009").assertIsSelected()
    }

    @Test
    fun scrollsToTheLastYear() {
        composeTestRule.setContent { CareerRail(messi, null, {}, Modifier.size(WIDTH, HEIGHT)) }

        composeTestRule.onNodeWithText(messi.last().year.toString()).performScrollTo().assertIsDisplayed()
    }

    /** Reopened on a year, the rail starts with that row at the top; newer years are above it. */
    @Test
    fun opensWithTheSelectedYearAtTheTop() {
        composeTestRule.setContent { CareerRail(messi, 2012, {}, Modifier.size(WIDTH, HEIGHT)) }

        val rail = composeTestRule.onNodeWithText("CAREER").getUnclippedBoundsInRoot()
        val row = composeTestRule.onNodeWithText("2012").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("2012 at ${row.top}, title ends at ${rail.bottom}", row.top - rail.bottom < 12.dp)
        composeTestRule.onNodeWithText("2026").assertIsNotDisplayed()
    }

    @Test
    fun openingScrollPutsTheYearAtTheTopOrStopsOnARowEdge() {
        val tops = mapOf(2021 to 0, 2020 to 48, 2019 to 96, 2001 to 144)
        assertEquals(96, openingScroll(tops, 2019, maxScroll = 500))
        // The rail cannot scroll that far: the last row edge that fits, never half a row.
        assertEquals(48, openingScroll(tops, 2001, maxScroll = 70))
        assertEquals(0, openingScroll(tops, 2020, maxScroll = 0))
        assertNull(openingScroll(tops, null, maxScroll = 500))
        assertNull(openingScroll(tops, 1999, maxScroll = 500))
    }

    @Test
    fun starCountIsReadAsAwards() {
        composeTestRule.setContent { CareerRail(sample, null, {}, Modifier.size(WIDTH, HEIGHT)) }

        composeTestRule.onNodeWithText("3 awards", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("Home Club +1 loan").assertExists()
    }

    @Test
    fun rowsSlideInOneAfterAnother() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent { CareerRail(sample, null, {}, Modifier.size(WIDTH, HEIGHT)) }

        composeTestRule.mainClock.advanceTimeBy(RailSpec.STAGGER_MILLIS * 2L)

        // The most recent year, at the top, comes in first.
        assertTrue(left("2021") < left("2020"))
        assertTrue(left("2020") < left("2019"))
    }

    @Test
    fun reduceMotionShowsRowsAtOnce() {
        val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent { CareerRail(sample, null, {}, Modifier.size(WIDTH, HEIGHT)) }

        composeTestRule.onNodeWithText("2021").assertLeftPositionInRootIsEqualTo(0.dp)
    }

    private fun left(year: String) = composeTestRule.onNodeWithText(year).getUnclippedBoundsInRoot().left

    private fun golden(
        name: String,
        rows: List<RailRow>,
        selected: Int?,
    ) {
        composeTestRule.setContent {
            FanDeckTheme(darkTheme = true) {
                Box(
                    Modifier
                        .testTag("rail")
                        .background(MaterialTheme.colorScheme.background)
                        .padding(8.dp),
                ) {
                    CareerRail(rows, selected, {}, Modifier.size(WIDTH, HEIGHT))
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("rail").captureRoboImage("src/test/screenshots/career_rail_$name.png")
    }

    private companion object {
        val WIDTH = 128.dp
        val HEIGHT = 520.dp
    }
}
