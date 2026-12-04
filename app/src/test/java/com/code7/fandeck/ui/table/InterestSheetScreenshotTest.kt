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

/** Goldens for the "Dealt for you" banner and the "Why these cards?" sheet (screens 10 and 11). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class InterestSheetScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun bannerDark() = render("banner_dark", darkTheme = true, sheet = false)

    @Test
    fun bannerLight() = render("banner_light", darkTheme = false, sheet = false)

    /** Task 418: the banner hidden, its room given back to the cards. */
    @Test
    fun bannerHiddenDark() = render("banner_hidden_dark", darkTheme = true, sheet = false, hidden = true)

    @Test
    fun sheetDark() = render("sheet_dark", darkTheme = true, sheet = true)

    @Test
    fun sheetLight() = render("sheet_light", darkTheme = false, sheet = true)

    @OptIn(ExperimentalCoilApi::class)
    private fun render(
        name: String,
        darkTheme: Boolean,
        sheet: Boolean,
        hidden: Boolean = false,
    ) {
        val image = TableSamples.photo().asImage()
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = darkTheme) {
                    InterestSheetHost(
                        state = InterestSheetState(InterestSamples.rows, forYou = 8, wildcards = 2).takeIf { sheet },
                        onReset = {},
                        onDismiss = {},
                        reduceMotion = true,
                    ) {
                        TableContent(
                            state = InterestSamples.dealt().copy(bannerHidden = hidden),
                            onSearch = {},
                            onDealAgain = {},
                            onCardClick = {},
                            onDismissNotice = {},
                            reduceMotion = true,
                        )
                    }
                }
            }
        }
        composeTestRule.mainClock.advanceTimeBy(SETTLED)
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/interest_$name.png")
    }

    private companion object {
        const val SETTLED = 2_000L
    }
}
