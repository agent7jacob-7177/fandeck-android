package com.code7.fandeck.ui.feedback

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import com.code7.fandeck.AppGraph
import kotlin.time.TimeSource

/** Sound and vibration for what the user does. Screens call it, ViewModels never do. */
interface CardFeedback {
    fun play(event: FeedbackEvent)
}

/** Does nothing: the default, for tests and previews. */
object NoCardFeedback : CardFeedback {
    override fun play(event: FeedbackEvent) = Unit
}

val LocalCardFeedback = compositionLocalOf<CardFeedback> { NoCardFeedback }

/** What a platform does for a sound and a vibration; the switches and rate limits are applied before it. */
interface FeedbackOutput {
    /** Plays [file] (a name from [FeedbackEvent.soundFile]) if it is loaded; drops it if not. */
    fun playSound(file: String)

    fun vibrate(vibration: Vibration)

    /** Frees the players; called when the app's root leaves the composition. */
    fun release()
}

/** The rate limits (CARD_FEEL section 1): [FeedbackEvent.YEAR_TICK] every 60 ms at most, any event once per 40 ms. */
class FeedbackRateLimits(
    private val nowMillis: () -> Long,
) {
    private val last = mutableMapOf<FeedbackEvent, Long>()

    /** True, and counted, when [event] may play now. A refused event is dropped, never queued. */
    fun allow(event: FeedbackEvent): Boolean {
        val now = nowMillis()
        val before = last[event]
        if (before != null && now - before < minGap(event)) return false
        last[event] = now
        return true
    }

    private fun minGap(event: FeedbackEvent): Long =
        if (event ==
            FeedbackEvent.YEAR_TICK
        ) {
            YEAR_TICK_GAP
        } else {
            SAME_EVENT_GAP
        }

    companion object {
        const val YEAR_TICK_GAP = 60L
        const val SAME_EVENT_GAP = 40L

        /** Limits on the monotonic clock. */
        fun monotonic(): FeedbackRateLimits {
            val start = TimeSource.Monotonic.markNow()
            return FeedbackRateLimits { start.elapsedNow().inWholeMilliseconds }
        }
    }
}

/** The [CardFeedback] that obeys the two switches and the rate limits, then hands over to [output]. */
class SwitchedCardFeedback(
    private val output: FeedbackOutput,
    private val limits: FeedbackRateLimits,
    private val soundsOn: () -> Boolean,
    private val vibrationOn: () -> Boolean,
) : CardFeedback {
    override fun play(event: FeedbackEvent) {
        val sound = soundsOn()
        val vibration = vibrationOn()
        if (!sound && !vibration) return
        if (!limits.allow(event)) return
        if (sound) output.playSound(event.soundFile)
        if (vibration) output.vibrate(event.vibration)
    }
}

/** The platform's [FeedbackOutput], or null when it has none; released with the composition. */
@Composable
internal expect fun rememberFeedbackOutput(): FeedbackOutput?

/**
 * Provides [LocalCardFeedback] to [content]: the platform's player, switched by Settings' "Sounds" and
 * "Vibration". The players load off the main thread and a failure is silent.
 */
@Composable
fun ProvideCardFeedback(content: @Composable () -> Unit) {
    val output = rememberFeedbackOutput()
    val flags = remember { FeedbackFlags() }
    LaunchedEffect(Unit) {
        val settings = AppGraph.container.settingsRepository
        settings.soundsOn.collect { flags.sounds = it }
    }
    LaunchedEffect(Unit) {
        val settings = AppGraph.container.settingsRepository
        settings.vibrationOn.collect { flags.vibration = it }
    }
    val feedback =
        remember(output) {
            output?.let {
                SwitchedCardFeedback(it, FeedbackRateLimits.monotonic(), { flags.sounds }, { flags.vibration })
            } ?: NoCardFeedback
        }
    DisposableEffect(output) { onDispose { output?.release() } }
    CompositionLocalProvider(LocalCardFeedback provides feedback, content = content)
}

private class FeedbackFlags {
    var sounds = true
    var vibration = true
}
