package com.code7.fandeck.ui.theme

import androidx.compose.runtime.Composable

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

/**
 * Whether motion should be reduced on this device, kept up to date while the composable is on
 * screen (the user can change the setting with the app open). Android: [isReduceMotion] of the
 * animation scales; iOS: the Reduce Motion accessibility setting.
 */
@Composable
expect fun rememberReduceMotion(): Boolean
