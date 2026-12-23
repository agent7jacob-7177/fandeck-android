package com.code7.fandeck.ui.table

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSensor

/**
 * Task 422: the table just after the phone's left edge was lowered by 20 degrees and its bottom
 * edge by 10. Every card has slid a few dp down and to the left and turned a little, each by its
 * own depth; Megan Rapinoe, dragged off her slot first (task 421), drifts from where she was left.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w320dp-h640dp-mdpi")
class TableTiltScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val sensors =
        ApplicationProvider.getApplicationContext<Context>().getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gravity = ShadowSensor.newInstance(Sensor.TYPE_GRAVITY)

    @Test
    fun tiltedDark() = golden("dark", darkTheme = true)

    @OptIn(ExperimentalCoilApi::class)
    private fun golden(
        name: String,
        darkTheme: Boolean,
    ) {
        shadowOf(sensors).addSensor(gravity)
        val image = TableSamples.photo().asImage()
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = darkTheme) {
                    TableContent(
                        state = TableUiState.Dealt(number = 1, seed = 7L, cards = TableSamples.cards(), notice = null),
                        onSearch = {},
                        onDealAgain = {},
                        onCardClick = {},
                        onDismissNotice = {},
                        reduceMotion = false,
                        overlay = TableOverlayLink(drift = true),
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithContentDescription("Megan Rapinoe, wing half, United States, Soccer")
            .performTouchInput { swipe(center, center + Offset(60f, 120f), 300L) }
        composeTestRule.waitForIdle()
        send(0f, 0f, G)
        repeat(TILT_READINGS) { send(G * SIN_20, G * SIN_10, G * COS_20) }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/table_tilt_$name.png")
    }

    private fun send(
        x: Float,
        y: Float,
        z: Float,
    ) {
        val event =
            SensorEventBuilder
                .newBuilder()
                .setSensor(gravity)
                .setValues(floatArrayOf(x, y, z))
                .setTimestamp(0L)
                .build()
        shadowOf(sensors).sendSensorEventToListeners(event)
        Snapshot.sendApplyNotifications()
    }

    private companion object {
        const val G = 9.81f
        const val SIN_20 = 0.342f
        const val COS_20 = 0.94f
        const val SIN_10 = 0.174f
        const val TILT_READINGS = 10
    }
}
