package com.code7.fandeck.ui.table

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.code7.fandeck.data.settings.DeckChoice
import com.code7.fandeck.domain.table.DeckGroup
import com.code7.fandeck.domain.table.DeckOptions
import com.code7.fandeck.domain.table.DeckPack
import com.code7.fandeck.domain.table.Decks
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The deck sheet, the overflow's "Choose deck" and the deck note (task 534). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class DeckSheetTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val wc = DeckPack("soccer-wc2026", "World Cup 2026", listOf("Argentina", "France"))

    private fun sheet(
        current: DeckChoice,
        calls: MutableList<String>,
    ) = composeTestRule.setContent {
        FanDeckTheme {
            DeckSheetHost(
                options = DeckOptions(current, listOf(wc)),
                onChoose = { calls += "choose $it" },
                onDismiss = { calls += "dismiss" },
            ) {}
        }
    }

    @Test
    fun pickingATeamAndDealingChoosesItAndCloses() {
        val calls = mutableListOf<String>()
        sheet(DeckChoice(), calls)
        composeTestRule.onNodeWithText("Featured").assertIsSelected()
        composeTestRule.onNodeWithText("World Cup 2026").performClick()
        composeTestRule.onNodeWithText("France").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Deal").performClick()
        assertEquals(listOf("choose ${DeckChoice("soccer-wc2026", "France")}", "dismiss"), calls)
    }

    @Test
    fun goingBackToFeaturedDropsTheTeam() {
        val calls = mutableListOf<String>()
        sheet(DeckChoice("soccer-wc2026", "Argentina"), calls)
        composeTestRule.onNodeWithText("Featured").performClick()
        composeTestRule.onNodeWithText("Deal").performClick()
        assertEquals(listOf("choose ${DeckChoice()}", "dismiss"), calls)
    }

    @Test
    fun dealingTheSameDeckOnlyCloses() {
        val calls = mutableListOf<String>()
        sheet(DeckChoice("soccer-wc2026"), calls)
        composeTestRule.onNodeWithText("All teams").performScrollTo().assertIsSelected()
        composeTestRule.onNodeWithText("Deal").performClick()
        assertEquals(listOf("dismiss"), calls)
    }

    private fun table(
        deck: (() -> Unit)?,
        label: DeckLabel? = null,
    ) = composeTestRule.setContent {
        FanDeckTheme {
            TableContent(
                state = TableUiState.Dealt(1, 7L, TableSamples.cards(), notice = null, deck = label),
                onSearch = {},
                onDealAgain = {},
                onCardClick = {},
                onDismissNotice = {},
                reduceMotion = true,
                interestActions = TableInterestActions(deck = deck),
            )
        }
    }

    @Test
    fun theOverflowOffersTheDeckChoiceOnlyWithADownloadedDeck() {
        var opened = 0
        table(deck = { opened++ })
        composeTestRule.onNodeWithContentDescription("More options").performClick()
        composeTestRule.onNodeWithText("Choose deck").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun noDownloadedDeckNoMenuItem() {
        table(deck = null)
        composeTestRule.onNodeWithContentDescription("More options").performClick()
        composeTestRule.onNodeWithText("Choose deck").assertDoesNotExist()
    }

    @Test
    fun theDeckNoteNamesTheDeckAndOpensTheChoice() {
        var opened = 0
        table(deck = { opened++ }, label = DeckLabel("World Cup 2026", "France"))
        composeTestRule.onNodeWithContentDescription("Deck: World Cup 2026 · France").performClick()
        assertEquals(1, opened)
    }

    private fun groupedOptions(current: DeckChoice = DeckChoice("cricket-stars")): DeckOptions {
        val soccerStars = DeckPack(Decks.SOCCER_FEATURED_ID, "", emptyList(), installed = true)
        val cricketStars = DeckPack("cricket-stars", "Cricket stars", emptyList(), installed = true)
        val ipl = DeckPack("cricket-ipl", "IPL 2027", emptyList(), installed = false)
        return DeckOptions(
            current = current,
            packs = listOf(soccerStars, wc, cricketStars, ipl),
            groups =
                listOf(
                    DeckGroup("soccer", listOf(soccerStars, wc)),
                    DeckGroup("cricket", listOf(cricketStars, ipl)),
                ),
        )
    }

    @Test
    fun groupedSheetShowsSportGroupsAndDownloadsUninstalledPackOnDeal() {
        val calls = mutableListOf<String>()
        composeTestRule.setContent {
            FanDeckTheme {
                DeckSheetHost(
                    options = groupedOptions(),
                    onChoose = { calls += "choose $it" },
                    onDismiss = { calls += "dismiss" },
                ) {}
            }
        }
        composeTestRule.onNodeWithText("All star players").assertIsDisplayed()
        composeTestRule.onNodeWithText("Soccer").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cricket").assertIsDisplayed()
        // Cricket starts expanded (holds current), Soccer starts collapsed.
        composeTestRule.onNodeWithText("Cricket stars").assertIsSelected()
        composeTestRule.onNodeWithText("IPL 2027").assertIsDisplayed()
        composeTestRule.onNodeWithText("Downloads when you deal it").assertIsDisplayed()
        composeTestRule.onNodeWithText("Soccer stars").assertDoesNotExist()

        // Expanding Soccer reveals Soccer stars and World Cup 2026.
        composeTestRule.onNodeWithTag("deck-group-soccer").performClick()
        composeTestRule.onNodeWithText("Soccer stars").assertIsDisplayed()

        // Picking an uninstalled league pack calls onChoose without dismissing immediately.
        composeTestRule.onNodeWithText("IPL 2027").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("deck-done-button").performClick()
        assertEquals(listOf("choose ${DeckChoice("cricket-ipl")}"), calls)
    }

    @Test
    fun downloadingDisablesDealAndFailureShowsRetryMessage() {
        val calls = mutableListOf<String>()
        val downloadState =
            androidx.compose.runtime.mutableStateOf<DeckDownloadState>(DeckDownloadState.Downloading("cricket-ipl"))
        composeTestRule.setContent {
            FanDeckTheme {
                DeckSheetHost(
                    options = groupedOptions(DeckChoice()),
                    onChoose = { calls += "choose $it" },
                    onDismiss = { calls += "dismiss" },
                    downloadState = downloadState.value,
                ) {}
            }
        }
        composeTestRule.onNodeWithTag("deck-downloading").assertIsDisplayed()
        composeTestRule.onNodeWithTag("deck-done-button").assertIsNotEnabled()

        downloadState.value = DeckDownloadState.Failed("cricket-ipl")
        composeTestRule.onNodeWithTag("deck-group-cricket").performClick()
        composeTestRule.onNodeWithText("IPL 2027").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("deck-download-error").assertIsDisplayed()
        composeTestRule.onNodeWithTag("deck-done-button").assertIsEnabled().performClick()
        assertEquals(listOf("choose ${DeckChoice("cricket-ipl")}"), calls)

        // Switching to an installed pack hides the error for the failed pack.
        composeTestRule.onNodeWithText("Cricket stars").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("deck-download-error").assertDoesNotExist()
    }
}
