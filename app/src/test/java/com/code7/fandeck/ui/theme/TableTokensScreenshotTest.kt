package com.code7.fandeck.ui.theme

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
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
class TableTokensScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun feltDark() = render("table_tokens_felt", darkTheme = true)

    @Test
    fun linenLight() = render("table_tokens_linen", darkTheme = false)

    @Test
    fun surfaceFollowsTheme() {
        assertEquals(TableTokens.Felt, TableTokens.surface(darkTheme = true))
        assertEquals(TableTokens.Linen, TableTokens.surface(darkTheme = false))
    }

    private fun render(
        name: String,
        darkTheme: Boolean,
    ) {
        composeTestRule.setContent {
            FanDeckTheme(darkTheme = darkTheme) {
                TableTokensSample(darkTheme = darkTheme, modifier = Modifier.size(width = 411.dp, height = 320.dp))
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
