package com.code7.fandeck.ui.table

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.data.user.TableSpot
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Task 2518: new cards dealt into the room moved pins leave. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "sw411dp-w411dp-h891dp-xhdpi")
class TableMovedPinsScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun cornerPilePhone() = golden("table_pins_pile_phone", 20, TableWindow(411f, 891f), MovedPinsSamples.pile(6), 19)

    @Test
    @Config(qualifiers = "sw800dp-w800dp-h1280dp-xhdpi")
    fun cornerPileTablet() =
        golden("table_pins_pile_tablet", 24, TableWindow(800f, 1280f), MovedPinsSamples.pile(6), 23)

    @Test
    @Config(qualifiers = "sw411dp-w411dp-h820dp-xhdpi")
    fun fanOfTwelve() = golden("table_pins_fan_phone", 16, TableWindow(411f, 820f), MovedPinsSamples.fan(12), 14)

    /** Task 2565: places are given up so that no pin is buried. */
    @Test
    fun fourScatteredPhone() =
        golden("table_pins_scattered_phone", 20, TableWindow(411f, 891f), MovedPinsSamples.scattered(), 15)

    @OptIn(ExperimentalCoilApi::class)
    private fun golden(
        name: String,
        limit: Int,
        window: TableWindow,
        spots: List<TableSpot>,
        newCards: Int,
    ) {
        val state = MovedPinsSamples.deal(limit, window, spots)
        assertEquals(newCards, state.cards.count { !it.pinned })
        val image = TableSamples.photo().asImage()
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = true) {
                    TableContent(
                        state = state,
                        onSearch = {},
                        onDealAgain = {},
                        onCardClick = {},
                        onDismissNotice = {},
                        reduceMotion = true,
                        // The limit the screen would work out is the one the deal was made with.
                        onCapacity = { assertEquals(limit, it) },
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
