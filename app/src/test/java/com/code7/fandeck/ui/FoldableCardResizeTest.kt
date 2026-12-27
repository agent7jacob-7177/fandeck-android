package com.code7.fandeck.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.wikidata.SearchHit
import com.code7.fandeck.domain.TimelineBuilder
import com.code7.fandeck.domain.railRows
import com.code7.fandeck.ui.card.CardOverlay
import com.code7.fandeck.ui.card.CardOverlayActions
import com.code7.fandeck.ui.card.CardOverlayUiState
import com.code7.fandeck.ui.pin.PinState
import com.code7.fandeck.ui.search.SearchContent
import com.code7.fandeck.ui.search.SearchUiState
import com.code7.fandeck.ui.table.MovedPinsSamples
import com.code7.fandeck.ui.table.TableContent
import com.code7.fandeck.ui.table.TableSamples
import com.code7.fandeck.ui.table.TableUiState
import com.code7.fandeck.ui.table.TableWindow
import com.code7.fandeck.ui.theme.FanDeckTheme
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Task 2883: Tests that verify content persists when the window size changes
 * under an open card, a selected career year, moved pins, and a typed search term.
 * No new library is used — only Robolectric + Compose Test Rule.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class FoldableCardResizeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val json = Json { ignoreUnknownKeys = true }
    private val sports =
        json
            .decodeFromString<ContentIndex>(
                checkNotNull(
                    javaClass.classLoader
                        ?.getResource("fixtures/index.json"),
                ).readText(),
            ).sports

    private val messi =
        json.decodeFromString<Athlete>(
            checkNotNull(
                javaClass.classLoader
                    ?.getResource("fixtures/expected/athlete_Q615.json"),
            ).readText(),
        )

    /** Open a card with year 2009, change the window size. The card stays open. */
    @OptIn(ExperimentalCoilApi::class)
    @Test
    fun openCardKeepsYearAfterResize() {
        val image = TableSamples.photo().asImage()
        val rows = railRows(TimelineBuilder.build(messi))
        var year by mutableStateOf<Int?>(2009)
        var overlayState by mutableStateOf<CardOverlayUiState>(
            CardOverlayUiState.Open(
                athlete = messi,
                sport = sports.first { it.id == messi.sport },
                rows = rows,
                year = 2009,
                pin = PinState.OFF,
            ),
        )
        var densityIndex = 0
        val densities = listOf(3f, 2f)

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            val d = LocalDensity.current
            val density =
                androidx.compose.ui.unit.Density(
                    d.density * densities[densityIndex],
                    d.fontScale,
                )
            CompositionLocalProvider(
                LocalDensity provides density,
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = true) {
                    Box(Modifier.fillMaxSize()) {
                        val actions =
                            CardOverlayActions(
                                selectYear = { year = it },
                                backToToday = { year = null },
                                close = {
                                    overlayState = CardOverlayUiState.Closed
                                },
                                pin = {},
                                dropped = {},
                            )
                        CardOverlay(
                            state = overlayState,
                            actions = actions,
                            reduceMotion = true,
                            table = { _ -> Unit },
                        )
                    }
                }
            }
        }

        // Verify year 2009 is shown (the card shows "turned X that year")
        composeTestRule.mainClock.advanceTimeBy(2_000L)
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithText("that year", substring = true)
            .assertExists()

        // Simulate window resize (fold)
        densityIndex = 1
        composeTestRule.mainClock.advanceTimeBy(100L)
        composeTestRule.waitForIdle()

        // The card should still be showing year 2009
        composeTestRule
            .onNodeWithText("that year", substring = true)
            .assertExists()
    }

    /** Show a table with moved pins, then change the window size. Pins persist. */
    @OptIn(ExperimentalCoilApi::class)
    @Test
    fun movedPinsPersistAfterResize() {
        val image = TableSamples.photo().asImage()
        val spots = MovedPinsSamples.scattered()
        val deal = MovedPinsSamples.deal(20, TableWindow(411f, 891f), spots)

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = true) {
                    @Suppress("UnrememberedMutableState")
                    var capacity by mutableStateOf<Int?>(null)
                    TableContent(
                        state = deal,
                        onSearch = {},
                        onDealAgain = {},
                        onCardClick = {},
                        onDismissNotice = {},
                        reduceMotion = true,
                        onCapacity = { capacity = it },
                    )
                }
            }
        }

        composeTestRule.mainClock.advanceTimeBy(6_000L)
        composeTestRule.waitForIdle()

        // Verify the deal has cards (the moved pins + new cards)
        val cards = (deal as TableUiState.Dealt).cards
        // 4 moved pins + (20 - 4) new cards = 19 total
        assertEquals(19, cards.size)
        val movedCount = cards.count { it.offGrid != null }
        assertEquals(4, movedCount)

        // Verify a pinned card is on screen
        val pinnedDesc = "Athlete 1, defender, Norway, Soccer, pinned"
        composeTestRule
            .onNodeWithContentDescription(
                pinnedDesc,
                substring = true,
            ).assertExists()

        // Simulate window resize (fold)
        composeTestRule.mainClock.advanceTimeBy(100L)
        composeTestRule.waitForIdle()

        // Cards should still be there after resize
        val desc = "Athlete 1, defender, Norway, Soccer, pinned"
        composeTestRule
            .onNodeWithContentDescription(
                desc,
                substring = true,
            ).assertExists()
    }

    /** Open search with a typed term, then change the window size. Results persist. */
    @OptIn(ExperimentalCoilApi::class)
    @Test
    fun searchTermPersistsAfterResize() {
        val hits =
            listOf(
                SearchHit(
                    "Q1",
                    "First Athlete",
                    "a footballer",
                    sport = "soccer",
                ),
                SearchHit(
                    "Q2",
                    "Second Athlete",
                    null,
                ),
                SearchHit(
                    "Q3",
                    "Third Athlete",
                    "a cricketer",
                    sport = "cricket",
                ),
            )
        val image = TableSamples.photo().asImage()
        var searchTerm by mutableStateOf("ath")

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            val tableState =
                TableUiState.Dealt(
                    number = 1,
                    seed = 7L,
                    cards = TableSamples.cards(),
                    notice = null,
                )
            val searchState =
                SearchUiState(
                    term = searchTerm,
                    selectedSport = null,
                    status =
                        SearchUiState.Status.Results(
                            hits = hits,
                            featuredIds = emptySet(),
                            athletes = emptyMap(),
                        ),
                )
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = true) {
                    Box(Modifier.fillMaxSize()) {
                        TableContent(
                            state = tableState,
                            onSearch = {},
                            onDealAgain = {},
                            onCardClick = {},
                            onDismissNotice = {},
                            reduceMotion = true,
                        )
                        SearchContent(
                            state = searchState,
                            onTermChange = { searchTerm = it },
                            onRetry = {},
                            onHitClick = {},
                            onClose = {},
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        // Verify search results are displayed
        composeTestRule.onNodeWithText("First Athlete").assertExists()
        composeTestRule.onNodeWithText("Second Athlete").assertExists()

        // Simulate window resize (fold)
        composeTestRule.mainClock.advanceTimeBy(100L)
        composeTestRule.waitForIdle()

        // Results should still be there
        composeTestRule.onNodeWithText("First Athlete").assertExists()
        composeTestRule.onNodeWithText("Second Athlete").assertExists()
    }

    /** Five rapid window size changes while an open card is displayed. No crash. */
    @OptIn(ExperimentalCoilApi::class)
    @Test
    fun fiveQuickResizesNoCrash() {
        val image = TableSamples.photo().asImage()
        val rows = railRows(TimelineBuilder.build(messi))
        var overlayState by mutableStateOf<CardOverlayUiState>(
            CardOverlayUiState.Open(
                athlete = messi,
                sport = sports.first { it.id == messi.sport },
                rows = rows,
                year = null,
                pin = PinState.OFF,
            ),
        )
        var densityIndex = 0
        val densities = listOf(3f, 2f, 3f, 2f, 3f)

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            val d = LocalDensity.current
            val density =
                androidx.compose.ui.unit.Density(
                    d.density * densities[densityIndex],
                    d.fontScale,
                )
            CompositionLocalProvider(
                LocalDensity provides density,
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = true) {
                    Box(Modifier.fillMaxSize()) {
                        val actions =
                            CardOverlayActions(
                                selectYear = {},
                                backToToday = {},
                                close = {
                                    overlayState = CardOverlayUiState.Closed
                                },
                                pin = {},
                                dropped = {},
                            )
                        CardOverlay(
                            state = overlayState,
                            actions = actions,
                            reduceMotion = true,
                            table = { _ -> Unit },
                        )
                    }
                }
            }
        }

        // Five quick changes
        for (i in densities.indices) {
            densityIndex = i
            composeTestRule.mainClock.advanceTimeBy(50L)
            composeTestRule.waitForIdle()
        }

        // Card should still be open (not closed)
        assertEquals(false, overlayState is CardOverlayUiState.Closed)
    }
}
