package com.code7.fandeck.ui.table

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Task 428: the offline note beside the deck. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class OfflineScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun tableOfflineLight() = golden("table_offline_light", darkTheme = false)

    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi", fontScale = 2f)
    fun tableOfflineNarrowFont2Dark() = golden("table_offline_320_font2_dark", darkTheme = true)

    private fun golden(
        name: String,
        darkTheme: Boolean,
    ) {
        composeTestRule.setContent {
            FanDeckTheme(darkTheme = darkTheme) {
                TableContent(
                    state =
                        TableUiState.Dealt(
                            number = 1,
                            seed = 7L,
                            cards = TableSamples.cards(),
                            notice = TableNotice.TIP,
                        ),
                    onSearch = {},
                    onDealAgain = {},
                    onCardClick = {},
                    onDismissNotice = {},
                    reduceMotion = true,
                    offline = true,
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
