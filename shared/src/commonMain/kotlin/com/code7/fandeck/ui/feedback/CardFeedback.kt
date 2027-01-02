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

    /** Whether the app has the signature sound [id] (CARD_FEEL section 5). */
    fun hasSignature(id: String): Boolean = false

    /** Whether a signature would be heard: "Sounds" is on and the phone is not on silent or vibrate. */
    fun signatureAudible(): Boolean = false

    /** Whether a screen reader is on. */
    fun screenReaderOn(): Boolean = false

    /** Loads the signature [id] ahead of its start, so that it is ready in time. */
    fun prepareSignature(id: String) = Unit

    /**
     * The signatures [ids] are on screen: on the table or among the search results. Loads them first and
     * then all others, in the background. The first call, once the first deal has landed, starts that.
     */
    fun signaturesInView(ids: List<String>) = Unit

    /** Plays the signature [id] from its start, if "Sounds" is on. Never two at once. */
    fun playSignature(id: String) = Unit

    /** Fades out the signature that plays, and drops one that is still loading. */
    fun stopSignature() = Unit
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

    /** Loads the signature [id] (one of [SignatureSounds.ids]) off the main thread. */
    fun prepareSignature(id: String) = Unit

    /** Loads [first], then all other signatures, one after the other in the background. */
    fun preloadSignatures(first: List<String>) = Unit

    /** Plays the signature [id], loading it first if needed. */
    fun playSignature(id: String) = Unit

    /** Fades out the signature and drops one still loading. */
    fun stopSignature() = Unit

    /** True when the platform knows the phone is on silent or vibrate. */
    fun isSilent(): Boolean = false

    fun screenReaderOn(): Boolean = false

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

    override fun hasSignature(id: String) = id in SignatureSounds.ids

    override fun signatureAudible() = soundsOn() && !output.isSilent()

    override fun screenReaderOn() = output.screenReaderOn()

    override fun prepareSignature(id: String) {
        if (soundsOn() && hasSignature(id)) output.prepareSignature(id)
    }

    override fun signaturesInView(ids: List<String>) {
        if (soundsOn()) output.preloadSignatures(ids.filter(::hasSignature))
    }

    override fun playSignature(id: String) {
        if (soundsOn() && hasSignature(id)) output.playSignature(id)
    }

    override fun stopSignature() = output.stopSignature()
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
