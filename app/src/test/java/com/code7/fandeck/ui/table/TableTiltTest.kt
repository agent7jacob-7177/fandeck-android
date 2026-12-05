package com.code7.fandeck.ui.table

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.ui.theme.FanDeckTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSensor
import org.robolectric.shadows.ShadowSensorManager
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Task 422: the cards drift a little with the phone's movement, and only while they can be seen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class TableTiltTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val sensors =
        ApplicationProvider.getApplicationContext<Context>().getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gravity = ShadowSensor.newInstance(Sensor.TYPE_GRAVITY)

    @Before
    fun addSensor() {
        shadowOf(sensors).addSensor(gravity)
    }

    /** Gravity in the phone's axes for a phone turned [degrees] about its long (y) axis, from flat. */
    private fun rolled(degrees: Double): FloatArray {
        val angle = Math.toRadians(degrees)
        return floatArrayOf((G * sin(angle)).toFloat(), 0f, (G * cos(angle)).toFloat())
    }

    @Test
    fun `a still phone leaves the cards at rest, however it is held`() {
        val filter = TiltFilter()
        repeat(200) { assertEquals(Tilt.Zero, filter.update(1f, 6f, 7.5f)) }
    }

    @Test
    fun `lowering the left edge slides the cards left, then they settle back`() {
        val filter = TiltFilter()
        val flat = rolled(0.0)
        filter.update(flat[0], flat[1], flat[2])
        val tilted = rolled(15.0)
        var tilt = Tilt.Zero
        repeat(10) { tilt = filter.update(tilted[0], tilted[1], tilted[2]) }
        assertTrue("x ${tilt.x}", tilt.x < -0.3f)
        assertEquals(0f, tilt.y, 0.001f)
        repeat(500) { tilt = filter.update(tilted[0], tilted[1], tilted[2]) }
        assertTrue("x ${tilt.x}", abs(tilt.x) < 0.01f)
    }

    @Test
    fun `lowering the bottom edge slides the cards down, and a big swing is capped`() {
        val filter = TiltFilter()
        filter.update(0f, 0f, G.toFloat())
        var tilt = Tilt.Zero
        repeat(20) { tilt = filter.update(0f, G.toFloat(), 0f) }
        assertEquals(1f, tilt.y, 0f)
        assertEquals(Tilt.Zero, TiltFilter().update(0f, 0f, 0f))
    }

    @Test
    fun `cards drift a few dp and degrees, each by its own depth`() {
        assertEquals(Drift(0f, 0f, 0f), cardDrift(Tilt.Zero, 1f))
        val most = cardDrift(Tilt(-1f, 1f), 1f)
        assertEquals(Drift(-TiltSpec.MAX_OFFSET, TiltSpec.MAX_OFFSET, -TiltSpec.MAX_TURN), most)
        val depths = TableSamples.cards().map { cardDepth(it.athlete.id) }
        depths.forEach { assertTrue(it in TiltSpec.MIN_DEPTH..1f) }
        assertTrue("every card at one depth", depths.toSet().size > 1)
        assertEquals(cardDepth("Q1"), cardDepth("Q1"))
    }

    @Test
    fun `the sensor is listened to only while the table is in view, and readings move the tilt`() {
        var enabled by mutableStateOf(true)
        lateinit var tilt: State<Tilt>
        composeTestRule.setContent { FanDeckTheme { tilt = rememberTableTilt(enabled) } }
        composeTestRule.waitForIdle()
        val shadow = shadowOf(sensors)
        assertEquals(1, shadow.listeners.size)

        send(rolled(0.0))
        repeat(10) { send(rolled(20.0)) }
        composeTestRule.waitForIdle()
        assertTrue("x ${tilt.value.x}", tilt.value.x < 0f)

        enabled = false
        composeTestRule.waitForIdle()
        assertEquals(0, shadow.listeners.size)
        assertEquals(Tilt.Zero, tilt.value)
    }

    @Test
    fun `with reduce motion the table never listens`() {
        composeTestRule.setContent {
            FanDeckTheme {
                TableContent(
                    state = TableUiState.Dealt(number = 1, seed = 1L, cards = TableSamples.cards(), notice = null),
                    onSearch = {},
                    onDealAgain = {},
                    onCardClick = {},
                    onDismissNotice = {},
                    reduceMotion = true,
                    overlay = TableOverlayLink(drift = true),
                )
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(0, shadowOf(sensors).listeners.size)
    }

    @Test
    fun `a table in view with motion on listens`() {
        composeTestRule.setContent {
            FanDeckTheme {
                TableContent(
                    state = TableUiState.Dealt(number = 1, seed = 1L, cards = TableSamples.cards(), notice = null),
                    onSearch = {},
                    onDealAgain = {},
                    onCardClick = {},
                    onDismissNotice = {},
                    reduceMotion = false,
                    overlay = TableOverlayLink(drift = true),
                )
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(1, shadowOf(sensors).listeners.size)
    }

    private fun send(values: FloatArray) {
        val event =
            SensorEventBuilder
                .newBuilder()
                .setSensor(gravity)
                .setValues(values)
                .setTimestamp(0L)
                .build()
        (shadowOf(sensors) as ShadowSensorManager).sendSensorEventToListeners(event)
        // On a phone the next frame sends these; the test clock does not.
        Snapshot.sendApplyNotifications()
    }

    private companion object {
        const val G = 9.81
    }
}
