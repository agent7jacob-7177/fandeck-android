package com.code7.fandeck.ui.table

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlin.math.sqrt

/**
 * How far the phone has just been moved off the way it is held (task 422), from -1 to 1 on each
 * axis of the screen: [x] to the right and [y] down are the way the cards slide ("downhill").
 */
@Immutable
data class Tilt(
    val x: Float,
    val y: Float,
) {
    companion object {
        val Zero = Tilt(0f, 0f)
    }
}

/** A card's drift: an offset in dp and a turn in degrees, on top of where it lies. */
@Immutable
internal data class Drift(
    val x: Float,
    val y: Float,
    val rotation: Float,
)

/** The few dp and degrees the cards move with the phone (Jacob, N9 point 7: "move about a bit"). */
internal object TiltSpec {
    const val MAX_OFFSET = 6f
    const val MAX_TURN = 1.5f

    /** Smoothing per sensor reading (about 50 a second): the cards follow over ~0.1 s ... */
    const val FOLLOW = 0.2f

    /** ... and settle back over ~1 s, as the new way of holding the phone becomes the rest. */
    const val SETTLE = 0.02f

    /** The change in the unit gravity vector that moves the cards all the way (about 17 degrees). */
    const val FULL_TILT = 0.3f

    /** Each card drifts by between this and all of [MAX_OFFSET], so they do not move as one sheet. */
    const val MIN_DEPTH = 0.6f
    const val DEPTH_STEPS = 5
}

/**
 * Turns gravity readings in the phone's axes into a [Tilt]. Two low-pass filters follow the
 * reading, one quickly and one slowly; the tilt is the gap between them. So the cards move when
 * the phone moves, and drift back to rest however the phone is then held.
 */
internal class TiltFilter {
    private var fast: FloatArray? = null
    private var slow: FloatArray? = null

    fun update(
        x: Float,
        y: Float,
        z: Float,
    ): Tilt {
        val length = sqrt(x * x + y * y + z * z)
        if (length == 0f) return current()
        val unit = floatArrayOf(x / length, y / length, z / length)
        val fast = fast ?: unit.copyOf().also { fast = it }
        val slow = slow ?: unit.copyOf().also { slow = it }
        for (i in unit.indices) {
            fast[i] = lerp(fast[i], unit[i], TiltSpec.FOLLOW)
            slow[i] = lerp(slow[i], unit[i], TiltSpec.SETTLE)
        }
        return current()
    }

    private fun current(): Tilt {
        val fast = fast
        val slow = slow
        if (fast == null || slow == null) return Tilt.Zero
        // The sensor's x points right and its y up the screen. Lowering the left edge raises the
        // reading's x, and the cards slide left; lowering the bottom edge raises its y, and they slide down.
        val x = (slow[0] - fast[0]) / TiltSpec.FULL_TILT
        val y = (fast[1] - slow[1]) / TiltSpec.FULL_TILT
        return Tilt(x.coerceIn(-1f, 1f), y.coerceIn(-1f, 1f))
    }
}

/** How far card [id] drifts, from [TiltSpec.MIN_DEPTH] to 1: fixed per card, so a card always moves the same way. */
internal fun cardDepth(id: String): Float {
    val step = Math.floorMod(id.hashCode(), TiltSpec.DEPTH_STEPS)
    return lerp(TiltSpec.MIN_DEPTH, 1f, step / (TiltSpec.DEPTH_STEPS - 1f))
}

/** Card drift for [tilt] at [depth]: it slides downhill and turns a little the way it slides. */
internal fun cardDrift(
    tilt: Tilt,
    depth: Float,
): Drift =
    Drift(
        x = tilt.x * TiltSpec.MAX_OFFSET * depth,
        y = tilt.y * TiltSpec.MAX_OFFSET * depth,
        rotation = tilt.x * TiltSpec.MAX_TURN * depth,
    )

/** The phone's tilt for the cards on the table; [Tilt.Zero] where nothing provides one (tests, previews). */
internal val LocalTableTilt = staticCompositionLocalOf<State<Tilt>> { mutableStateOf(Tilt.Zero) }

/**
 * The phone's [Tilt], from the gravity sensor (the accelerometer where there is none). The sensor
 * is listened to only while [enabled] (the table is in view and motion is not reduced) and the
 * screen is resumed; otherwise it is let go, to save the battery, and the tilt is zero.
 */
@Composable
internal fun rememberTableTilt(enabled: Boolean): State<Tilt> {
    val context = LocalContext.current
    val tilt = remember { mutableStateOf(Tilt.Zero) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active = enabled && lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    DisposableEffect(context, active) {
        val sensors = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor =
            sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val filter = TiltFilter()
        val listener =
            object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val (x, y, z) = event.values
                    tilt.value = filter.update(x, y, z)
                }

                override fun onAccuracyChanged(
                    sensor: Sensor?,
                    accuracy: Int,
                ) = Unit
            }
        if (active && sensors != null && sensor != null) {
            sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose {
            sensors?.unregisterListener(listener)
            tilt.value = Tilt.Zero
        }
    }
    return tilt
}
