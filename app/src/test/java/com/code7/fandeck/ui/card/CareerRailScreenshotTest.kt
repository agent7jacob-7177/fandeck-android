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
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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

    private val messi: List<RailRow> by lazy {
        val raw =
            javaClass.classLoader!!
                .getResource("fixtures/expected/athlete_Q615.json")!!
                .readText()
        val athlete = Json { ignoreUnknownKeys = true }.decodeFromString(Athlete.serializer(), raw)
        railRows(TimelineBuilder.build(athlete))
    }

    private val sample =
        listOf(
            RailRow(year = 2001, label = "Town", type = RailRowType.BIRTH),
            RailRow(
                year = 2019,
                label = "Home Club",
                awardCount = 3,
                extraTeams = 1,
                type = RailRowType.CLUB,
                loan = true,
            ),
            RailRow(year = 2020, label = "National Side", type = RailRowType.NATIONAL),
            RailRow(year = 2021, label = "Cup", awardCount = 1, type = RailRowType.AWARD),
        )

    @Test
    fun noSelection() = golden("none", messi, selected = null)

    @Test
    fun selected2009() = golden("2009", messi, selected = 2009)

    /** A selected team row with a join count, a loan tag and a star count. */
    @Test
    fun selectedLoanRow() = golden("loan_selected", sample, selected = 2019)

    @Test
    fun tappingARowSelectsItsYear() {
        var selected by mutableStateOf<Int?>(null)
        composeTestRule.setContent { CareerRail(messi, selected, { selected = it }, Modifier.size(WIDTH, HEIGHT)) }

        composeTestRule.onNodeWithText("2009").assertIsNotSelected().performClick()

        composeTestRule.onNodeWithText("2009").assertIsSelected()
    }

    @Test
    fun scrollsToTheLastYear() {
        composeTestRule.setContent { CareerRail(messi, null, {}, Modifier.size(WIDTH, HEIGHT)) }

        composeTestRule.onNodeWithText(messi.last().year.toString()).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun starCountIsReadAsAwards() {
        composeTestRule.setContent { CareerRail(sample, null, {}, Modifier.size(WIDTH, HEIGHT)) }

        composeTestRule.onNodeWithContentDescription("3 awards", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("Home Club +1 loan").assertExists()
    }

    @Test
    fun rowsSlideInOneAfterAnother() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent { CareerRail(sample, null, {}, Modifier.size(WIDTH, HEIGHT)) }

        composeTestRule.mainClock.advanceTimeBy(RailSpec.STAGGER_MILLIS * 2L)

        assertTrue(left("2001") < left("2019"))
        assertTrue(left("2019") < left("2021"))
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
