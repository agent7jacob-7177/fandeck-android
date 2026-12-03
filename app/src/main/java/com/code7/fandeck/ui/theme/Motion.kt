package com.code7.fandeck.ui.theme

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * Whether the table should skip its motion (deal flights, flips, rail stagger) and show end
 * states or crossfades instead.
 *
 * True when the animator duration scale is 0, or when the system's "Remove animations" switch is
 * on. That accessibility switch sets the window and transition animation scales to 0, so it is
 * read as both of those being 0.
 */
fun isReduceMotion(
    animatorDurationScale: Float,
    transitionAnimationScale: Float,
    windowAnimationScale: Float,
): Boolean {
    val removeAnimations = transitionAnimationScale == 0f && windowAnimationScale == 0f
    return animatorDurationScale == 0f || removeAnimations
}

private val ScaleSettings =
    listOf(
        Settings.Global.ANIMATOR_DURATION_SCALE,
        Settings.Global.TRANSITION_ANIMATION_SCALE,
        Settings.Global.WINDOW_ANIMATION_SCALE,
    )

/** Reads the three animation scales from [Settings.Global]; a missing value counts as 1. */
internal fun readReduceMotion(resolver: ContentResolver): Boolean {
    val (animator, transition, window) = ScaleSettings.map { Settings.Global.getFloat(resolver, it, 1f) }
    return isReduceMotion(animator, transition, window)
}

/**
 * [isReduceMotion] for the current device, kept up to date while the composable is on screen
 * (the user can change the setting with the app open).
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    var reduceMotion by remember(resolver) { mutableStateOf(readReduceMotion(resolver)) }
    DisposableEffect(resolver) {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    reduceMotion = readReduceMotion(resolver)
                }
            }
        ScaleSettings.forEach { resolver.registerContentObserver(Settings.Global.getUriFor(it), false, observer) }
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduceMotion
}
