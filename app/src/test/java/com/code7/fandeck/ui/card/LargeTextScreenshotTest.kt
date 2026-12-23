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
import androidx.compose.ui.test.SemanticsNodeInteraction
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
import com.code7.fandeck.data.model.SportConfig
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
 *   goals are in view without scrolling at font scale 2; the appearances, the "Now" line, positions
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
    private val multiSportIndex =
        json.decodeFromString<ContentIndex>(fixture("multi_sport/index_example.json")).sports
    private val messi = athlete("Q615")
    private val kohli: Athlete = json.decodeFromString(fixture("multi_sport/cricket.json"))
    private val alcaraz: Athlete = json.decodeFromString(fixture("multi_sport/tennis.json"))
    private val cardAthletes: List<Athlete> = json.decodeFromString(fixture("multi_sport/card_athletes.json"))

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
    fun kohliFrontFont2Light() {
        golden("kohli_front_font2_light", darkTheme = false) { Card(kohli, multiSportIndex) }
        assertInCard(
            composeTestRule.onNodeWithText("Virat Kohli"),
            composeTestRule.onNodeWithContentDescription(KOHLI_RUNS),
        )
        listOf(
            composeTestRule.onNodeWithText("Hundreds: 88"),
            composeTestRule.onNodeWithText("Matches: 573"),
            composeTestRule.onNodeWithText("ODI average: 58.74"),
            composeTestRule.onNodeWithText("Now · Royal Challengers Bengaluru"),
            composeTestRule.onNodeWithText("Internationals · 14 Dec 2026"),
            composeTestRule.onNodeWithText("Top-order batter · India"),
        ).forEach { it.performScrollTo().assertIsDisplayed() }
    }

    @Test
    fun alcarazFrontFont2Light() {
        golden("alcaraz_front_font2_light", darkTheme = false) { Card(alcaraz, multiSportIndex) }
        assertInCard(composeTestRule.onNodeWithText("Carlos Alcaraz"))
        composeTestRule
            .onNodeWithContentDescription(ALCARAZ_SLAMS)
            .performScrollTo()
            .assertIsDisplayed()
        listOf(
            composeTestRule.onNodeWithText("Singles titles: 30"),
            composeTestRule.onNodeWithText("Won–lost: 329–70"),
            composeTestRule.onNodeWithText("Best rank: No. 1"),
            composeTestRule.onNodeWithText("Singles · 14 Dec 2026"),
            composeTestRule.onNodeWithText("Spain"),
        ).forEach { it.performScrollTo().assertIsDisplayed() }
    }

    @Test
    fun missingSportNumbersAreLeftOutAtFont2() {
        val judge = cardAthletes.first { it.id == "Q16234676" }
        val partial =
            judge.copy(
                careerStats =
                    judge.careerStats.map { block ->
                        block.copy(stats = block.stats - setOf("batting_average", "rbi"))
                    },
            )
        composeTestRule.setContent {
            FanDeckTheme(darkTheme = false) { Card(partial, multiSportIndex) }
        }
        composeTestRule.onNodeWithContentDescription("Home runs: 386").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Batting average", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("RBI", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("MVP awards: 3").performScrollTo().assertIsDisplayed()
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

    /** The photo, the name and the goals lie inside the card before any scroll; the rest is a scroll away. */
    private fun assertTheEssentialsAreInView(photo: Boolean = true) {
        assertInCard(
            *listOfNotNull(
                composeTestRule.onNodeWithContentDescription("Photo of Lionel Messi").takeIf { photo },
                composeTestRule.onNodeWithText("Lionel Messi"),
                composeTestRule.onNodeWithContentDescription(MESSI_GOALS),
            ).toTypedArray(),
        )
        listOf(
            composeTestRule.onNodeWithContentDescription(MESSI_APPEARANCES),
            composeTestRule.onNodeWithText("League and country only · cup games not counted"),
            composeTestRule.onNodeWithText("Now · Inter Miami CF"),
        ).forEach { it.performScrollTo().assertIsDisplayed() }
    }

    private fun assertInCard(vararg nodes: SemanticsNodeInteraction) {
        val card = composeTestRule.onNodeWithTag(CARD).getUnclippedBoundsInRoot()
        nodes.forEach { node ->
            node.assertIsDisplayed()
            val bounds = node.getUnclippedBoundsInRoot()
            assertTrue("$bounds outside $card", bounds.top >= card.top && bounds.bottom <= card.bottom)
        }
    }

    @Composable
    private fun Card(
        athlete: Athlete,
        configs: List<SportConfig> = sports,
    ) = BigCard(
        athlete,
        configs.first { it.id == athlete.sport },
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
        const val MESSI_GOALS = "Goals in league and international matches 690: League 564, Country 126"
        const val MESSI_APPEARANCES = "Appearances in league and international matches 858: League 650, Country 208"
        const val KOHLI_RUNS = "28,867 Runs: Test 9,230, ODI 15,449, T20I 4,188"
        const val ALCARAZ_SLAMS = "7 Grand Slam titles: Australian 1, French 2, Wimbledon 2, US 2"
    }
}
