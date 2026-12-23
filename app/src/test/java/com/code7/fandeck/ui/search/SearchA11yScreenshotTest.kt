package com.code7.fandeck.ui.search

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.wikidata.SearchHit
import com.code7.fandeck.ui.A11yChecks.assertNamedTargets
import com.code7.fandeck.ui.A11yChecks.assertReadsInOrder
import com.code7.fandeck.ui.A11yChecks.record
import com.code7.fandeck.ui.table.TableSamples
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * T18 for search (`main.html` screen 3) on the CI emulator's screen (320x640 mdpi): goldens in
 * light, dark and at font scale 2, the TalkBack walk, and holding a result card.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w320dp-h640dp-mdpi")
class SearchA11yScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val haaland = TableSamples.athletes[0]
    private val rapinoe = TableSamples.athletes[1]

    /** Two featured hits, whose cards come from the pack athletes, and a live one. */
    private val results =
        SearchUiState(
            term = "a",
            status =
                SearchUiState.Status.Results(
                    hits =
                        listOf(
                            SearchHit(haaland.id, haaland.name, "Norwegian footballer", sport = "soccer", pack = true),
                            SearchHit(
                                rapinoe.id,
                                rapinoe.name,
                                "American soccer player",
                                sport = "soccer",
                                pack = true,
                            ),
                            SearchHit("Q900", "Another Athlete", "a cricketer", sport = "cricket"),
                        ),
                    featuredIds = setOf(haaland.id, rapinoe.id),
                    athletes = mapOf(haaland.id to haaland, rapinoe.id to rapinoe),
                ),
        )

    @Test
    fun resultsLight() = golden("light", darkTheme = false)

    @Test
    fun resultsDark() = golden("dark", darkTheme = true)

    @Test
    @Config(fontScale = 2f)
    fun resultsFontScale2() = golden("font2", darkTheme = false)

    @Test
    fun talkBackWalk() {
        show(darkTheme = true)
        val walk = composeTestRule.assertNamedTargets().record("search")
        walk.assertReadsInOrder(
            "Close search",
            "Search athletes",
            "Clear search",
            "Sport",
            "All",
            "Soccer",
            "Featured · 2",
            // The card reads what the table's card reads: name, position, country.
            "Erling Haaland, forward, Norway, Soccer",
            "Megan Rapinoe, wing half, United States",
            "Live results",
            "Another Athlete",
        )
    }

    @Test
    @Config(fontScale = 2f)
    fun multiSportFontScale2TalkBackWalk() {
        val football =
            SearchHit(
                id = "Q901",
                label = "Patrick Mahomes",
                description = "American football quarterback",
                sport = "american_football",
            )
        val existing = results.status as SearchUiState.Status.Results
        val multi = results.copy(status = existing.copy(hits = existing.hits + football))
        show(darkTheme = false, state = multi)
        val walk = composeTestRule.assertNamedTargets().record("search_font2")
        walk.assertReadsInOrder(
            "Close search",
            "Search athletes",
            "Clear search",
            "Sport",
            "All",
            "Soccer",
            "Featured · 2",
            "Live results",
            "Cricket, Another Athlete",
            "American football, Patrick Mahomes",
        )
    }

    @Test
    fun holdingAResultCardAsksToPinIt() {
        val held = mutableListOf<Athlete>()
        show(darkTheme = true, onHold = { held += it })
        composeTestRule
            .onNodeWithContentDescription("Erling Haaland, forward, Norway, Soccer")
            .performTouchInput { longClick(durationMillis = 700L) }
        assertEquals(listOf(haaland), held)
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun show(
        darkTheme: Boolean,
        state: SearchUiState = results,
        onHold: (Athlete) -> Unit = {},
    ) {
        val image = TableSamples.photo().asImage()
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = darkTheme) {
                    OverTable { SearchContent(state, {}, {}, {}, onCardHold = onHold) }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun golden(
        name: String,
        darkTheme: Boolean,
    ) {
        show(darkTheme)
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/a11y_search_$name.png")
    }
}
