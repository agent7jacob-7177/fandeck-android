package com.code7.fandeck.ui.home

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class HomeScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun homeLight() = render("home_light", darkTheme = false)

    @Test
    fun homeDark() = render("home_dark", darkTheme = true)

    private fun render(
        name: String,
        darkTheme: Boolean,
    ) {
        composeTestRule.setContent { FanDeckTheme(darkTheme = darkTheme) { HomeScreen() } }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
