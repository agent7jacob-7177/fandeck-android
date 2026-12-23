package com.code7.fandeck.ui.table

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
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

/**
 * Task 421: cards moved by hand. Two cards dragged off their slots, one over the other and one
 * pushed past the table's bottom right corner, which stops it at the edge above the deck. The
 * card dragged last lies on top.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w320dp-h640dp-mdpi")
class TableDragScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun draggedDark() = golden("dark", darkTheme = true)

    @Test
    fun draggedLight() = golden("light", darkTheme = false)

    @OptIn(ExperimentalCoilApi::class)
    private fun golden(
        name: String,
        darkTheme: Boolean,
    ) {
        val image = TableSamples.photo().asImage()
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = darkTheme) {
                    TableContent(
                        state = TableUiState.Dealt(number = 1, seed = 7L, cards = TableSamples.cards(), notice = null),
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
        composeTestRule
            .onNodeWithContentDescription("Harry Kane, forward, England, Soccer")
            .performTouchInput { swipe(center, center + Offset(2_000f, 2_000f), 300L) }
        composeTestRule
            .onNodeWithContentDescription("Erling Haaland, forward, Norway, Soccer")
            .performTouchInput { swipe(center, center + Offset(40f, 60f), 300L) }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/table_drag_$name.png")
    }
}
