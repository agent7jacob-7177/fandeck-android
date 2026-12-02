package com.code7.fandeck.ui.search

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.code7.fandeck.data.wikidata.SearchHit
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
class SearchScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun resultsLight() = render("search_results_light", darkTheme = false, fontScale = 1f)

    @Test
    fun resultsDark() = render("search_results_dark", darkTheme = true, fontScale = 1f)

    @Test
    fun resultsFontScale2() = render("search_results_font2", darkTheme = false, fontScale = 2f)

    private fun render(
        name: String,
        darkTheme: Boolean,
        fontScale: Float,
    ) {
        composeTestRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                FanDeckTheme(darkTheme = darkTheme) {
                    SearchContent(
                        SearchUiState(
                            "ath",
                            SearchUiState.Status.Results(
                                listOf(
                                    SearchHit("Q1", "First Athlete", "a footballer"),
                                    SearchHit("Q2", "Second Athlete", null),
                                ),
                            ),
                        ),
                        {},
                        {},
                        {},
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
