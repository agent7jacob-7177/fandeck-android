package com.code7.fandeck.ui.profile

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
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
class ProfileScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun loadedLight() = render("profile_loaded_light", darkTheme = false, fontScale = 1f)

    @Test
    fun loadedDark() = render("profile_loaded_dark", darkTheme = true, fontScale = 1f)

    @Test
    fun loadedFontScale2() = render("profile_loaded_font2", darkTheme = false, fontScale = 2f)

    private fun render(
        name: String,
        darkTheme: Boolean,
        fontScale: Float,
    ) {
        composeTestRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                FanDeckTheme(darkTheme = darkTheme) {
                    ProfileContent(ProfileUiState.Loaded(sampleProfile(withPhoto = false)), {}, {})
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
