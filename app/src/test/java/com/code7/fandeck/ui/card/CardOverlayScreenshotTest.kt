package com.code7.fandeck.ui.card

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
import com.code7.fandeck.domain.TimelineBuilder
import com.code7.fandeck.domain.railRows
import com.code7.fandeck.ui.pin.PinState
import com.code7.fandeck.ui.table.TableContent
import com.code7.fandeck.ui.table.TableOverlayLink
import com.code7.fandeck.ui.table.TableSamples
import com.code7.fandeck.ui.table.TableUiState
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Goldens for the lifted card at rest (`main.html` screens 5 and 6): Messi beside his career rail
 * over the dimmed table, on the front and turned to 2009, in dark and light.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class CardOverlayScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val json = Json { ignoreUnknownKeys = true }
    private val sports = json.decodeFromString<ContentIndex>(fixture("index.json")).sports
    private val messi: Athlete = json.decodeFromString(fixture("expected/athlete_Q615.json"))

    // The mockup's table: ten cards, with Messi up in the overlay.
    private val table = TableUiState.Dealt(number = 1, seed = 7L, cards = TableSamples.cards(), notice = null)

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
    fun cardAndRailDark() = golden("rail_dark", darkTheme = true, open(null))

    @Test
    fun cardAndRailLight() = golden("rail_light", darkTheme = false, open(null))

    @Test
    fun turnedTo2009Dark() = golden("2009_dark", darkTheme = true, open(2009))

    @Test
    fun turnedTo2009Light() = golden("2009_light", darkTheme = false, open(2009))

    @Test
    fun theDropKeyframes() {
        assertEquals(0f, dropTravel(0f), 1e-4f)
        assertEquals(1f, dropTravel(0.7f), 1e-4f)
        assertEquals(1f, dropAlpha(0.7f), 1e-4f)
        assertEquals(0f, dropAlpha(0.82f), 1e-4f)
        assertEquals(0f, dropAlpha(1f), 1e-4f)
    }

    @Test
    fun theLiftFitsTheScreen() {
        val geometry = OverlayGeometry(width = 1080f, height = 2340f, density = 3f)
        assertEquals(1.45f, geometry.lift.scale, 1e-4f)
        assertEquals(540f, geometry.lift.x, 1e-4f)
        // A short window: the card is scaled to fit, never below its rest size.
        assertEquals(1f, OverlayGeometry(width = 600f, height = 800f, density = 3f).lift.scale, 1e-4f)
        val rest = geometry.rest
        assertEquals((8f + 103f) * 3f, rest.x, 1e-4f)
        assertEquals((88f + 146f) * 3f, rest.y, 1e-4f)
        val spot =
            CardSpot(
                androidx.compose.ui.geometry
                    .Rect(30f, 60f, 330f, 485f),
                rotation = 6f,
            )
        val pose =
            geometry.pose(
                spot,
                areaOrigin =
                    androidx.compose.ui.geometry
                        .Offset(0f, 30f),
            )
        assertEquals(180f, pose.x, 1e-4f)
        assertEquals(242.5f, pose.y, 1e-4f)
        assertEquals(300f / (206f * 3f), pose.scale, 1e-4f)
        assertEquals(6f, pose.rotation, 1e-4f)
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun golden(
        name: String,
        darkTheme: Boolean,
        state: CardOverlayUiState,
    ) {
        val image = TableSamples.photo().asImage()
        val actions = CardOverlayActions({}, {}, {}, {}, {})
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = darkTheme) {
                    CardOverlay(state = state, actions = actions, reduceMotion = false) { covered ->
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
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/card_overlay_$name.png")
    }
}
