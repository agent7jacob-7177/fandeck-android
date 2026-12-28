package com.code7.fandeck.ui.search

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.wikidata.SearchHit
import com.code7.fandeck.ui.table.TableSamples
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
    fun resultsLight() =
        render(
            name = "search_results_light",
            darkTheme = false,
            fontScale = 1f,
            featuredIds = emptySet(),
        )

    @Test
    fun resultsDark() =
        render(
            name = "search_results_dark",
            darkTheme = true,
            fontScale = 1f,
            featuredIds = emptySet(),
        )

    @Test
    fun resultsFontScale2() =
        render(
            name = "search_results_font2",
            darkTheme = false,
            fontScale = 2f,
            featuredIds = emptySet(),
        )

    @Test
    fun resultsWithFeaturedLight() =
        render(
            name = "search_results_featured_light",
            darkTheme = false,
            fontScale = 1f,
            featuredIds = setOf("Q1", "Q2"),
        )

    @Test
    fun resultsWithFeaturedDark() =
        render(
            name = "search_results_featured_dark",
            darkTheme = true,
            fontScale = 1f,
            featuredIds = setOf("Q1", "Q2"),
        )

    /** Review 338: on a tablet the featured cards keep their size and tilt; they do not fill the screen. */
    @Test
    @Config(qualifiers = "sw800dp-w1280dp-h800dp-land-xhdpi")
    fun resultsWithFeaturedTablet() =
        render(
            name = "search_results_featured_tablet",
            darkTheme = true,
            fontScale = 1f,
            featuredIds = setOf("Q1"),
        )

    /** Task 2889: the 165 dp a flip phone's cover screen leaves above the keyboard. */
    @Test
    @Config(qualifiers = "w474dp-h165dp-xhdpi")
    fun resultsCompactLight() =
        render(
            name = "search_results_compact_light",
            darkTheme = false,
            fontScale = 1f,
            featuredIds = setOf("Q1", "Q2"),
            athletes = compactAthletes,
        )

    @Test
    @Config(qualifiers = "w474dp-h165dp-xhdpi")
    fun resultsCompactDark() =
        render(
            name = "search_results_compact_dark",
            darkTheme = true,
            fontScale = 1f,
            featuredIds = setOf("Q1", "Q2"),
            athletes = compactAthletes,
        )

    @Test
    fun resultsFilteredToCricket() =
        render(
            name = "search_results_filtered_cricket",
            darkTheme = true,
            fontScale = 1f,
            featuredIds = emptySet(),
            selectedSport = "cricket",
        )

    private val compactAthletes =
        mapOf(
            "Q1" to compactAthlete("Q1", "First Athlete", "soccer", "Argentina"),
            "Q2" to compactAthlete("Q2", "Second Athlete", "tennis", "Poland"),
        )

    private fun compactAthlete(
        id: String,
        name: String,
        sport: String,
        country: String,
    ) = Athlete(id = id, name = name, sport = sport, countries = listOf(country), reviewed = true)

    @OptIn(ExperimentalCoilApi::class)
    private fun render(
        name: String,
        darkTheme: Boolean,
        fontScale: Float,
        featuredIds: Set<String>,
        selectedSport: String? = null,
        athletes: Map<String, Athlete> = emptyMap(),
    ) {
        val hits =
            listOf(
                SearchHit("Q1", "First Athlete", "a footballer", sport = "soccer"),
                SearchHit("Q2", "Second Athlete", null),
                SearchHit("Q3", "Third Athlete", "a cricketer", sport = "cricket"),
            ).map { it.copy(pack = it.id in featuredIds) }
        val image = TableSamples.photo().asImage()
        composeTestRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale),
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = darkTheme) {
                    OverTable {
                        SearchContent(
                            SearchUiState(
                                term = "ath",
                                selectedSport = selectedSport,
                                status = SearchUiState.Status.Results(hits, featuredIds, athletes),
                            ),
                            {},
                            {},
                            {},
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
