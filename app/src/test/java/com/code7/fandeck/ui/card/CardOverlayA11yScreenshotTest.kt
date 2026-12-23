package com.code7.fandeck.ui.card

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.domain.TimelineBuilder
import com.code7.fandeck.domain.railRows
import com.code7.fandeck.ui.A11yChecks.assertNamedTargets
import com.code7.fandeck.ui.A11yChecks.assertReadsInOrder
import com.code7.fandeck.ui.A11yChecks.record
import com.code7.fandeck.ui.pin.PinState
import com.code7.fandeck.ui.table.TableContent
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

/**
 * T18 for the lifted card (`main.html` screens 4 to 6) on the CI emulator's screen (320x640
 * mdpi): goldens in light, dark, at font scale 2 (the readable faces) and with reduce motion, the
 * TalkBack walk, and the year face's "+n more".
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w320dp-h640dp-mdpi")
class CardOverlayA11yScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val json = Json { ignoreUnknownKeys = true }
    private val sports = json.decodeFromString<ContentIndex>(fixture("index.json")).sports
    private val multiSports = json.decodeFromString<ContentIndex>(fixture("multi_sport/index_example.json")).sports
    private val messi: Athlete = json.decodeFromString(fixture("expected/athlete_Q615.json"))
    private val kohli: Athlete = json.decodeFromString(fixture("multi_sport/cricket.json"))
    private val alcaraz: Athlete = json.decodeFromString(fixture("multi_sport/tennis.json"))
    private val table = TableUiState.Dealt(number = 1, seed = 7L, cards = TableSamples.cards(), notice = null)
    private var state by mutableStateOf<CardOverlayUiState>(CardOverlayUiState.Closed)

    private fun fixture(path: String): String =
        checkNotNull(javaClass.classLoader?.getResource("fixtures/$path")).readText()

    private fun open(year: Int?) =
        CardOverlayUiState.Open(
            athlete = messi,
            sport = sports.first { it.id == messi.sport },
            rows = railRows(TimelineBuilder.build(messi)),
            year = year,
            pin = PinState.OFF,
        )

    @Test
    fun railLight() = golden("rail_light", darkTheme = false, open(null))

    @Test
    fun railDark() = golden("rail_dark", darkTheme = true, open(null))

    @Test
    fun turnedTo2009Light() = golden("2009_light", darkTheme = false, open(2009))

    @Test
    fun turnedTo2009Dark() = golden("2009_dark", darkTheme = true, open(2009))

    /** "+10 more" shows every award of 2009, scrolling inside the card. */
    @Test
    fun allAwardsOf2009() =
        golden("2009_all_awards", darkTheme = true, open(2009)) {
            composeTestRule.onNodeWithText("+10 more").performClick()
            composeTestRule.onNodeWithText("Show fewer").assertExists()
        }

    /** Large text: the card shows its readable front, in text that follows the font scale. */
    @Test
    @Config(fontScale = 2f)
    fun frontFontScale2() = golden("front_font2", darkTheme = true, open(null))

    @Test
    @Config(fontScale = 2f)
    fun turnedTo2009FontScale2() = golden("2009_font2", darkTheme = false, open(2009))

    /** Reduce motion: the card fades in beside the rail, with no lift or slide. */
    @Test
    fun reduceMotion() = golden("reduce_motion", darkTheme = true, open(2009), reduceMotion = true)

    @Test
    fun talkBackWalkOnTheFront() {
        show(darkTheme = true, open(null))
        val walk = composeTestRule.assertNamedTargets().record("overlay_front")
        walk.assertReadsInOrder(
            "Close card",
            "Not pinned. Pin with alerts",
            "Photo: Bryan Berlin",
            "CC BY-SA 4.0",
            "Soccer",
            "LIONEL MESSI",
            "Appearances in league and international matches 858: League 650, Country 208",
            "Now · Inter Miami CF",
            "Tap a year",
            "CAREER",
            // Most recent year first (task 417), so TalkBack walks the rail as it is drawn.
            "2009",
            "2003",
        )
    }

    @Test
    fun talkBackWalkOnAYear() {
        show(darkTheme = true, open(2009))
        val walk = composeTestRule.assertNamedTargets().record("overlay_2009")
        walk.assertReadsInOrder(
            "Close card",
            "Not pinned. Pin with alerts",
            "2009",
            "FC Barcelona",
            "520, APPEARANCES",
            "+10 more",
            "CAREER",
            "Back to today",
        )
    }

    @Test
    @Config(fontScale = 2f)
    fun talkBackWalkAtFontScale2() {
        show(darkTheme = true, open(2009))
        val walk = composeTestRule.assertNamedTargets().record("overlay_2009_font2")
        // The readable face lists every award: no "+n more" to open.
        walk.assertReadsInOrder("Close card", "2009", "Lionel Messi", "FC Barcelona", "Awards in 2009: 15", "CAREER")
    }

    @Test
    fun multiSportFrontTalkBackWalk() {
        val state =
            CardOverlayUiState.Open(
                athlete = kohli,
                sport = multiSports.first { it.id == kohli.sport },
                rows = railRows(TimelineBuilder.build(kohli)),
                year = null,
                pin = PinState.OFF,
            )
        show(darkTheme = true, state)
        val walk = composeTestRule.assertNamedTargets().record("overlay_cricket")
        walk.assertReadsInOrder(
            "Close card",
            "Not pinned. Pin with alerts",
            "Cricket",
            "VIRAT KOHLI",
            "Runs: 28,867 · Test 9,230 · ODI 15,449 · T20I 4,188",
            "Hundreds: 88",
            "Matches: 573",
            "ODI average: 58.74",
            "Now · Royal Challengers Bengaluru",
            "Internationals · 14 Dec 2026",
            "CAREER",
        )
    }

    @Test
    @Config(fontScale = 2f)
    fun multiSportFrontFontScale2TalkBackWalk() {
        val state =
            CardOverlayUiState.Open(
                athlete = alcaraz,
                sport = multiSports.first { it.id == alcaraz.sport },
                rows = railRows(TimelineBuilder.build(alcaraz)),
                year = null,
                pin = PinState.OFF,
            )
        show(darkTheme = true, state)
        val walk = composeTestRule.assertNamedTargets().record("overlay_tennis_font2")
        walk.assertReadsInOrder(
            "Close card",
            "Not pinned. Pin with alerts",
            "Tennis",
            "Carlos Alcaraz",
            "7 Grand Slam titles: Australian 1, French 2, Wimbledon 2, US 2",
            "Singles titles: 30",
            "Won–lost: 329–70",
            "Best rank: No. 1",
            "World No. 3, 9 Nov 2026",
            "Singles · 14 Dec 2026",
            "CAREER",
        )
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun show(
        darkTheme: Boolean,
        open: CardOverlayUiState,
        reduceMotion: Boolean = false,
    ) {
        state = open
        val image = TableSamples.photo().asImage()
        val actions = CardOverlayActions({}, {}, {}, {}, {})
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = darkTheme) {
                    CardOverlay(state = state, actions = actions, reduceMotion = reduceMotion) { covered ->
                        TableContent(
                            state = table,
                            onSearch = {},
                            onDealAgain = {},
                            onCardClick = {},
                            onDismissNotice = {},
                            reduceMotion = true,
                            overlay = TableOverlayLink(topBar = !covered),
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
        open: CardOverlayUiState,
        reduceMotion: Boolean = false,
        act: () -> Unit = {},
    ) {
        show(darkTheme, open, reduceMotion)
        act()
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/a11y_overlay_$name.png")
    }
}
