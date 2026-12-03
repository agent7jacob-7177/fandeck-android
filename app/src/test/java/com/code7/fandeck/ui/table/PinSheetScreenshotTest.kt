package com.code7.fandeck.ui.table

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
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

/** Goldens for the pin sheet over the table (`main.html` screen 8). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// API 32, so the switch turns on without a permission dialog.
@Config(sdk = [32], qualifiers = "w411dp-h891dp-xxhdpi")
class PinSheetScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun alertsOffDark() = golden("off_dark", darkTheme = true)

    @Test
    fun alertsOffLight() = golden("off_light", darkTheme = false)

    @Test
    fun alertsOnDark() = golden("on_dark", darkTheme = true) { composeTestRule.onNode(isToggleable()).performClick() }

    @Test
    fun pinnedLight() = golden("pinned_light", darkTheme = false, pinned = true)

    @OptIn(ExperimentalCoilApi::class)
    private fun golden(
        name: String,
        darkTheme: Boolean,
        pinned: Boolean = false,
        act: () -> Unit = {},
    ) {
        val image = TableSamples.photo().asImage()
        val table = TableUiState.Dealt(number = 1, seed = 7L, cards = TableSamples.cards(), notice = null)
        val request = PinRequest(TableSamples.athletes.first(), pinned = pinned, notify = pinned)
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = darkTheme) {
                    PinSheetHost(request = request, actions = PinSheetActions({ _, _, _ -> }, {}, {})) {
                        TableContent(
                            state = table,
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
        act()
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/pin_sheet_$name.png")
    }
}
