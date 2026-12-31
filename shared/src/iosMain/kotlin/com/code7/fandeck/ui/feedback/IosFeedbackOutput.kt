package com.code7.fandeck.ui.feedback

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.code7.fandeck.resources.Res
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.Foundation.NSData
import platform.Foundation.create
import platform.UIKit.UIAccessibilityIsVoiceOverRunning
import platform.UIKit.UIDevice
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UIUserInterfaceIdiomPad

/**
 * Sound through ambient audio (it follows the silent switch and mixes with other audio, never takes focus),
 * vibration through impact generators (iPads have none: nothing happens).
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosFeedbackOutput(
    private val scope: CoroutineScope,
) : FeedbackOutput {
    private val players = mutableMapOf<String, AVAudioPlayer>()
    private val light = UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleLight)
    private val soft = UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleSoft)
    private val hasHaptics = UIDevice.currentDevice.userInterfaceIdiom != UIUserInterfaceIdiomPad

    private val voice = IosSignatureVoice()
    private val signatures = SignaturePlayer(voice, scope)

    init {
        scope.launch { load() }
    }

    // iOS does not tell an app where the silent switch is: the ambient session follows it, and
    // [isSilent] stays false.
    override fun prepareSignature(id: String) = signatures.prepare(id)

    override fun playSignature(id: String) = signatures.play(id)

    override fun stopSignature() = signatures.stop()

    override fun screenReaderOn() = UIAccessibilityIsVoiceOverRunning()

    /** Off the main thread: each prepared player waits for the audio session (about 45 ms on the simulator). */
    private suspend fun load() {
        withContext(Dispatchers.Default) {
            runCatching { AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryAmbient, error = null) }
        }
        FeedbackEvent.soundFiles.forEach { name ->
            try {
                withContext(Dispatchers.Default) { prepare(name) }?.let { players[name] = it }
            } catch (e: CancellationException) {
                throw e
            } catch (
                @Suppress("TooGenericExceptionCaught") ignored: Exception,
            ) {
                // A sound that cannot be loaded is silent to the user.
            }
        }
    }

    private suspend fun prepare(name: String): AVAudioPlayer? = preparedPlayer("${FeedbackEvent.SOUND_DIR}/$name")

    override fun playSound(file: String) {
        val player = players[file] ?: return
        player.currentTime = 0.0
        player.play()
    }

    override fun vibrate(vibration: Vibration) {
        if (!hasHaptics) return
        val generator = if (vibration.soft) soft else light
        generator.impactOccurred()
        if (vibration.count > 1) {
            scope.launch {
                repeat(vibration.count - 1) {
                    delay(TICK_GAP_MILLIS)
                    generator.impactOccurred()
                }
            }
        }
    }

    override fun release() {
        players.values.forEach { it.stop() }
        players.clear()
        signatures.silence()
    }

    private companion object {
        const val TICK_GAP_MILLIS = 45L
    }
}

/** The signatures: one prepared player per sound, made when it is first played. */
private class IosSignatureVoice : SignatureVoice {
    private val players = mutableMapOf<String, AVAudioPlayer>()

    override suspend fun load(id: String): Boolean {
        if (id !in players) {
            val path = "${SignatureSounds.DIR}/${SignatureSounds.file(id)}"
            withContext(Dispatchers.Default) { preparedPlayer(path) }?.let { players[id] = it }
        }
        return id in players
    }

    override fun start(id: String): SignatureStream? {
        val player = players[id] ?: return null
        player.currentTime = 0.0
        player.volume = 1f
        player.play()
        return object : SignatureStream {
            override fun setLevel(level: Float) {
                player.volume = level
            }

            override fun stop() = player.stop()
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private suspend fun preparedPlayer(path: String): AVAudioPlayer? {
    val bytes = Res.readBytes(path)
    val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
    return AVAudioPlayer(data = data, error = null)?.also { it.prepareToPlay() }
}

@Composable
internal actual fun rememberFeedbackOutput(): FeedbackOutput? {
    val scope = rememberCoroutineScope()
    return remember { IosFeedbackOutput(scope) }
}
