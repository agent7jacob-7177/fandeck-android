package com.code7.fandeck.ui.table

import android.app.Application
import android.app.NotificationManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.data.settings.DeckChoice
import com.code7.fandeck.domain.table.DeckOptions
import com.code7.fandeck.domain.table.DeckPack
import com.code7.fandeck.ui.A11yChecks.assertNamedTargets
import com.code7.fandeck.ui.A11yChecks.assertReadsInOrder
import com.code7.fandeck.ui.A11yChecks.record
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * T18 for the two sheets over the table, the pin sheet (`main.html` screen 8) and "Why these
 * cards?" (screen 11), on the CI emulator's screen (320x640 mdpi): goldens in light, dark and at
 * font scale 2, and their TalkBack walks. API 32, so the alert switch needs no permission.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [32], qualifiers = "w320dp-h640dp-mdpi")
class SheetsA11yScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val table = InterestSamples.dealt()
    private val pin = PinRequest(TableSamples.athletes.first(), pinned = true, notify = true)
    private val why = InterestSheetState(InterestSamples.rows, forYou = 8, wildcards = 2)
    private val wc =
        DeckPack(
            "soccer-wc2026",
            "World Cup 2026",
            listOf("Argentina", "Australia", "Côte d'Ivoire", "United States"),
        )
    private val deck = DeckOptions(DeckChoice(wc.packId, "Argentina"), listOf(wc))

    @Test
    fun pinSheetLight() = golden("pin_light", darkTheme = false) { PinSheet(it) }

    @Test
    fun pinSheetDark() = golden("pin_dark", darkTheme = true) { PinSheet(it) }

    @Test
    @Config(fontScale = 2f)
    fun pinSheetFontScale2() = golden("pin_font2", darkTheme = false) { PinSheet(it) }

    /** Notifications off for the app: the switch is off and disabled, with the way to the settings. */
    @Test
    fun pinSheetBlockedDark() {
        shadowOf(
            ApplicationProvider.getApplicationContext<Application>().getSystemService(NotificationManager::class.java),
        ).setNotificationsEnabled(false)
        golden("pin_blocked_dark", darkTheme = true) { PinSheet(it) }
    }

    @Test
    fun whySheetLight() = golden("why_light", darkTheme = false) { WhySheet(it) }

    @Test
    fun whySheetDark() = golden("why_dark", darkTheme = true) { WhySheet(it) }

    @Test
    @Config(fontScale = 2f)
    fun whySheetFontScale2() = golden("why_font2", darkTheme = true) { WhySheet(it) }

    @Test
    fun pinSheetTalkBackWalk() {
        show(darkTheme = true) { PinSheet(it) }
        val walk = composeTestRule.assertNamedTargets().record("pin_sheet")
        // The table under the sheet is hidden from TalkBack: the walk starts on the sheet.
        walk.assertReadsInOrder("pane: Erling Haaland is pinned", "Tell me when the stats change", "Save", "Unpin card")
        check(walk.none { it.text.contains("Megan Rapinoe") }) { "The table must be hidden under the sheet" }
    }

    @Test
    fun whySheetTalkBackWalk() {
        show(darkTheme = false) { WhySheet(it) }
        val walk = composeTestRule.assertNamedTargets().record("why_sheet")
        walk.assertReadsInOrder(
            "pane: Why these cards?",
            "Forward, position, 92%",
            "England, country, 71%",
            "8 for you",
            "Reset interests",
            "Done",
        )
        check(walk.none { it.text.contains("Megan Rapinoe") }) { "The table must be hidden under the sheet" }
    }

    @Test
    fun deckSheetTalkBackWalk() {
        show(darkTheme = true) { DeckSheet(it) }
        val walk = composeTestRule.assertNamedTargets().record("deck_sheet")
        walk.assertReadsInOrder(
            "pane: Choose a deck",
            "Featured",
            "World Cup 2026",
            "Team",
            "All teams",
            "Argentina",
            "Deal",
        )
        check(walk.none { it.text.contains("Megan Rapinoe") }) { "The table must be hidden under the sheet" }
    }

    @Test
    @Config(fontScale = 2f)
    fun deckSheetFontScale2TalkBackWalk() {
        show(darkTheme = true) { DeckSheet(it) }
        val walk = composeTestRule.assertNamedTargets().record("deck_sheet_font2")
        walk.assertReadsInOrder("pane: Choose a deck", "Featured", "World Cup 2026", "Deal")
    }

    @Composable
    private fun DeckSheet(content: @Composable () -> Unit) =
        DeckSheetHost(options = deck, onChoose = {}, onDismiss = {}, content = content)

    @Composable
    private fun PinSheet(content: @Composable () -> Unit) =
        PinSheetHost(request = pin, actions = PinSheetActions({ _, _, _ -> }, {}, {}), content = content)

    @Composable
    private fun WhySheet(content: @Composable () -> Unit) =
        InterestSheetHost(state = why, onReset = {}, onDismiss = {}, reduceMotion = true, content = content)

    @OptIn(ExperimentalCoilApi::class)
    private fun show(
        darkTheme: Boolean,
        sheet: @Composable (content: @Composable () -> Unit) -> Unit,
    ) {
        val image = TableSamples.photo().asImage()
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = darkTheme) {
                    sheet {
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
        composeTestRule.waitForIdle()
    }

    private fun golden(
        name: String,
        darkTheme: Boolean,
        sheet: @Composable (content: @Composable () -> Unit) -> Unit,
    ) {
        show(darkTheme, sheet)
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/a11y_sheet_$name.png")
    }
}
