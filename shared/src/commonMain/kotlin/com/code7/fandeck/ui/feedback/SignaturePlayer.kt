package com.code7.fandeck.ui.feedback

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/** One signature sound that plays. */
internal interface SignatureStream {
    /** The level, 1 being its own. */
    fun setLevel(level: Float)

    fun stop()
}

/** What a platform does for signature sounds. */
internal interface SignatureVoice {
    /** Loads [id], off the main thread. False when it cannot be. */
    suspend fun load(id: String): Boolean

    /** Plays the loaded [id] from its start at its own level, or null when it cannot. */
    fun start(id: String): SignatureStream?
}

/**
 * Loads signature sounds and plays one at a time: a new one replaces the old, one not ready within
 * [READY_MILLIS] is dropped, and [stop] fades out (CARD_FEEL section 5).
 *
 * After [preload] the sounds of [all] load ahead of their use, one after the other, once [after] has
 * returned. A sound asked for by [play] or [prepare] does not wait for its turn, and the next one of
 * the queue waits for it.
 */
internal class SignaturePlayer(
    private val voice: SignatureVoice,
    private val scope: CoroutineScope,
    /** Where the fade runs: away from a main thread that is busy drawing, if the voice allows it. */
    private val fadeContext: CoroutineContext = EmptyCoroutineContext,
    private val all: Collection<String> = emptyList(),
    /** What the queue waits for before its first sound. */
    private val after: suspend () -> Unit = {},
) {
    private val loads = mutableMapOf<String, Deferred<Boolean>>()
    private var starting: Job? = null
    private var fading: Job? = null
    private var playing: SignatureStream? = null
    private var faded: SignatureStream? = null
    private var queue = all.toList()
    private var preloading: Job? = null
    private var released = false

    /** Starts loading [id], unless it is loading or loaded. */
    fun prepare(id: String) {
        if (!released) loading(id)
    }

    /** Loads [first], the sounds now on screen, before the rest of the queue, and starts the queue. */
    fun preload(first: List<String> = emptyList()) {
        if (released) return
        queue = (first + queue).distinct()
        if (preloading?.isActive == true) return
        preloading =
            scope.launch {
                after()
                while (queue.isNotEmpty()) {
                    loads.values.firstOrNull { it.isActive }?.join() ?: run {
                        val id = queue.first()
                        queue = queue.drop(1)
                        loading(id).join()
                    }
                }
            }
    }

    fun play(id: String) {
        if (released) return
        starting?.cancel()
        silence()
        starting =
            scope.launch {
                // The load goes on when the wait is given up, so the next play finds it done.
                val load = loading(id)
                val ready = withTimeoutOrNull(READY_MILLIS) { load.await() }
                if (ready == true) {
                    playing = voice.start(id)
                }
            }
    }

    fun stop() {
        starting?.cancel()
        val stream = playing ?: return
        playing = null
        faded = stream
        fading =
            scope.launch(fadeContext) {
                for (step in FADE_STEPS - 1 downTo 1) {
                    delay(FADE_STEP_MILLIS)
                    stream.setLevel(step.toFloat() / FADE_STEPS)
                }
                delay(FADE_STEP_MILLIS)
                stream.stop()
            }
    }

    /** Stops at once, without the fade. */
    fun silence() {
        fading?.cancel()
        faded?.stop()
        playing?.stop()
        faded = null
        playing = null
    }

    /** Ends the queue and stops what plays, for good: the voice is released next. */
    fun release() {
        released = true
        preloading?.cancel()
        starting?.cancel()
        silence()
        loads.values.forEach { it.cancel() }
        loads.clear()
    }

    // A load that fails is forgotten, so the next ask tries again.
    private fun loading(id: String) = loads.getOrPut(id) { scope.async { load(id).also { if (!it) loads.remove(id) } } }

    private suspend fun load(id: String): Boolean =
        try {
            voice.load(id)
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught") ignored: Exception,
        ) {
            false // A sound that cannot be loaded is silent to the user.
        }

    companion object {
        const val READY_MILLIS = 350L

        /** The fade takes 100 ms, inside the 120 the contract allows even when a step runs late. */
        const val FADE_STEPS = 5
        const val FADE_STEP_MILLIS = 20L
    }
}
