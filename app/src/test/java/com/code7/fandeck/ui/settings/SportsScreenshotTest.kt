package com.code7.fandeck.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.ui.table.TableContent
import com.code7.fandeck.ui.table.TableSamples
import com.code7.fandeck.ui.table.TableUiState
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Task 2158: goldens of the sports picker, the one-time notice and the Settings screen (tasks 2038, 2158). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SportsScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val all = Sports.ALL.toSet()

    @Test
    fun pickerLight() = golden("sports_picker_light", dark = false) { SportPicker(all, {}, {}) }

    @Test
    fun pickerDark() = golden("sports_picker_dark", dark = true) { SportPicker(all, {}, {}) }

    @Test
    @Config(fontScale = 2f)
    fun pickerFont2() = golden("sports_picker_font2", dark = false) { SportPicker(all, {}, {}) }

    @Test
    fun pickerWithOneSportLeft() =
        golden("sports_picker_one_left", dark = false) { SportPicker(setOf(Sports.SOCCER), {}, {}) }

    @Test
    fun noticeLight() = golden("sports_notice_light", dark = false) { OverTable { SportsNotice({}, {}) } }

    @Test
    fun noticeDark() = golden("sports_notice_dark", dark = true) { OverTable { SportsNotice({}, {}) } }

    @Test
    fun settingsLight() = golden("sports_settings_light", dark = false) { SportsSettingsScreen(all, {}, {}) }

    @Composable
    private fun OverTable(content: @Composable () -> Unit) {
        Box {
            TableContent(
                state = TableUiState.Dealt(number = 1, seed = 7L, cards = TableSamples.cards(), notice = null),
                onSearch = {},
                onDealAgain = {},
                onCardClick = {},
                onDismissNotice = {},
                reduceMotion = true,
            )
            content()
        }
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun golden(
        name: String,
        dark: Boolean,
        content: @Composable () -> Unit,
    ) {
        val image = TableSamples.photo().asImage()
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = dark) { content() }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
