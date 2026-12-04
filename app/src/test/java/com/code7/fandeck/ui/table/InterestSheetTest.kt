package com.code7.fandeck.ui.table

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.code7.fandeck.data.user.Interest
import com.code7.fandeck.data.user.InterestKind
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class InterestSheetTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val state = InterestSheetState(InterestSamples.rows, forYou = 8, wildcards = 2)

    @Test
    fun rowsAreTheStrongestFirstNamedAndScaledToTheTop() {
        val weights =
            listOf(
                Interest("soccer", InterestKind.SPORT, 4.0, 0),
                Interest("forward", InterestKind.POSITION, 8.0, 0),
                Interest("England", InterestKind.COUNTRY, 6.0, 0),
                Interest("A", InterestKind.TEAM, 2.0, 0),
                Interest("B", InterestKind.TEAM, 1.0, 0),
                Interest("C", InterestKind.TEAM, 0.5, 0),
            )
        val rows = interestRows(weights) { "Football" }
        assertEquals(listOf("Forward", "England", "Football", "A", "B"), rows.map { it.label })
        assertEquals(listOf(1f, 0.75f, 0.5f, 0.25f, 0.125f), rows.map { it.share })
    }

    @Test
    fun noWeightsMakeNoRows() {
        assertEquals(emptyList<InterestRow>(), interestRows(emptyList()) { null })
    }

    @Test
    fun resetClearsAndClosesAndDoneOnlyCloses() {
        val calls = mutableListOf<String>()
        composeTestRule.setContent {
            FanDeckTheme {
                InterestSheetHost(
                    state = state,
                    onReset = { calls += "reset" },
                    onDismiss = { calls += "dismiss" },
                    reduceMotion = true,
                ) {}
            }
        }
        composeTestRule.onNodeWithText("Done").performClick()
        assertEquals(listOf("dismiss"), calls)
        composeTestRule.onNodeWithText("Reset interests").performClick()
        assertEquals(listOf("dismiss", "reset", "dismiss"), calls)
    }

    @Test
    fun bannerShowsThreeChipsAndOpensTheSheet() {
        var why = 0
        composeTestRule.setContent {
            FanDeckTheme { DealtForYouBanner(InterestSamples.rows, wildcards = 2, onWhy = { why++ }) }
        }
        composeTestRule.onNodeWithText("Tottenham Hotspur F.C.").assertExists()
        composeTestRule.onNodeWithText("Soccer").assertDoesNotExist()
        composeTestRule.onNodeWithText("+2 wildcards").assertExists()
        composeTestRule.onNodeWithText("Why these?").performClick()
        assertEquals(1, why)
    }

    @Test
    fun overflowResetsInterests() {
        var resets = 0
        table(InterestSamples.dealt(), TableInterestActions(reset = { resets++ }))
        composeTestRule.onNodeWithContentDescription("More options").performClick()
        composeTestRule.onNodeWithText("Reset interests").performClick()
        assertEquals(1, resets)
    }

    @Test
    fun randomDealHasNoBannerAndNothingToReset() {
        table(InterestSamples.dealt().copy(personalised = false, interests = emptyList()))
        composeTestRule.onNodeWithText("Dealt for you").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("More options").performClick()
        composeTestRule.onNodeWithText("Reset interests").assertIsNotEnabled()
    }

    @Test
    fun theBannerHidesAndTheOverflowBringsItBack() {
        val calls = mutableListOf<String>()
        val actions =
            TableInterestActions(why = { calls += "why" }, hide = { calls += "hide" }, show = {
                calls +=
                    "show"
            })
        var state by mutableStateOf(InterestSamples.dealt())
        table({ state }, actions)
        composeTestRule.onNodeWithContentDescription("Hide Dealt for you").assertHasClickAction().performClick()
        assertEquals(listOf("hide"), calls)
        // While the banner shows, the overflow has nothing to bring back.
        composeTestRule.onNodeWithContentDescription("More options").performClick()
        composeTestRule.onNodeWithText("Show Dealt for you").assertDoesNotExist()
        composeTestRule.onNodeWithText("Why these cards?").performClick()
        assertEquals(listOf("hide", "why"), calls)

        state = state.copy(bannerHidden = true)
        composeTestRule.onNodeWithText("Dealt for you").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("More options").performClick()
        composeTestRule.onNodeWithText("Why these cards?").assertIsEnabled()
        composeTestRule.onNodeWithText("Show Dealt for you").performClick()
        assertEquals(listOf("hide", "why", "show"), calls)
    }

    @Test
    fun aHiddenBannerGivesItsRoomBackToTheCards() {
        var state by mutableStateOf(InterestSamples.dealt())
        table({ state })
        val first =
            TableSamples
                .cards()
                .first()
                .athlete.name
        val shown = composeTestRule.onNodeWithContentDescription(first, substring = true).getBoundsInRoot().top
        state = state.copy(bannerHidden = true)
        composeTestRule.waitForIdle()
        val hidden = composeTestRule.onNodeWithContentDescription(first, substring = true).getBoundsInRoot().top
        assertTrue("cards move up: $shown -> $hidden", hidden < shown)
    }

    private fun table(
        state: TableUiState,
        actions: TableInterestActions = TableInterestActions(),
    ) = table({ state }, actions)

    private fun table(
        state: () -> TableUiState,
        actions: TableInterestActions = TableInterestActions(),
    ) = composeTestRule.setContent {
        FanDeckTheme {
            TableContent(
                state = state(),
                onSearch = {},
                onDealAgain = {},
                onCardClick = {},
                onDismissNotice = {},
                reduceMotion = true,
                interestActions = actions,
            )
        }
    }
}
