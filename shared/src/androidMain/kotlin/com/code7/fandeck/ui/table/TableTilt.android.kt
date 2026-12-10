package com.code7.fandeck.ui.table

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState

/**
 * The phone's [Tilt], from the gravity sensor (the accelerometer where there is none). The sensor
 * is listened to only while [enabled] (the table is in view and motion is not reduced) and the
 * screen is resumed; otherwise it is let go, to save the battery, and the tilt is zero.
 */
@Composable
internal actual fun rememberTableTilt(enabled: Boolean): State<Tilt> {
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
