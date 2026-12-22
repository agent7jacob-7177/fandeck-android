package com.code7.fandeck.ui.card

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.ui.table.TableCard
import com.code7.fandeck.ui.table.TableSamples
import com.code7.fandeck.ui.table.tableCardTextScale
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.code7.fandeck.ui.theme.TableTokens
import com.code7.fandeck.ui.theme.tableGradient
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Task 429, large text (review 338, issue 8). What stays readable, decided with the T18 checklist:
 * - Table cards: the name and the "position · country" line grow with the font scale, up to 1.3x
 *   (1.5x broke "MOHAMED" mid-word on a 3-column phone card),
 *   and the photo gives them the room; the full name is in the content description.
 * - The lifted card's large-text front: the photo with its credit stays; the name and the
 *   club-career numbers are in view without scrolling at font scale 2; the "Now" line, positions
 *   and countries, born line and height follow, scrolling inside the card's margin.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", fontScale = 2f)
class LargeTextScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val json = Json { ignoreUnknownKeys = true }
    private val sports = json.decodeFromString<ContentIndex>(fixture("index.json")).sports
    private val messi = athlete("Q615")

    @Test
    fun messiFrontFont2Light() {
        golden("messi_front_font2_light", darkTheme = false) { Card(messi) }
        assertTheEssentialsAreInView()
    }

    @Test
    fun messiFrontFont2Dark() {
        golden("messi_front_font2_dark", darkTheme = true) { Card(messi) }
        assertTheEssentialsAreInView()
    }

    @Test
    @Config(fontScale = 1.3f)
    fun messiFront13Light() {
        golden("messi_front_font13_light", darkTheme = false) { Card(messi) }
        composeTestRule.onNodeWithText("Now · Inter Miami CF").assertIsDisplayed()
        assertTheEssentialsAreInView()
    }

    /** Task 1254: the all-competitions line and its details (games, as of, source) at font scale 2. */
    @Test
    fun allCompetitionsFont2Light() {
        golden("all_competitions_front_font2_light", darkTheme = false) {
            Card(messi.copy(allCompetitions = AllCompetitionsFixture.messi))
        }
        composeTestRule
            .onNodeWithContentDescription(AllCompetitionsFixture.MESSI_DESCRIPTION)
            .performScrollTo()
            .assertIsDisplayed()
        // The lines sit below the fold at this size: a second golden shows them after the scroll.
        composeTestRule
            .onNodeWithTag("table")
            .captureRoboImage("src/test/screenshots/large_text_all_competitions_front_font2_light_scrolled.png")
    }

    @Test
    fun noPhotoFont2Light() {
        golden("no_photo_front_font2_light", darkTheme = false) { Card(messi.copy(photo = null)) }
        assertTheEssentialsAreInView(photo = false)
    }

    @Test
    fun tableCardsFont2Light() = tableCards("table_cards_font2_light", darkTheme = false)

    @Test
    fun tableCardsFont2Dark() = tableCards("table_cards_font2_dark", darkTheme = true)

    @Test
    fun tableCardTextFollowsTheFontScaleUpTo13() {
        assertEquals(1f, tableCardTextScale(0.85f))
        assertEquals(1.2f, tableCardTextScale(1.2f))
        assertEquals(1.3f, tableCardTextScale(2f))
    }

    /** The photo, the name and both numbers lie inside the card at font scale 2, before any scroll. */
    private fun assertTheEssentialsAreInView(photo: Boolean = true) {
        val card = composeTestRule.onNodeWithTag(CARD).getUnclippedBoundsInRoot()
        listOfNotNull(
            composeTestRule.onNodeWithContentDescription("Photo of Lionel Messi").takeIf { photo },
            composeTestRule.onNodeWithText("Lionel Messi"),
            composeTestRule.onNodeWithContentDescription("League and international apps 858: club 650, country 208"),
            composeTestRule.onNodeWithContentDescription("League and international goals 690: club 564, country 126"),
            composeTestRule.onAllNodesWithText("Country 208", useUnmergedTree = true).onFirst(),
            composeTestRule.onAllNodesWithText("Country 126", useUnmergedTree = true).onFirst(),
            composeTestRule.onNodeWithText(
                "League + international · not cups or European games",
                useUnmergedTree = true,
            ),
        ).forEach { node ->
            node.assertIsDisplayed()
            val bounds = node.getUnclippedBoundsInRoot()
            assertTrue("$bounds outside $card", bounds.top >= card.top && bounds.bottom <= card.bottom)
        }
    }

    @Composable
    private fun Card(athlete: Athlete) =
        BigCard(
            athlete,
            sports.first { it.id == athlete.sport },
            year = null,
            modifier = Modifier.testTag(CARD),
            reduceMotion = true,
        )

    private fun tableCards(
        name: String,
        darkTheme: Boolean,
    ) = golden(name, darkTheme) {
        val scale = tableCardTextScale(LocalDensity.current.fontScale)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TableSamples.athletes.filter { it.id in setOf("Q2", "Q3", "Q7") }.forEach {
                TableCard(it, 110.dp, wildcard = it.id == "Q7", textScale = scale)
            }
        }
    }

    private fun fixture(path: String): String =
        checkNotNull(javaClass.classLoader?.getResource("fixtures/$path")).readText()

    private fun athlete(id: String): Athlete = json.decodeFromString(fixture("expected/athlete_$id.json"))

    @OptIn(ExperimentalCoilApi::class)
    private fun golden(
        name: String,
        darkTheme: Boolean,
        content: @Composable () -> Unit,
    ) {
        val image = TableSamples.photo().asImage()
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = darkTheme) {
                    Box(
                        Modifier
                            .testTag("table")
                            .tableGradient(TableTokens.surface(darkTheme))
                            .padding(24.dp),
                    ) {
                        content()
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("table").captureRoboImage("src/test/screenshots/large_text_$name.png")
    }

    private companion object {
        const val CARD = "card"
    }
}
