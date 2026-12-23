package com.code7.fandeck.ui.pin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The pin button in its three states, light and dark: outline, gold, and gold with the red bell. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class PinButtonScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun offLight() = golden("off_light", PinState.OFF, darkTheme = false)

    @Test
    fun offDark() = golden("off_dark", PinState.OFF, darkTheme = true)

    @Test
    fun alertsLight() = golden("alerts_light", PinState.ALERTS, darkTheme = false)

    @Test
    fun alertsDark() = golden("alerts_dark", PinState.ALERTS, darkTheme = true)

    @Test
    fun quietLight() = golden("quiet_light", PinState.QUIET, darkTheme = false)

    @Test
    fun quietDark() = golden("quiet_dark", PinState.QUIET, darkTheme = true)

    private fun golden(
        name: String,
        state: PinState,
        darkTheme: Boolean,
    ) {
        composeTestRule.setContent {
            FanDeckTheme(darkTheme = darkTheme) {
                Box(Modifier.background(MaterialTheme.colorScheme.background).padding(12.dp)) {
                    PinButton(state, onClick = {})
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/pin_button_$name.png")
    }
}
