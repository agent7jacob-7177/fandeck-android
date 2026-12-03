package com.code7.fandeck.ui.theme

import android.provider.Settings
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MotionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val resolver get() = ApplicationProvider.getApplicationContext<android.content.Context>().contentResolver

    @Test
    fun normalScalesKeepMotion() {
        assertFalse(
            isReduceMotion(animatorDurationScale = 1f, transitionAnimationScale = 1f, windowAnimationScale = 1f),
        )
        assertFalse(
            isReduceMotion(animatorDurationScale = 0.5f, transitionAnimationScale = 0.5f, windowAnimationScale = 0.5f),
        )
    }

    @Test
    fun animatorScaleZeroReducesMotion() {
        assertTrue(isReduceMotion(animatorDurationScale = 0f, transitionAnimationScale = 1f, windowAnimationScale = 1f))
    }

    @Test
    fun removeAnimationsReducesMotion() {
        assertTrue(isReduceMotion(animatorDurationScale = 1f, transitionAnimationScale = 0f, windowAnimationScale = 0f))
        assertTrue(isReduceMotion(animatorDurationScale = 0f, transitionAnimationScale = 0f, windowAnimationScale = 0f))
    }

    @Test
    fun oneWindowScaleAloneKeepsMotion() {
        assertFalse(
            isReduceMotion(animatorDurationScale = 1f, transitionAnimationScale = 0f, windowAnimationScale = 1f),
        )
        assertFalse(
            isReduceMotion(animatorDurationScale = 1f, transitionAnimationScale = 1f, windowAnimationScale = 0f),
        )
    }

    @Test
    fun missingSettingsKeepMotion() {
        assertFalse(readReduceMotion(resolver))
    }

    @Test
    fun readsSettingsGlobal() {
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        assertTrue(readReduceMotion(resolver))
    }

    @Test
    fun rememberReduceMotionFollowsSettingChanges() {
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        composeTestRule.setContent { Text(if (rememberReduceMotion()) "reduced" else "animated") }
        composeTestRule.onNodeWithText("animated").assertIsDisplayed()

        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("reduced").assertIsDisplayed()

        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("animated").assertIsDisplayed()
    }
}
