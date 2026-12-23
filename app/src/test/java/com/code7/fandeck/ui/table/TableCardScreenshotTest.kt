package com.code7.fandeck.ui.table

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Photo
import com.code7.fandeck.data.model.PhotoFocus
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.code7.fandeck.ui.theme.TableTokens
import com.code7.fandeck.ui.theme.tableGradient
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class TableCardScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val withPhoto =
        athlete("Alex Example", "forward", "Norway").copy(
            // Never fetched: the preview handler below supplies the image.
            photo = Photo(url = "test://photo", pageUrl = "test://page", credit = "Test", licence = "CC0"),
        )
    private val noPhoto = athlete("Sunil Chhetri", "forward", "India")

    @Test
    fun photoLight() = render("photo_light", darkTheme = false) { TableCard(withPhoto, WIDTH) }

    @Test
    fun pinnedWithAlertsDescription() {
        composeTestRule.setContent {
            FanDeckTheme(darkTheme = false) {
                Row {
                    TableCard(noPhoto, WIDTH, pinned = true, alertsOn = true)
                    TableCard(noPhoto, WIDTH, pinned = true, alertsOn = false)
                }
            }
        }
        composeTestRule
            .onNodeWithContentDescription("Sunil Chhetri, forward, India, Soccer, pinned, alerts on")
            .assertExists()
        composeTestRule
            .onNodeWithContentDescription("Sunil Chhetri, forward, India, Soccer, pinned")
            .assertExists()
    }

    /** A photo with a focus low in the picture: the crop follows it (task 2116). */
    @Test
    fun focusLight() =
        render("focus_light", darkTheme = false) {
            TableCard(
                withPhoto.copy(photo = checkNotNull(withPhoto.photo).copy(focus = PhotoFocus(0.5f, 0.85f))),
                WIDTH,
            )
        }

    @Test
    fun photoDark() = render("photo_dark", darkTheme = true) { TableCard(withPhoto, WIDTH) }

    @Test
    fun noPhotoLight() = render("no_photo_light", darkTheme = false) { TableCard(noPhoto, WIDTH) }

    @Test
    fun noPhotoDark() = render("no_photo_dark", darkTheme = true) { TableCard(noPhoto, WIDTH) }

    @Test
    fun pinnedLight() = render("pinned_light", darkTheme = false) { TableCard(noPhoto, WIDTH, pinned = true) }

    @Test
    fun pinnedDark() = render("pinned_dark", darkTheme = true) { TableCard(noPhoto, WIDTH, pinned = true) }

    /** The bell beside the tags a pinned card can carry, and on the smallest card (task 2261). */
    @Test
    fun pinnedAlertsLight() = render("pinned_alerts_light", darkTheme = false) { AlertCards() }

    @Test
    fun pinnedAlertsDark() = render("pinned_alerts_dark", darkTheme = true) { AlertCards() }

    @Composable
    private fun AlertCards() {
        TableCard(sportCard("cricket"), WIDTH, pinned = true, alertsOn = true)
        TableCard(
            sportCard("american_football").copy(reviewed = false),
            WIDTH,
            pinned = true,
            alertsOn = true,
            badge = "+2 goals",
        )
        TableCard(noPhoto, 56.dp, pinned = true, alertsOn = true)
    }

    @Test
    fun wildcardLight() = render("wildcard_light", darkTheme = false) { TableCard(withPhoto, WIDTH, wildcard = true) }

    @Test
    fun wildcardDark() = render("wildcard_dark", darkTheme = true) { TableCard(withPhoto, WIDTH, wildcard = true) }

    @Test
    fun badgeLight() = render("badge_light", darkTheme = false) { TableCard(withPhoto, WIDTH, badge = "+2 goals") }

    @Test
    fun badgeDark() = render("badge_dark", darkTheme = true) { TableCard(withPhoto, WIDTH, badge = "+2 goals") }

    /** The back, and two sizes of a long name to show the two-line limit and the scaling. */
    @Test
    fun backAndSizes() =
        render("back_and_sizes", darkTheme = true) {
            val long = athlete("Maximiliano Alexander Featherstonehaugh Rodriguez", "attacking midfielder", "Argentina")
            TableCardBack(WIDTH)
            TableCard(long, WIDTH)
            TableCard(long, 56.dp, pinned = true)
        }

    @Test
    fun sportSoccerLight() = render("sport_soccer_light", darkTheme = false) { TableCard(sportCard("soccer"), WIDTH) }

    @Test
    fun sportSoccerDark() = render("sport_soccer_dark", darkTheme = true) { TableCard(sportCard("soccer"), WIDTH) }

    @Test
    fun sportSoccerLargeText() =
        render("sport_soccer_text_1_3", darkTheme = false) { TableCard(sportCard("soccer"), WIDTH, textScale = 1.3f) }

    @Test
    fun sportCricketLight() =
        render("sport_cricket_light", darkTheme = false) { TableCard(sportCard("cricket"), WIDTH) }

    @Test
    fun sportCricketDark() = render("sport_cricket_dark", darkTheme = true) { TableCard(sportCard("cricket"), WIDTH) }

    @Test
    fun sportCricketLargeText() =
        render("sport_cricket_text_1_3", darkTheme = false) { TableCard(sportCard("cricket"), WIDTH, textScale = 1.3f) }

    @Test
    fun sportBasketballLight() =
        render("sport_basketball_light", darkTheme = false) {
            TableCard(sportCard("basketball"), WIDTH)
        }

    @Test
    fun sportBasketballDark() =
        render("sport_basketball_dark", darkTheme = true) {
            TableCard(sportCard("basketball"), WIDTH)
        }

    @Test
    fun sportBasketballLargeText() =
        render(
            "sport_basketball_text_1_3",
            darkTheme = false,
        ) { TableCard(sportCard("basketball"), WIDTH, textScale = 1.3f) }

    @Test
    fun sportTennisLight() = render("sport_tennis_light", darkTheme = false) { TableCard(sportCard("tennis"), WIDTH) }

    @Test
    fun sportTennisDark() = render("sport_tennis_dark", darkTheme = true) { TableCard(sportCard("tennis"), WIDTH) }

    @Test
    fun sportTennisLargeText() =
        render("sport_tennis_text_1_3", darkTheme = false) { TableCard(sportCard("tennis"), WIDTH, textScale = 1.3f) }

    @Test
    fun sportBaseballLight() =
        render("sport_baseball_light", darkTheme = false) { TableCard(sportCard("baseball"), WIDTH) }

    @Test
    fun sportBaseballDark() =
        render("sport_baseball_dark", darkTheme = true) { TableCard(sportCard("baseball"), WIDTH) }

    @Test
    fun sportBaseballLargeText() =
        render(
            "sport_baseball_text_1_3",
            darkTheme = false,
        ) { TableCard(sportCard("baseball"), WIDTH, textScale = 1.3f) }

    @Test
    fun sportAmericanFootballLight() =
        render("sport_american_football_light", darkTheme = false) {
            TableCard(sportCard("american_football"), WIDTH)
        }

    @Test
    fun sportAmericanFootballDark() =
        render("sport_american_football_dark", darkTheme = true) {
            TableCard(sportCard("american_football"), WIDTH)
        }

    @Test
    fun sportAmericanFootballLargeText() =
        render("sport_american_football_text_1_3", darkTheme = false) {
            TableCard(sportCard("american_football"), WIDTH, textScale = 1.3f)
        }

    @Test
    fun sportWithWildcardUnreviewedAndBadge() =
        render("sport_cricket_tags", darkTheme = false) {
            TableCard(sportCard("cricket").copy(reviewed = false), WIDTH, wildcard = true, badge = "+2 runs")
        }

    @Test
    fun descriptionNamesTheSport() {
        composeTestRule.setContent { TableCard(sportCard("cricket"), WIDTH, pinned = true) }
        composeTestRule.onNodeWithContentDescription("Alex Example, forward, Norway, Cricket, pinned").assertExists()
    }

    @Test
    fun descriptionUsesLongNameForAmericanFootball() {
        composeTestRule.setContent { TableCard(sportCard("american_football"), WIDTH, pinned = true) }
        composeTestRule
            .onNodeWithContentDescription("Alex Example, forward, Norway, American football, pinned")
            .assertExists()
    }

    @Test
    fun descriptionListsPinnedWildcardAndBadge() {
        composeTestRule.setContent {
            TableCard(noPhoto, WIDTH, pinned = true, wildcard = true, badge = "+2 goals")
        }
        composeTestRule
            .onNodeWithContentDescription(
                "Sunil Chhetri, forward, India, Soccer, pinned, wildcard, +2 goals",
            ).assertExists()
    }

    @Test
    fun descriptionLeavesOutWhatIsMissing() {
        composeTestRule.setContent { TableCard(noPhoto.copy(positions = emptyList()), WIDTH) }
        composeTestRule.onNodeWithContentDescription("Sunil Chhetri, India, Soccer").assertExists()
    }

    @Test
    fun initialsUseFirstAndLastWord() {
        assertEquals("SC", initials("Sunil Chhetri"))
        assertEquals("KB", initials("kevin De  bruyne"))
        assertEquals("N", initials("Neymar"))
        assertEquals("", initials(" "))
    }

    private fun sportCard(sport: String) = withPhoto.copy(sport = sport)

    private fun athlete(
        name: String,
        position: String,
        country: String,
    ) = Athlete(
        id = "Q1",
        name = name,
        sport = "soccer",
        reviewed = true,
        positions = listOf(position),
        countries = listOf(country),
    )

    /** Three bands, so the golden shows which part of the photo the crop keeps. */
    private fun testPhoto(): Bitmap {
        val bitmap = Bitmap.createBitmap(200, 399, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint()
        listOf(android.graphics.Color.RED, android.graphics.Color.GRAY, android.graphics.Color.BLUE)
            .forEachIndexed { band, color ->
                paint.color = color
                canvas.drawRect(0f, band * 133f, 200f, (band + 1) * 133f, paint)
            }
        return bitmap
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun render(
        name: String,
        darkTheme: Boolean,
        cards: @Composable () -> Unit,
    ) {
        val image = testPhoto().asImage()
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = darkTheme) {
                    Row(
                        modifier =
                            Modifier
                                .testTag("table")
                                .tableGradient(TableTokens.surface(darkTheme))
                                .padding(20.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        cards()
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("table").captureRoboImage("src/test/screenshots/table_card_$name.png")
    }

    private companion object {
        val WIDTH = 98.dp
    }
}
