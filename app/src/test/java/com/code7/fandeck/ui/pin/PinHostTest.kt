package com.code7.fandeck.ui.pin

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.provider.Settings
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.ui.feedback.CardFeedback
import com.code7.fandeck.ui.feedback.FeedbackEvent
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.table.TableSamples
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.code7.fandeck.work.PinnedNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val OFF = "Not pinned. Pin with alerts"
private const val ALERTS = "Pinned, alerts on. Turn alerts off"
private const val QUIET = "Pinned, alerts off. Unpin"

/** The pin button and its host on a real stepper and database: permission, snackbars, accessibility. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class PinHostTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()

    // Room and the interest writes on the main looper, which the test rule idles: no thread to wait for.
    private val db =
        Room
            .inMemoryDatabaseBuilder(app, FanDeckDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryCoroutineContext(Dispatchers.Main)
            .build()
    private val user = UserRepository(db.userDao())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val athlete: Athlete = TableSamples.athletes.first()
    private val asked = mutableListOf<String>()
    private var answer = true
    private val heard = mutableListOf<FeedbackEvent>()
    private val feedback =
        object : CardFeedback {
            override fun play(event: FeedbackEvent) {
                heard += event
            }
        }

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

    @Before
    fun setUp() {
        scope.launch { user.pins.collect { latest = it } }
        val stepper = PinStepper(user, InterestRepository(db.interestDao(), io = Dispatchers.Main), scope)
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalActivityResultRegistryOwner provides registry,
                LocalCardFeedback provides feedback,
            ) {
                FanDeckTheme(darkTheme = true) {
                    PinHost(stepper) {
                        val pins = LocalPinControl.current
                        Column {
                            PinButton(pins.stateOf(athlete.key), { pins.step(athlete, PinSource.BUTTON) })
                        }
                    }
                }
            }
        }
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    @Volatile private var latest: List<Pin> = emptyList()

    /** The saved pins as last seen; the database answers on the main looper, so nothing here may block it. */
    private fun pins(): List<Pin> {
        composeTestRule.waitForIdle()
        return latest
    }

    private fun button(description: String) = composeTestRule.onNodeWithContentDescription(description)

    private fun tap(from: String) = button(from).performClick()

    private fun waitFor(description: String) =
        composeTestRule.waitUntil(WAIT_MILLIS) {
            composeTestRule.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()
        }

    private fun grant() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    @Test
    fun `the button says its state and what the next tap does, at every step`() {
        grant()
        button(OFF).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        tap(OFF)
        waitFor(ALERTS)
        assertEquals(true, pins().single().notify)
        tap(ALERTS)
        waitFor(QUIET)
        assertEquals(false, pins().single().notify)
        button(QUIET).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        tap(QUIET)
        waitFor(OFF)
        composeTestRule.onNodeWithText("Unpinned").assertExists()
        assertEquals(emptyList<String>(), pins().map { it.athleteId })
    }

    @Test
    fun `every step is heard once, unpinning and Undo too (task 2263)`() {
        grant()
        tap(OFF)
        waitFor(ALERTS)
        composeTestRule.waitUntil(WAIT_MILLIS) { heard == listOf(FeedbackEvent.PIN_ALERTS) }
        tap(ALERTS)
        waitFor(QUIET)
        composeTestRule.waitUntil(WAIT_MILLIS) { heard.drop(1) == listOf(FeedbackEvent.PIN_QUIET) }
        tap(QUIET)
        waitFor(OFF)
        composeTestRule.waitUntil(WAIT_MILLIS) { heard.drop(2) == listOf(FeedbackEvent.UNPIN) }
        composeTestRule.onNodeWithText("Undo").performClick()
        waitFor(QUIET)
        composeTestRule.waitForIdle()
        assertEquals(listOf(FeedbackEvent.UNPIN, FeedbackEvent.UNPIN), heard.drop(2))
    }

    @Test
    fun `a refused permission is heard as a quiet pin (task 2263)`() {
        answer = false
        tap(OFF)
        waitFor(QUIET)
        composeTestRule.waitUntil(WAIT_MILLIS) { heard.isNotEmpty() }
        composeTestRule.waitForIdle()
        assertEquals(listOf(FeedbackEvent.PIN_QUIET), heard)
    }

    @Test
    @Config(fontScale = 2f)
    fun `at font scale 2 the button keeps its target and the line is shown`() {
        grant()
        tap(OFF)
        waitFor(ALERTS)
        button(ALERTS).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `fast taps are all applied, in order`() {
        grant()
        // Two taps without waiting: alerts, then quiet. The state between them is not the one waited for.
        repeat(2) { tap(anyState()) }
        waitFor(QUIET)
        assertEquals(false, pins().single().notify)
        // Two more: off, then alerts.
        repeat(2) { tap(anyState()) }
        waitFor(ALERTS)
        assertEquals(true, pins().single().notify)
    }

    /** The description of whatever state the button shows now. */
    private fun anyState() =
        listOf(OFF, ALERTS, QUIET).first {
            composeTestRule.onAllNodes(hasContentDescription(it)).fetchSemanticsNodes().isNotEmpty()
        }

    @Test
    fun `a permission that is granted turns alerts on after it was asked once`() {
        tap(OFF)
        waitFor(ALERTS)
        assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), asked)
        assertEquals(true, pins().single().notify)
    }

    @Test
    fun `a permission that is refused leaves the pin quiet and says so, with Settings`() {
        answer = false
        tap(OFF)
        waitFor(QUIET)
        composeTestRule.waitUntil(
            WAIT_MILLIS,
        ) { snackbarShown("Pinned without alerts. FanDeck may not send notifications.") }
        assertEquals(false, pins().single().notify)
        composeTestRule.onNodeWithText("Settings").performClick()
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, shadowOf(app).nextStartedActivity.action)

        // The next tap unpins.
        tap(QUIET)
        waitFor(OFF)
        assertNull(pins().firstOrNull())
    }

    @Test
    fun `notifications turned off for the app keep the pin quiet and open the app's settings`() {
        grant()
        shadowOf(app.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)
        tap(OFF)
        waitFor(QUIET)
        composeTestRule.waitUntil(WAIT_MILLIS) {
            snackbarShown("Pinned without alerts. Notifications are off for FanDeck in system settings.")
        }
        assertEquals(emptyList<String>(), asked)
        composeTestRule.onNodeWithText("Settings").performClick()
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, intent.action)
        assertEquals(app.packageName, intent.getStringExtra(Settings.EXTRA_APP_PACKAGE))
    }

    @Test
    fun `the Pinned cards channel turned off keeps the pin quiet and opens the channel's settings`() {
        grant()
        app.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(PinnedNotifier.CHANNEL_ID, "Pinned cards", NotificationManager.IMPORTANCE_NONE),
        )
        tap(OFF)
        waitFor(QUIET)
        composeTestRule.waitUntil(WAIT_MILLIS) {
            snackbarShown("Pinned without alerts. Pinned cards notifications are off in system settings.")
        }
        composeTestRule.onNodeWithText("Settings").performClick()
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, intent.action)
        assertEquals(PinnedNotifier.CHANNEL_ID, intent.getStringExtra(Settings.EXTRA_CHANNEL_ID))
    }

    private fun snackbarShown(text: String) =
        composeTestRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private companion object {
        const val WAIT_MILLIS = 10_000L
    }
}
