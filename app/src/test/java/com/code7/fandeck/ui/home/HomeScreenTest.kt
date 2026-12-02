package com.code7.fandeck.ui.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.R
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun showsAppNameAndComingSoon() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        composeTestRule.setContent { FanDeckTheme { HomeScreen() } }

        composeTestRule.onNodeWithText(context.getString(R.string.app_name)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.home_coming_soon)).assertIsDisplayed()
        composeTestRule.onNodeWithText("FanDeck").assertIsDisplayed()
        composeTestRule.onNodeWithText("Coming soon").assertIsDisplayed()
    }
}
