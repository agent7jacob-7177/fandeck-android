package com.code7.fandeck

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
        composeRule.onNodeWithContentDescription(activity.getString(R.string.table_deal_again)).assertIsDisplayed()
    }
}
