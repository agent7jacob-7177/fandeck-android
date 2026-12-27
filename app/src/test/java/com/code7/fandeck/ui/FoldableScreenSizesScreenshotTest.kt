package com.code7.fandeck.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.data.user.InterestKind
import com.code7.fandeck.data.wikidata.SearchHit
import com.code7.fandeck.domain.TimelineBuilder
import com.code7.fandeck.domain.railRows
import com.code7.fandeck.ui.card.CardOverlay
import com.code7.fandeck.ui.card.CardOverlayActions
import com.code7.fandeck.ui.card.CardOverlayUiState
import com.code7.fandeck.ui.pin.PinState
import com.code7.fandeck.ui.search.SearchContent
import com.code7.fandeck.ui.search.SearchUiState
import com.code7.fandeck.ui.settings.SportPicker
import com.code7.fandeck.ui.table.InterestRow
import com.code7.fandeck.ui.table.TableContent
import com.code7.fandeck.ui.table.TableNotice
import com.code7.fandeck.ui.table.TableSamples
import com.code7.fandeck.ui.table.TableUiState
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.serialization.json.Json
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Task 2883: Roborazzi goldens for foldable screen sizes.
 * Screenshots of the table, a new personal deal, an open card with a
 * career year, search results, and the sports picker at five dp sizes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class FoldableScreenSizesScreenshotTest {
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

    private val defaultDeal =
        TableUiState.Dealt(
            number = 1,
            seed = 7L,
            cards = TableSamples.cards(),
            notice = TableNotice.RANDOM_DEAL,
        )

    private val personalisedDeal =
        TableUiState.Dealt(
            number = 2,
            seed = 42L,
            cards = TableSamples.cards(),
            notice = TableNotice.TIP,
            personalised = true,
            interests =
                listOf(
                    InterestRow(
                        label = "Recent goals",
                        kind = InterestKind.TEAM,
                        share = 0.9f,
                    ),
                ),
            forYou = 8,
        )

    /** Render the table at one dp size. */
    @OptIn(ExperimentalCoilApi::class)
    private fun tableGolden(
        name: String,
        state: TableUiState,
    ) {
        val image = TableSamples.photo().asImage()
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = true) {
                    TableContent(
                        state = state,
                        onSearch = {},
                        onDealAgain = {},
                        onCardClick = {},
                        onDismissNotice = {},
                        reduceMotion = true,
                    )
                }
            }
        }
        composeTestRule.mainClock.advanceTimeBy(6_000L)
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/foldable_$name.png")
    }

    @Test
    @Config(qualifiers = "w316dp-h349dp-xhdpi")
    fun tableAt316x349() = tableGolden("table_316x349", defaultDeal)

    @Test
    @Config(qualifiers = "w474dp-h524dp-xhdpi")
    fun tableAt474x524() = tableGolden("table_474x524", defaultDeal)

    @Test
    @Config(qualifiers = "w360dp-h840dp-xhdpi")
    fun tableAt360x840() = tableGolden("table_360x840", defaultDeal)

    @Test
    @Config(qualifiers = "w466dp-h678dp-xhdpi")
    fun tableAt466x678() = tableGolden("table_466x678", defaultDeal)

    @Test
    @Config(qualifiers = "w951dp-h669dp-land-xhdpi")
    fun tableAt951x669() = tableGolden("table_951x669", defaultDeal)

    @Test
    @Config(qualifiers = "w316dp-h349dp-xhdpi")
    fun personalDealAt316x349() = tableGolden("personal_deal_316x349", personalisedDeal)

    @Test
    @Config(qualifiers = "w474dp-h524dp-xhdpi")
    fun personalDealAt474x524() = tableGolden("personal_deal_474x524", personalisedDeal)

    @Test
    @Config(qualifiers = "w360dp-h840dp-xhdpi")
    fun personalDealAt360x840() = tableGolden("personal_deal_360x840", personalisedDeal)

    @Test
    @Config(qualifiers = "w466dp-h678dp-xhdpi")
    fun personalDealAt466x678() = tableGolden("personal_deal_466x678", personalisedDeal)

    @Test
    @Config(qualifiers = "w951dp-h669dp-land-xhdpi")
    fun personalDealAt951x669() = tableGolden("personal_deal_951x669", personalisedDeal)

    /** Render an open card at one dp size. */
    @OptIn(ExperimentalCoilApi::class)
    private fun openCardGolden(
        name: String,
        year: Int?,
    ) {
        val image = TableSamples.photo().asImage()
        val rows = railRows(TimelineBuilder.build(messi))
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = true) {
                    val overlayState =
                        CardOverlayUiState.Open(
                            athlete = messi,
                            sport = sports.first { it.id == messi.sport },
                            rows = rows,
                            year = year,
                            pin = PinState.OFF,
                        )
                    val actions =
                        CardOverlayActions(
                            selectYear = {},
                            backToToday = {},
                            close = {},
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
        composeTestRule.mainClock.advanceTimeBy(3_000L)
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/foldable_$name.png")
    }

    @Test
    @Config(qualifiers = "w316dp-h349dp-xhdpi")
    fun openCardAt316x349_front() = openCardGolden("open_card_316x349_front", null)

    @Test
    @Config(qualifiers = "w474dp-h524dp-xhdpi")
    fun openCardAt474x524_front() = openCardGolden("open_card_474x524_front", null)

    @Test
    @Config(qualifiers = "w360dp-h840dp-xhdpi")
    fun openCardAt360x840_front() = openCardGolden("open_card_360x840_front", null)

    @Test
    @Config(qualifiers = "w466dp-h678dp-xhdpi")
    fun openCardAt466x678_front() = openCardGolden("open_card_466x678_front", null)

    @Test
    @Config(qualifiers = "w951dp-h669dp-land-xhdpi")
    fun openCardAt951x669_front() = openCardGolden("open_card_951x669_front", null)

    @Test
    @Config(qualifiers = "w316dp-h349dp-xhdpi")
    fun openCardAt316x349_year2009() = openCardGolden("open_card_316x349_2009", 2009)

    @Test
    @Config(qualifiers = "w474dp-h524dp-xhdpi")
    fun openCardAt474x524_year2009() = openCardGolden("open_card_474x524_2009", 2009)

    @Test
    @Config(qualifiers = "w360dp-h840dp-xhdpi")
    fun openCardAt360x840_year2009() = openCardGolden("open_card_360x840_2009", 2009)

    @Test
    @Config(qualifiers = "w466dp-h678dp-xhdpi")
    fun openCardAt466x678_year2009() = openCardGolden("open_card_466x678_2009", 2009)

    @Test
    @Config(qualifiers = "w951dp-h669dp-land-xhdpi")
    fun openCardAt951x669_year2009() = openCardGolden("open_card_951x669_2009", 2009)

    /** Render search results at one dp size. */
    @OptIn(ExperimentalCoilApi::class)
    private fun searchGolden(name: String) {
        val hits =
            listOf(
                SearchHit(
                    "Q1",
                    "First Athlete",
                    "a footballer",
                    sport = "soccer",
                ),
                SearchHit("Q2", "Second Athlete", null),
                SearchHit(
                    "Q3",
                    "Third Athlete",
                    "a cricketer",
                    sport = "cricket",
                ),
            )
        val image = TableSamples.photo().asImage()
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = true) {
                    Box {
                        TableContent(
                            state = defaultDeal,
                            onSearch = {},
                            onDealAgain = {},
                            onCardClick = {},
                            onDismissNotice = {},
                            reduceMotion = true,
                        )
                        SearchContent(
                            state =
                                SearchUiState(
                                    term = "ath",
                                    selectedSport = null,
                                    status =
                                        SearchUiState.Status.Results(
                                            hits = hits,
                                            featuredIds = emptySet(),
                                            athletes = emptyMap(),
                                        ),
                                ),
                            onTermChange = {},
                            onRetry = {},
                            onHitClick = {},
                            onClose = {},
                        )
                    }
                }
            }
        }
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/foldable_$name.png")
    }

    @Test
    @Config(qualifiers = "w316dp-h349dp-xhdpi")
    fun searchAt316x349() = searchGolden("search_316x349")

    @Test
    @Config(qualifiers = "w474dp-h524dp-xhdpi")
    fun searchAt474x524() = searchGolden("search_474x524")

    @Test
    @Config(qualifiers = "w360dp-h840dp-xhdpi")
    fun searchAt360x840() = searchGolden("search_360x840")

    @Test
    @Config(qualifiers = "w466dp-h678dp-xhdpi")
    fun searchAt466x678() = searchGolden("search_466x678")

    @Test
    @Config(qualifiers = "w951dp-h669dp-land-xhdpi")
    fun searchAt951x669() = searchGolden("search_951x669")

    /** Render the sports picker at one dp size. */
    @OptIn(ExperimentalCoilApi::class)
    private fun pickerGolden(name: String) {
        val image = TableSamples.photo().asImage()
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = true) {
                    SportPicker(Sports.ALL.toSet(), {}, {})
                }
            }
        }
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/foldable_$name.png")
    }

    @Test
    @Config(qualifiers = "w316dp-h349dp-xhdpi")
    fun pickerAt316x349() = pickerGolden("picker_316x349")

    @Test
    @Config(qualifiers = "w474dp-h524dp-xhdpi")
    fun pickerAt474x524() = pickerGolden("picker_474x524")

    @Test
    @Config(qualifiers = "w360dp-h840dp-xhdpi")
    fun pickerAt360x840() = pickerGolden("picker_360x840")

    @Test
    @Config(qualifiers = "w466dp-h678dp-xhdpi")
    fun pickerAt466x678() = pickerGolden("picker_466x678")

    @Test
    @Config(qualifiers = "w951dp-h669dp-land-xhdpi")
    fun pickerAt951x669() = pickerGolden("picker_951x669")
}
