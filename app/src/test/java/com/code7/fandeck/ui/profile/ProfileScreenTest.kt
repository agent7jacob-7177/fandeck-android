package com.code7.fandeck.ui.profile

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.R
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProfileScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun show(
        state: ProfileUiState,
        onRetry: () -> Unit = {},
        onBack: () -> Unit = {},
    ) = rule.setContent { FanDeckTheme { ProfileContent(state, onRetry, onBack) } }

    private fun count(text: String) = rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().size

    @Test
    fun `photo shows credit and licence directly`() {
        show(ProfileUiState.Loaded(sampleProfile()))
        rule
            .onNodeWithText(context.getString(R.string.profile_photo_credit, "Sample Author", "CC BY-SA 4.0"))
            .assertIsDisplayed()
        rule
            .onNodeWithContentDescription(context.getString(R.string.profile_photo_description, "Sample Athlete"))
            .assertExists()
    }

    @Test
    fun `no photo means no photo section`() {
        show(ProfileUiState.Loaded(sampleProfile(withPhoto = false)))
        rule.onNodeWithText("Sample Athlete").assertIsDisplayed()
        assertEquals(0, count("Sample Author"))
        assertEquals(0, count("CC BY-SA"))
        assertEquals(
            0,
            rule
                .onAllNodes(
                    hasText(context.getString(R.string.profile_photo_description, "Sample Athlete")),
                ).fetchSemanticsNodes()
                .size,
        )
    }

    @Test
    fun `filled sections are shown`() {
        show(ProfileUiState.Loaded(sampleProfile()))
        listOf(
            R.string.profile_intro_heading,
            R.string.profile_teams_heading,
            R.string.profile_stats_heading,
            R.string.profile_awards_heading,
            R.string.profile_timeline_heading,
        ).forEach { rule.onNodeWithText(context.getString(it)).performScrollTo().assertIsDisplayed() }
        rule.onNodeWithText("2023–", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(context.getString(R.string.profile_stat_line, "Apps", 778)).performScrollTo()
        rule.onNodeWithText("1987-06-24: Born in Sample Town").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `empty sections are absent`() {
        show(ProfileUiState.Loaded(emptyProfile()))
        rule.onNodeWithText("Bare Athlete").assertIsDisplayed()
        listOf(
            R.string.profile_intro_heading,
            R.string.profile_teams_heading,
            R.string.profile_stats_heading,
            R.string.profile_awards_heading,
            R.string.profile_timeline_heading,
        ).forEach { assertEquals(0, count(context.getString(it))) }
    }

    @Test
    fun `loading shows progress text`() {
        show(ProfileUiState.Loading)
        rule.onNodeWithText(context.getString(R.string.profile_loading)).assertIsDisplayed()
    }

    @Test
    fun `error shows message and retry`() {
        var retries = 0
        show(ProfileUiState.Error(notFound = false), onRetry = { retries++ })
        rule.onNodeWithText(context.getString(R.string.profile_error)).assertIsDisplayed()
        rule.onNodeWithText(context.getString(R.string.profile_retry)).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun `not found has its own message`() {
        show(ProfileUiState.Error(notFound = true))
        rule.onNodeWithText(context.getString(R.string.profile_not_found)).assertIsDisplayed()
    }

    @Test
    fun `back button calls back`() {
        var backs = 0
        show(ProfileUiState.Loading, onBack = { backs++ })
        rule.onNodeWithContentDescription(context.getString(R.string.profile_back)).performClick()
        assertEquals(1, backs)
    }
}
