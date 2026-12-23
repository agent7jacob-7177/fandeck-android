package com.code7.fandeck.ui.table

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.DpRect
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Task 2158: the table with the sport chips; the chips and the banner never lie over a card. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class TableSportChipsScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val sports = listOf("soccer", "cricket", "tennis", "basketball", "baseball", "american_football")

    /** Ten cards in the six sports. */
    private fun cards() =
        TableSamples.cards().mapIndexed { i, card -> card.copy(athlete = card.athlete.copy(sport = sports[i % 6])) }

    private val chips = SportChips(Sports.ALL, selected = null)

    private val plain = TableUiState.Dealt(number = 1, seed = 7L, cards = cards(), notice = null, sportChips = chips)

    @Test
    fun chipsLight() = golden("table_sport_chips_light", plain, dark = false)

    @Test
    fun chipsDark() = golden("table_sport_chips_dark", plain, dark = true)

    @Test
    fun aSportChosen() =
        golden(
            "table_sport_chips_chosen",
            plain.copy(
                cards = cards().filter { it.athlete.sport == "cricket" },
                sportChips = chips.copy(selected = "cricket"),
            ),
            dark = false,
        )

    @Test
    fun withTheDealtForYouBanner() =
        golden(
            "table_sport_chips_banner",
            plain.copy(personalised = true, interests = InterestSamples.rows, notice = TableNotice.TIP),
            dark = false,
        )

    @OptIn(ExperimentalCoilApi::class)
    private fun golden(
        name: String,
        state: TableUiState.Dealt,
        dark: Boolean,
    ) {
        val image = TableSamples.photo().asImage()
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = dark) {
                    TableContent(
                        state = state,
                        onSearch = {},
                        onDealAgain = {},
                        onCardClick = {},
                        onDismissNotice = {},
                        reduceMotion = true,
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        assertClearOfCards(state)
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    /** The chips, and the banner when there is one, end above the first card. */
    private fun assertClearOfCards(state: TableUiState.Dealt) {
        val cards =
            composeTestRule
                .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionItemInfo))
                .fetchSemanticsNodes()
                .map { node ->
                    composeTestRule.density.run {
                        node.boundsInRoot.let {
                            DpRect(
                                it.left.toDp(),
                                it.top.toDp(),
                                it.right.toDp(),
                                it.bottom.toDp(),
                            )
                        }
                    }
                }
        val top = cards.minOf { it.top }
        val chipBottom = composeTestRule.onNodeWithTag("sport-chip-all").getUnclippedBoundsInRoot().bottom
        assertTrue("chips end at $chipBottom, a card starts at $top", chipBottom <= top)
        if (state.personalised) {
            val banner = composeTestRule.onNodeWithText("Dealt for you", substring = true).getUnclippedBoundsInRoot()
            assertTrue("banner ends at ${banner.bottom}, a card starts at $top", banner.bottom <= top)
        }
    }
}
