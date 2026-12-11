package com.code7.fandeck.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.settings.DeckChoice
import com.code7.fandeck.domain.TimelineBuilder
import com.code7.fandeck.domain.railRows
import com.code7.fandeck.domain.table.DeckOptions
import com.code7.fandeck.domain.table.DeckPack
import com.code7.fandeck.ui.card.CardOverlay
import com.code7.fandeck.ui.card.CardOverlayActions
import com.code7.fandeck.ui.card.CardOverlayUiState
import com.code7.fandeck.ui.table.DeckSheetHost
import com.code7.fandeck.ui.table.InterestSamples
import com.code7.fandeck.ui.table.InterestSheetHost
import com.code7.fandeck.ui.table.InterestSheetState
import com.code7.fandeck.ui.table.PinRequest
import com.code7.fandeck.ui.table.PinSheetActions
import com.code7.fandeck.ui.table.PinSheetHost
import com.code7.fandeck.ui.table.TableContent
import com.code7.fandeck.ui.table.TableNotice
import com.code7.fandeck.ui.table.TableOverlayLink
import com.code7.fandeck.ui.table.TableSamples
import com.code7.fandeck.ui.table.TableUiState
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.serialization.json.Json
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PORTRAIT = "sw834dp-w834dp-h1194dp-port-mdpi"
private const val LANDSCAPE = "sw800dp-w1280dp-h800dp-land-mdpi"

/** Task 847: on a tablet or iPad the sheets, banner, tip and lifted card keep a readable width. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PORTRAIT)
class TabletScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun bannerAndTipPortrait() = banner("portrait")

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun bannerAndTipLandscape() = banner("landscape")

    @Test
    fun cardPortrait() = card("portrait")

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun cardLandscape() = card("landscape")

    @Test
    fun interestSheetPortrait() = interestSheet("portrait")

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun interestSheetLandscape() = interestSheet("landscape")

    @Test
    fun pinSheetPortrait() = pinSheet("portrait")

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun pinSheetLandscape() = pinSheet("landscape")

    @Test
    fun deckSheetPortrait() = deckSheet("portrait")

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun deckSheetLandscape() = deckSheet("landscape")

    private fun banner(size: String) =
        golden("banner_$size") { Table(InterestSamples.dealt().copy(notice = TableNotice.TIP)) }

    private fun interestSheet(size: String) =
        golden("interest_sheet_$size") {
            InterestSheetHost(
                state = InterestSheetState(InterestSamples.rows, forYou = 8, wildcards = 2),
                onReset = {},
                onDismiss = {},
                reduceMotion = true,
            ) { Table() }
        }

    private fun pinSheet(size: String) =
        golden("pin_sheet_$size") {
            val request = PinRequest(TableSamples.athletes.first(), pinned = false, notify = false)
            PinSheetHost(request = request, actions = PinSheetActions({ _, _, _ -> }, {}, {})) { Table() }
        }

    private fun deckSheet(size: String) =
        golden("deck_sheet_$size") {
            val pack = DeckPack("soccer-wc2026", "World Cup 2026", listOf("Argentina", "Brazil", "England"))
            val options = DeckOptions(DeckChoice(pack.packId, "Argentina"), listOf(pack))
            DeckSheetHost(options = options, onChoose = {}, onDismiss = {}) { Table() }
        }

    private fun card(size: String) {
        val json = Json { ignoreUnknownKeys = true }
        val sports = json.decodeFromString<ContentIndex>(fixture("index.json")).sports
        val messi: Athlete = json.decodeFromString(fixture("expected/athlete_Q615.json"))
        val state =
            CardOverlayUiState.Open(
                athlete = messi,
                sport = sports.first { it.id == messi.sport },
                rows = railRows(TimelineBuilder.build(messi)),
                year = null,
                pinned = false,
            )
        golden("card_$size") {
            CardOverlay(state = state, actions = CardOverlayActions({}, {}, {}, {}, {}), reduceMotion = false) {
                Table(overlay = TableOverlayLink(topBar = !it))
            }
        }
    }

    private fun fixture(path: String): String =
        checkNotNull(javaClass.classLoader?.getResource("fixtures/$path")).readText()

    @Composable
    private fun Table(
        state: TableUiState = TableUiState.Dealt(number = 1, seed = 7L, cards = TableSamples.cards(), notice = null),
        overlay: TableOverlayLink = TableOverlayLink(),
    ) = TableContent(
        state = state,
        onSearch = {},
        onDealAgain = {},
        onCardClick = {},
        onDismissNotice = {},
        reduceMotion = true,
        overlay = overlay,
    )

    @OptIn(ExperimentalCoilApi::class)
    private fun golden(
        name: String,
        content: @Composable () -> Unit,
    ) {
        val image = TableSamples.photo().asImage()
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = true, content = content)
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/tablet_$name.png")
    }
}
