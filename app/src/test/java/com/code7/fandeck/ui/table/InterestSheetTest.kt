package com.code7.fandeck.ui.table

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.code7.fandeck.data.user.Interest
import com.code7.fandeck.data.user.InterestKind
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertEquals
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

    private fun table(
        state: TableUiState,
        actions: TableInterestActions = TableInterestActions(),
    ) = composeTestRule.setContent {
        FanDeckTheme {
            TableContent(
                state = state,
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
