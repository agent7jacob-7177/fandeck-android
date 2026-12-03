package com.code7.fandeck.ui.table

import android.Manifest
import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val DENIED =
    "Alerts stay off because FanDeck may not send notifications. " +
        "You can still pin the card, and allow notifications in system settings."

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class PinSheetTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val athlete = TableSamples.athletes.first()
    private val asked = mutableListOf<String>()
    private val pinned = mutableListOf<Boolean>()
    private val unpinned = mutableListOf<String>()
    private var request by mutableStateOf<PinRequest?>(null)
    private var answer = true
    private var full = false

    /** Answers the permission request at once with [answer], as the system dialog would. */
    private val registry =
        object : ActivityResultRegistryOwner {
            override val activityResultRegistry =
                object : ActivityResultRegistry() {
                    override fun <I, O> onLaunch(
                        requestCode: Int,
                        contract: ActivityResultContract<I, O>,
                        input: I,
                        options: ActivityOptionsCompat?,
                    ) {
                        asked += input as String
                        dispatchResult(requestCode, answer)
                    }
                }
        }

    private fun show(
        isPinned: Boolean = false,
        notify: Boolean = false,
    ) {
        request = PinRequest(athlete, isPinned, notify)
        val actions =
            PinSheetActions(
                pin = { _, alerts, onFull -> if (full) onFull() else pinned += alerts },
                unpin = { unpinned += it },
                dismiss = { request = null },
            )
        composeTestRule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides registry) {
                FanDeckTheme(darkTheme = true) { PinSheetHost(request = request, actions = actions) {} }
            }
        }
    }

    private fun alerts() = composeTestRule.onNode(isToggleable())

    private fun click(text: String) = composeTestRule.onNodeWithText(text).performClick()

    @Test
    fun `alerts are off by default and pinning asks for nothing`() {
        show()
        alerts().assertIsOff()
        click("Pin to table")
        assertEquals(listOf(false), pinned)
        assertEquals(emptyList<String>(), asked)
        composeTestRule.onNodeWithText("Pin to table").assertDoesNotExist()
    }

    @Test
    fun `granted permission turns alerts on`() {
        show()
        alerts().performClick()
        alerts().assertIsOn()
        assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), asked)
        composeTestRule.onNodeWithText(DENIED).assertDoesNotExist()
        click("Pin to table")
        assertEquals(listOf(true), pinned)
    }

    @Test
    fun `denied permission pins without alerts and says why`() {
        answer = false
        show()
        alerts().performClick()
        alerts().assertIsOff()
        composeTestRule.onNodeWithText(DENIED).assertExists()
        click("Pin to table")
        assertEquals(listOf(false), pinned)
    }

    @Test
    fun `a permission already granted is not asked for again`() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        show()
        alerts().performClick()
        alerts().assertIsOn()
        assertEquals(emptyList<String>(), asked)
    }

    @Test
    @Config(sdk = [32])
    fun `before Android 13 there is no request`() {
        show()
        alerts().performClick()
        alerts().assertIsOn()
        assertEquals(emptyList<String>(), asked)
    }

    @Test
    fun `a pinned card shows its alerts, saves them and unpins`() {
        show(isPinned = true, notify = true)
        composeTestRule.onNodeWithText("Erling Haaland is pinned").assertExists()
        alerts().assertIsOn()
        alerts().performClick()
        click("Save")
        assertEquals(listOf(false), pinned)

        request = PinRequest(athlete, pinned = true, notify = false)
        click("Unpin card")
        assertEquals(listOf(athlete.id), unpinned)
    }

    @Test
    fun `a full table says so`() {
        full = true
        show()
        click("Pin to table")
        composeTestRule.onNodeWithText("You can pin up to 20 cards. Unpin one first.").assertExists()
    }
}
