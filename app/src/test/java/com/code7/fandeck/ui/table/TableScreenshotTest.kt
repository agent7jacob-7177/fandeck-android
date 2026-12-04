package com.code7.fandeck.ui.table

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Goldens for the table (`main.html` screens 1 and 2), in light and dark. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class TableScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val firstDeal =
        TableUiState.Dealt(number = 1, seed = 7L, cards = TableSamples.cards(), notice = TableNotice.RANDOM_DEAL)

    private val atRest =
        TableUiState.Dealt(
            number = 1,
            seed = 11L,
            cards =
                TableSamples
                    .cards(pinned = setOf("Q5", "Q3"), wildcards = setOf("Q9", "Q10"))
                    .sortedByDescending { it.pinned },
            notice = TableNotice.TIP,
        )

    /** Screen 1 once the deal has landed, with the first-launch toast. */
    @Test
    fun dealtDark() = render("dealt_dark", firstDeal, darkTheme = true)

    @Test
    fun dealtLight() = render("dealt_light", firstDeal, darkTheme = false)

    /** Screen 2: pinned cards, wildcards and the tip. */
    @Test
    fun restDark() = render("rest_dark", atRest, darkTheme = true)

    @Test
    fun restLight() = render("rest_light", atRest, darkTheme = false)

    /** Mid-deal: the first cards have landed, one is flipping, the rest are still in the deck. */
    @Test
    fun midDeal() = render("mid_deal_dark", firstDeal, darkTheme = true, millis = 1_200L)

    /** Reduce motion: every card is in place on the first frame, with no flight or flip. */
    @Test
    fun reduceMotion() = render("reduce_motion_dark", firstDeal, darkTheme = true, millis = 0L, reduceMotion = true)

    /** Tablets deal 16 cards over four columns. */
    @Test
    @Config(qualifiers = "sw800dp-w800dp-h1280dp-xhdpi")
    fun tablet() =
        render(
            "tablet_dark",
            TableUiState.Dealt(number = 1, seed = 3L, cards = TableSamples.cards(count = 16), notice = null),
            darkTheme = true,
        )

    /** Task 419: the review's 2560x1600 tablet in landscape lays out more columns of bigger cards. */
    @Test
    @Config(qualifiers = "sw800dp-w1280dp-h800dp-land-xhdpi")
    fun tabletLandscape() =
        render(
            "tablet_landscape_dark",
            TableUiState.Dealt(number = 1, seed = 3L, cards = TableSamples.cards(count = 16), notice = null),
            darkTheme = true,
        )

    /** Task 419: a 320dp phone keeps three columns of readable cards. */
    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun narrowPhone() = render("narrow_light", firstDeal.copy(notice = null), darkTheme = false)

    /** Task 419: with large text the cards stay big, on three columns. */
    @Test
    @Config(fontScale = 1.3f)
    fun largeText() = render("large_text_light", firstDeal.copy(notice = null), darkTheme = false)

    @Test
    fun emptyDark() = render("empty_dark", TableUiState.Empty, darkTheme = true)

    @OptIn(ExperimentalCoilApi::class)
    private fun render(
        name: String,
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
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/table_$name.png")
    }

    private companion object {
        /** Long enough for 16 cards to land and the notice to show: 15 x 300 ms + 850 ms. */
        const val SETTLED = 6_000L
    }
}
