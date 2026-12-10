package com.code7.fandeck.ui.table

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreMotion.CMMotionManager
import platform.Foundation.NSOperationQueue

private object MotionRate {
    /** Readings per second, about Android's SENSOR_DELAY_GAME, which [TiltSpec] is tuned for. */
    const val READINGS_PER_SECOND = 50.0
}

/** The tilt from Core Motion's gravity (device motion), at the rate [TiltFilter] expects. */
@OptIn(ExperimentalForeignApi::class)
@Composable
internal actual fun rememberTableTilt(enabled: Boolean): State<Tilt> {
    val tilt = remember { mutableStateOf(Tilt.Zero) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active = enabled && lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    DisposableEffect(active) {
        val manager = CMMotionManager()
        val filter = TiltFilter()
        if (active && manager.deviceMotionAvailable) {
            manager.deviceMotionUpdateInterval = 1.0 / MotionRate.READINGS_PER_SECOND
            manager.startDeviceMotionUpdatesToQueue(NSOperationQueue.mainQueue) { motion, _ ->
                // Core Motion's gravity points down (-z lying flat); Android's gravity sensor reads
                // the opposite way round. TiltFilter normalises, so only the sign matters.
                motion?.gravity?.useContents { tilt.value = filter.update(-x.toFloat(), -y.toFloat(), -z.toFloat()) }
            }
        }
        onDispose {
            manager.stopDeviceMotionUpdates()
            tilt.value = Tilt.Zero
        }
    }
    return tilt
}
