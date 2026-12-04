package com.code7.fandeck.ui.table

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.ui.A11yChecks.assertNamedTargets
import com.code7.fandeck.ui.A11yChecks.assertReadsInOrder
import com.code7.fandeck.ui.A11yChecks.record
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * T18 for the table (`main.html` screens 1, 2, 10 and 12) on the CI emulator's screen (320x640
 * mdpi): goldens in light, dark, at font scale 2 and with reduce motion, and the TalkBack walk
 * with its 48dp targets.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w320dp-h640dp-mdpi")
class TableA11yScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    /** Screen 10: a personalised deal with two pinned cards and two wildcards. */
    private val forYou =
        InterestSamples.dealt().copy(
            cards =
                TableSamples
                    .cards(pinned = setOf("Q3", "Q5"), wildcards = setOf("Q9", "Q10"))
                    .sortedByDescending { it.pinned },
        )

    /** Screen 1: the first, random deal with its toast. */
    private val firstDeal =
        TableUiState.Dealt(number = 1, seed = 7L, cards = TableSamples.cards(), notice = TableNotice.RANDOM_DEAL)

    @Test
    fun forYouLight() = golden("light", forYou, darkTheme = false)

    @Test
    fun forYouDark() = golden("dark", forYou, darkTheme = true)

    /** The cards are artwork and keep their size; the bar, banner and notes follow the font scale. */
    @Test
    @Config(fontScale = 2f)
    fun forYouFontScale2() = golden("font2", forYou, darkTheme = true)

    @Test
    @Config(fontScale = 2f)
    fun firstDealFontScale2() = golden("first_deal_font2", firstDeal, darkTheme = false)

    /** Reduce motion: the first frame already shows every card in place, and the toast. */
    @Test
    fun reduceMotion() = golden("reduce_motion", firstDeal, darkTheme = true, millis = 0L, reduceMotion = true)

    @Test
    fun talkBackWalk() {
        show(forYou, darkTheme = true)
        val walk = composeTestRule.assertNamedTargets().record("table")
        // The bar, the banner, then the cards in deal order (pinned first), then the deck.
        walk.assertReadsInOrder(
            "Search",
            "More options",
            "Dealt for you",
            "Why these?",
            "Sunil Chhetri",
            "Sam Kerr",
            "Erling Haaland",
            "Kylian Mbappé",
            "Deal again",
        )
    }

    @Test
    @Config(fontScale = 2f)
    fun talkBackWalkAtFontScale2() {
        show(firstDeal, darkTheme = false, reduceMotion = true)
        composeTestRule.assertNamedTargets().record("table_font2")
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun show(
        state: TableUiState,
        darkTheme: Boolean,
        millis: Long = SETTLED,
        reduceMotion: Boolean = false,
    ) {
        val image = TableSamples.photo().asImage()
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = darkTheme) {
                    TableContent(
                        state = state,
                        onSearch = {},
                        onDealAgain = {},
                        onCardClick = {},
                        onDismissNotice = {},
                        reduceMotion = reduceMotion,
                    )
                }
            }
        }
        composeTestRule.mainClock.advanceTimeBy(millis)
    }

    private fun golden(
        name: String,
        state: TableUiState,
        darkTheme: Boolean,
        millis: Long = SETTLED,
        reduceMotion: Boolean = false,
    ) {
        show(state, darkTheme, millis, reduceMotion)
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/a11y_table_$name.png")
    }

    private companion object {
        /** Ten cards landed, 9 x 300 ms + 850 ms, and the notice shown. */
        const val SETTLED = 4_500L
    }
}
