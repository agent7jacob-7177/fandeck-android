package com.code7.fandeck.ui.card

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.user.RecordedChange
import com.code7.fandeck.domain.TimelineBuilder
import com.code7.fandeck.domain.cardMarks
import com.code7.fandeck.domain.railRows
import com.code7.fandeck.ui.pin.PinState
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.code7.fandeck.ui.theme.TableTokens
import com.code7.fandeck.ui.theme.tableGradient
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.serialization.json.Json
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What an open card marks for the changes of an alert (CARD_FEEL section 3): one number and one
 * timeline row, in light and dark and at font scale 2. The glow is off (reduced motion), so the
 * pictures do not depend on the animation clock.
 */
@OptIn(ExperimentalCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ChangeMarksScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val json = Json { ignoreUnknownKeys = true }
    private val multi = json.decodeFromString<ContentIndex>(fixture("multi_sport/index_example.json")).sports
    private val kohli: Athlete = json.decodeFromString(fixture("multi_sport/cricket.json"))
    private val messi: Athlete = json.decodeFromString(fixture("expected/athlete_Q615.json"))

    private fun fixture(path: String): String =
        checkNotNull(javaClass.classLoader?.getResource("fixtures/$path")).readText()

    private val kohliMarks by lazy {
        val entries = TimelineBuilder.build(kohli)
        cardMarks(
            kohli,
            multi.first { it.id == kohli.sport },
            entries,
            railRows(entries),
            listOf(
                RecordedChange(
                    RecordedChange.KIND_CAREER,
                    1L,
                    scope = "ODI",
                    key = "runs",
                    old = "15448",
                    new = "15449",
                ),
            ),
        )
    }

    private val messiRows = railRows(TimelineBuilder.build(messi))

    @Test
    fun markedNumberLight() = number("marked_number_light", darkTheme = false)

    @Test
    fun markedNumberDark() = number("marked_number_dark", darkTheme = true)

    @Test
    @Config(fontScale = 2f)
    fun markedNumberFont2() = number("marked_number_font2", darkTheme = false)

    @Test
    fun markedRowLight() = row("marked_row_light", darkTheme = false)

    @Test
    fun markedRowDark() = row("marked_row_dark", darkTheme = true)

    @Test
    @Config(fontScale = 2f)
    fun markedRowFont2() = row("marked_row_font2", darkTheme = true)

    @Test
    fun newsLineLight() = news("news_line_light", darkTheme = false)

    @Test
    fun newsLineDark() = news("news_line_dark", darkTheme = true)

    @Test
    @Config(fontScale = 2f)
    fun newsLineFont2() = news("news_line_font2", darkTheme = true)

    /** The whole overlay: a goal and a club that the pack's card does not have yet (task 2267). */
    private fun news(
        name: String,
        darkTheme: Boolean,
    ) {
        val soccer = json.decodeFromString<ContentIndex>(fixture("index.json")).sports.first { it.id == "soccer" }
        val entries = TimelineBuilder.build(messi)
        val changes =
            listOf(
                RecordedChange(
                    RecordedChange.KIND_STAT,
                    1L,
                    team = "Inter Miami CF",
                    key = "goals",
                    old = "68",
                    new = "69",
                ),
            )
        val open =
            CardOverlayUiState.Open(
                messi,
                soccer,
                messiRows,
                year = null,
                pin = PinState.ALERTS,
                marks = cardMarks(messi, soccer, entries, messiRows, changes),
            )
        golden(name, darkTheme) {
            CardOverlay(open, CardOverlayActions({}, {}, {}, {}, {}), reduceMotion = true) { Box(Modifier) }
        }
    }

    private fun number(
        name: String,
        darkTheme: Boolean,
    ) = golden(name, darkTheme) {
        BigCard(kohli, multi.first { it.id == kohli.sport }, null, reduceMotion = true, marks = kohliMarks)
    }

    private fun row(
        name: String,
        darkTheme: Boolean,
    ) = golden(name, darkTheme) {
        Box(Modifier.background(MaterialTheme.colorScheme.background).padding(8.dp)) {
            CareerRail(
                messiRows,
                null,
                {},
                Modifier.size(220.dp, 420.dp),
                markedYears = listOf(2009),
            )
        }
    }

    private fun golden(
        name: String,
        darkTheme: Boolean,
        content: @Composable () -> Unit,
    ) {
        val image =
            android.graphics.Bitmap
                .createBitmap(200, 300, android.graphics.Bitmap.Config.ARGB_8888)
                .asImage()
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = darkTheme) {
                    Box(
                        Modifier
                            .testTag("table")
                            .tableGradient(TableTokens.surface(darkTheme))
                            .padding(24.dp),
                    ) {
                        content()
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("table").captureRoboImage("src/test/screenshots/change_marks_$name.png")
    }
}
