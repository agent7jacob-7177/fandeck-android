package com.code7.fandeck

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Launches the app on a device or emulator and checks the card table (Home) is shown. */
@RunWith(AndroidJUnit4::class)
class SmokeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeShowsTheTable() {
        val activity = composeRule.activity
        composeRule.onNodeWithContentDescription(activity.getString(R.string.table_search)).assertIsDisplayed()
        // The shipped pack may be empty: then the table shows its empty state instead of the deck (agent07 fix).
        val deck = activity.getString(R.string.table_deal_again)
        val empty = activity.getString(R.string.table_empty)
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithContentDescription(deck).fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithText(empty).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
