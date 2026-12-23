package com.code7.fandeck.ui.table

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.data.settings.DeckChoice
import com.code7.fandeck.domain.table.DeckGroup
import com.code7.fandeck.domain.table.DeckOptions
import com.code7.fandeck.domain.table.DeckPack
import com.code7.fandeck.domain.table.Decks
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Task 534: the deck choice, the deck note on the table, and the "Unreviewed" tag on a card. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class DeckScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val teams =
        listOf(
            "Argentina",
            "Australia",
            "Brazil",
            "Canada",
            "Côte d'Ivoire",
            "Curaçao",
            "England",
            "France",
            "Japan",
            "Mexico",
            "Morocco",
            "South Korea",
            "Spain",
            "United States",
        )
    private val wc = DeckPack("soccer-wc2026", "World Cup 2026", teams)

    @Test
    fun sheetTeamDark() = sheet("deck_sheet_team_dark", darkTheme = true, DeckChoice(wc.packId, "Argentina"))

    @Test
    fun sheetTeamLight() = sheet("deck_sheet_team_light", darkTheme = false, DeckChoice(wc.packId, "Argentina"))

    @Test
    fun sheetFeaturedDark() = sheet("deck_sheet_featured_dark", darkTheme = true, DeckChoice())

    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi", fontScale = 2f)
    fun sheetNarrowFont2Dark() = sheet("deck_sheet_320_font2_dark", darkTheme = true, DeckChoice(wc.packId))

    @Test
    fun sheetGroupedDark() = groupedSheet("deck_sheet_grouped_dark", darkTheme = true)

    @Test
    fun sheetGroupedLight() = groupedSheet("deck_sheet_grouped_light", darkTheme = false)

    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi", fontScale = 2f)
    fun sheetGroupedNarrowFont2Dark() = groupedSheet("deck_sheet_grouped_320_font2_dark", darkTheme = true)

    @Test
    fun sheetDownloadFailedDark() =
        groupedSheet(
            "deck_sheet_download_failed_dark",
            darkTheme = true,
            current = DeckChoice("cricket-ipl"),
            downloadState = DeckDownloadState.Failed("cricket-ipl"),
        )

    @Test
    fun tableDeckDark() = table("deck_table_dark", darkTheme = true)

    @Test
    fun tableDeckLight() = table("deck_table_light", darkTheme = false)

    /** The deck note and the offline note share the deck's band on the narrowest phone. */
    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi", fontScale = 2f)
    fun tableDeckNarrowFont2Dark() = table("deck_table_320_font2_dark", darkTheme = true, offline = true)

    /** Unreviewed alone, under Wildcard, and with a pin, on the card sizes the table uses. */
    @Test
    fun cardTags() =
        golden("deck_card_tags", darkTheme = true) {
            val (plain, wild, pinned) = unreviewedCards().map { it.athlete }
            Row(
                Modifier.background(MaterialTheme.colorScheme.background).padding(24.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                TableCard(plain, width = 120.dp)
                TableCard(wild, width = 120.dp, wildcard = true)
                TableCard(pinned, width = 82.dp, wildcard = true, pinned = true)
            }
        }

    private fun unreviewedCards(): List<TableCardUi> =
        TableSamples.cards(count = 3).map { it.copy(athlete = it.athlete.copy(reviewed = false)) }

    private fun sheet(
        name: String,
        darkTheme: Boolean,
        current: DeckChoice,
    ) = golden(name, darkTheme) {
        DeckSheetHost(options = DeckOptions(current, listOf(wc)), onChoose = {}, onDismiss = {}) {
            TableContent(
                state = TableUiState.Dealt(number = 1, seed = 7L, cards = TableSamples.cards(), notice = null),
                onSearch = {},
                onDealAgain = {},
                onCardClick = {},
                onDismissNotice = {},
                reduceMotion = true,
            )
        }
    }

    private fun groupedSheet(
        name: String,
        darkTheme: Boolean,
        current: DeckChoice = DeckChoice("cricket-stars"),
        downloadState: DeckDownloadState = DeckDownloadState.Idle,
    ) = golden(name, darkTheme) {
        val soccerStars = DeckPack(Decks.SOCCER_FEATURED_ID, "", emptyList())
        val epl = DeckPack("soccer-epl", "Premier League", listOf("Arsenal", "Liverpool"))
        val cricketStars = DeckPack("cricket-stars", "Cricket stars", emptyList())
        val ipl = DeckPack("cricket-ipl", "IPL 2027", emptyList(), installed = false)
        val nba = DeckPack("basketball-nba", "NBA 2026-27", emptyList(), installed = false)
        val tennis = DeckPack("tennis-stars", "Tennis stars", emptyList())
        val baseball = DeckPack("baseball-stars", "Baseball stars", emptyList())
        val football = DeckPack("american_football-stars", "Football stars", emptyList())
        val groups =
            listOf(
                DeckGroup("soccer", listOf(soccerStars, wc, epl)),
                DeckGroup("cricket", listOf(cricketStars, ipl)),
                DeckGroup("basketball", listOf(nba)),
                DeckGroup("tennis", listOf(tennis)),
                DeckGroup("baseball", listOf(baseball)),
                DeckGroup("american_football", listOf(football)),
            )
        val options = DeckOptions(current, groups.flatMap { it.packs }, groups)
        DeckSheetHost(options = options, onChoose = {}, onDismiss = {}, downloadState = downloadState) {
            TableContent(
                state = TableUiState.Dealt(number = 1, seed = 7L, cards = TableSamples.cards(), notice = null),
                onSearch = {},
                onDealAgain = {},
                onCardClick = {},
                onDismissNotice = {},
                reduceMotion = true,
            )
        }
    }

    private fun table(
        name: String,
        darkTheme: Boolean,
        offline: Boolean = false,
    ) = golden(name, darkTheme) {
        // A team deck: most cards unreviewed, one featured (reviewed) card, two wildcards.
        val cards =
            TableSamples.cards(wildcards = setOf("Q9", "Q10")).mapIndexed { i, card ->
                if (i == 0) card else card.copy(athlete = card.athlete.copy(reviewed = false))
            }
        TableContent(
            state =
                TableUiState.Dealt(
                    number = 1,
                    seed = 7L,
                    cards = cards,
                    notice = null,
                    deck = DeckLabel("World Cup 2026", "United States"),
                ),
            onSearch = {},
            onDealAgain = {},
            onCardClick = {},
            onDismissNotice = {},
            reduceMotion = true,
            interestActions = TableInterestActions(deck = {}),
            offline = offline,
        )
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun golden(
        name: String,
        darkTheme: Boolean,
        content: @Composable () -> Unit,
    ) {
        val image = TableSamples.photo().asImage()
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = darkTheme) { content() }
            }
        }
        composeTestRule.mainClock.advanceTimeBy(SETTLED)
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private companion object {
        const val SETTLED = 2_000L
    }
}
