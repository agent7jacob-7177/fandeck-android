package com.code7.fandeck.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.ui.A11yChecks.assertNamedTargets
import com.code7.fandeck.ui.A11yChecks.assertReadsInOrder
import com.code7.fandeck.ui.A11yChecks.record
import com.code7.fandeck.ui.feedback.CardFeedback
import com.code7.fandeck.ui.feedback.FeedbackEvent
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.table.TableContent
import com.code7.fandeck.ui.table.TableSamples
import com.code7.fandeck.ui.table.TableUiState
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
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

    @Test
    fun settingsDark() = golden("sports_settings_dark", dark = true) { SportsSettingsScreen(all, {}, {}) }

    @Test
    fun settingsSwitchesOff() =
        golden("sports_settings_switches_off", dark = false) {
            SportsSettingsScreen(all, {}, {}, soundsOn = false, vibrationOn = false)
        }

    @Test
    fun pickerTalkBackWalk() {
        show(dark = false) { SportPicker(all, {}, {}) }
        val walk = composeTestRule.assertNamedTargets().record("sports_picker")
        walk.assertReadsInOrder(
            "Which sports do you follow?",
            "Soccer, On",
            "Cricket, On",
            "Basketball, On",
            "Tennis, On",
            "Baseball, On",
            "American football, On",
            "Start with 6 sports",
        )
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi", fontScale = 2f)
    fun pickerFontScale2TalkBackWalk() {
        show(dark = false) { SportPicker(all, {}, {}) }
        val walk = composeTestRule.assertNamedTargets().record("sports_picker_320_font2")
        walk.assertReadsInOrder("Which sports do you follow?", "Soccer, On", "Start with 6 sports")
        composeTestRule.onNodeWithTag("sport-tile-american_football").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("American football").assertIsDisplayed()
        val tile = composeTestRule.onNodeWithTag("sport-tile-american_football").getUnclippedBoundsInRoot()
        val text = composeTestRule.onNodeWithText("American football").getUnclippedBoundsInRoot()
        check(text.top >= tile.top && text.bottom <= tile.bottom && text.right <= tile.right) {
            "Tile text $text clipped outside tile $tile"
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi", fontScale = 2f)
    fun noticeFontScale2TalkBackWalk() {
        show(dark = true) { OverTable { SportsNotice({}, {}) } }
        val walk = composeTestRule.assertNamedTargets().record("sports_notice_320_font2")
        walk.assertReadsInOrder("Five new sports are here", "Choose sports", "Got it")
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi", fontScale = 2f)
    fun settingsFontScale2TalkBackWalk() {
        show(dark = false) { SportsSettingsScreen(all, {}, {}) }
        val walk = composeTestRule.assertNamedTargets().record("sports_settings_320_font2")
        walk.assertReadsInOrder("Back", "Settings", "Sports you follow", "Soccer, On", "American football, On")
    }

    @Test
    fun switchingSoundsOnPlaysOneSelectAndSwitchingItOffPlaysNone() {
        val played = mutableListOf<FeedbackEvent>()
        val feedback =
            object : CardFeedback {
                override fun play(event: FeedbackEvent) {
                    played += event
                }
            }
        var sounds by mutableStateOf(false)
        show(dark = false) {
            CompositionLocalProvider(LocalCardFeedback provides feedback) {
                SportsSettingsScreen(all, {}, {}, soundsOn = sounds, onSoundsChange = { sounds = it })
            }
        }
        composeTestRule.onNodeWithTag("settings-sounds").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf(FeedbackEvent.SELECT), played)
        composeTestRule.onNodeWithTag("settings-sounds").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf(FeedbackEvent.SELECT), played)
        composeTestRule.onNodeWithTag("settings-vibration").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf(FeedbackEvent.SELECT), played)
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun show(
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
    }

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

    private fun golden(
        name: String,
        dark: Boolean,
        content: @Composable () -> Unit,
    ) {
        show(dark, content)
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
