package com.code7.fandeck.ui.card

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.domain.CardMarks
import com.code7.fandeck.domain.ChangeNote
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.table.TableSamples
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.code7.fandeck.ui.theme.TableTokens
import com.code7.fandeck.ui.theme.tableGradient
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Goldens for the signature under the card (CARD_FEEL section 5). The resting ones are with reduced
 * motion; the entrance ones are frames at a time after the lift.
 */
@OptIn(ExperimentalCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SignatureScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val shout = SignatureFixture.open(SignatureFixture.shout, id = "gold-shout")

    @Test
    fun shoutDark() = resting("shout_dark", shout)

    @Test
    fun shoutLight() = resting("shout_light", shout, darkTheme = false)

    @Test
    fun softDark() = resting("soft_dark", SignatureFixture.open(SignatureFixture.soft))

    @Test
    fun stompDark() = resting("stomp_dark", SignatureFixture.open(SignatureFixture.stomp))

    @Test
    fun withoutASound() = resting("no_sound", SignatureFixture.open(SignatureFixture.shout.copy(sound = null)))

    @Test
    fun newsInItsPlace() =
        resting("news_line", shout.copy(marks = CardMarks(offCard = listOf(ChangeNote.Team("Eastside Athletic")))))

    @Test
    fun yearFaceWithoutIt() = resting("year", SignatureFixture.open(SignatureFixture.shout, year = 2019))

    @Test
    @Config(qualifiers = "w474dp-h524dp-xhdpi")
    fun coverScreen() = resting("cover_474x524", shout)

    @Test
    @Config(qualifiers = "w750dp-h832dp-xhdpi")
    fun foldable() = resting("foldable_750x832", shout)

    @Test
    @Config(qualifiers = "w800dp-h1280dp-xhdpi")
    fun tablet() = resting("tablet_800x1280", shout)

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun landscape() = resting("landscape", shout)

    @Test
    @Config(fontScale = 1.3f)
    fun largeText() = resting("font13", shout)

    @Test
    @Config(fontScale = 2f)
    fun fontScale2() = resting("font2", shout)

    @Test
    @Config(qualifiers = "w800dp-h1280dp-xhdpi", fontScale = 1.3f)
    fun largeTextOnATablet() = resting("tablet_font13", shout)

    @Test
    fun shoutComingIn() = frame("entrance_shout_900", SignatureFixture.shout, 900)

    @Test
    fun softComingIn() = frame("entrance_soft_1600", SignatureFixture.soft, 1_600)

    @Test
    fun stompComingIn() = frame("entrance_stomp_900", SignatureFixture.stomp, 900)

    private fun resting(
        name: String,
        state: CardOverlayUiState.Open,
        darkTheme: Boolean = true,
    ) {
        show(state, darkTheme, reduceMotion = true, SignatureFeedback(audible = false))
        rule.mainClock.advanceTimeBy(2_000)
        capture(name)
    }

    private fun frame(
        name: String,
        signature: com.code7.fandeck.data.model.Signature,
        millis: Long,
    ) {
        show(SignatureFixture.open(signature, id = name), darkTheme = true, reduceMotion = false, SignatureFeedback())
        rule.mainClock.advanceTimeBy(millis)
        capture(name)
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("src/test/screenshots/signature_$name.png")
    }

    private fun show(
        state: CardOverlayUiState.Open,
        darkTheme: Boolean,
        reduceMotion: Boolean,
        feedback: SignatureFeedback,
    ) {
        val image = TableSamples.photo().asImage()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
                LocalCardFeedback provides feedback,
            ) {
                FanDeckTheme(darkTheme = darkTheme) {
                    CardOverlay(
                        state = state,
                        actions = CardOverlayActions({}, {}, {}, {}, {}),
                        reduceMotion = reduceMotion,
                        signature = state.athlete.signature,
                    ) { Box(Modifier.fillMaxSize().tableGradient(TableTokens.surface(darkTheme))) }
                }
            }
        }
    }
}
