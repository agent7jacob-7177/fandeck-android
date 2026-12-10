package com.code7.fandeck

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.table_deal_again
import com.code7.fandeck.resources.table_empty
import com.code7.fandeck.resources.table_search
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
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
        // The UI's strings are Compose resources in :shared (no longer R.string).
        val search = runBlocking { getString(Res.string.table_search) }
        composeRule.onNodeWithContentDescription(search).assertIsDisplayed()
        // The shipped pack may be empty: then the table shows its empty state instead of the deck (agent07 fix).
        val deck = runBlocking { getString(Res.string.table_deal_again) }
        val empty = runBlocking { getString(Res.string.table_empty) }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithContentDescription(deck).fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithText(empty).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
