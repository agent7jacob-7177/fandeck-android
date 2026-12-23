package com.code7.fandeck.ui.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.code7.fandeck.resources.Res
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Plays sound files by name. */
internal interface SoundBank {
    fun play(file: String)
}

/** Passes sounds on only when the ringer is normal: nothing on silent or vibrate (CARD_FEEL section 1). */
internal class RingerGatedSounds(
    private val bank: SoundBank,
    private val ringerMode: () -> Int,
) : SoundBank {
    override fun play(file: String) {
        if (ringerMode() == AudioManager.RINGER_MODE_NORMAL) bank.play(file)
    }
}

/**
 * A [SoundPool] with the sonification usage: it asks for no audio focus, so other audio goes on at its
 * level. Sounds are loaded from the Compose resources off the main thread; one not yet loaded is dropped.
 */
internal class SoundPoolBank(
    private val cacheDir: File,
) : SoundBank {
    private val pool: SoundPool =
        SoundPool
            .Builder()
            .setMaxStreams(MAX_STREAMS)
            .setAudioAttributes(
                AudioAttributes
                    .Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            ).build()
    private val ids = ConcurrentHashMap<String, Int>()
    private val loaded = ConcurrentHashMap.newKeySet<Int>()

    init {
        pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) loaded += id }
    }

    suspend fun load() =
        withContext(Dispatchers.IO) {
            val dir = File(cacheDir, "feedback-sounds").apply { mkdirs() }
            FeedbackEvent.soundFiles.forEach { name ->
                try {
                    val file = File(dir, name)
                    file.writeBytes(Res.readBytes("${FeedbackEvent.SOUND_DIR}/$name"))
                    ids[name] = pool.load(file.path, 1)
                } catch (e: CancellationException) {
                    throw e
                } catch (
                    @Suppress("TooGenericExceptionCaught") ignored: Exception,
                ) {
                    // A sound that cannot be loaded is silent to the user.
                }
            }
        }

    override fun play(file: String) {
        val id = ids[file]?.takeIf { it in loaded } ?: return
        pool.play(id, 1f, 1f, 1, 0, 1f)
    }

    fun release() = pool.release()

    private companion object {
        const val MAX_STREAMS = 4
    }
}

/** Sound through [sounds], vibration through the view's haptic effects (which follow the system's touch feedback). */
internal class AndroidFeedbackOutput(
    private val sounds: SoundBank,
    private val view: View,
    private val scope: CoroutineScope,
    private val onRelease: () -> Unit,
) : FeedbackOutput {
    override fun playSound(file: String) = sounds.play(file)

    override fun vibrate(vibration: Vibration) {
        val kind = if (vibration.soft) HapticFeedbackConstants.VIRTUAL_KEY else HapticFeedbackConstants.CLOCK_TICK
        view.performHapticFeedback(kind)
        if (vibration.count > 1) {
            scope.launch {
                repeat(vibration.count - 1) {
                    delay(TICK_GAP_MILLIS)
                    view.performHapticFeedback(kind)
                }
            }
        }
    }

    override fun release() = onRelease()

    private companion object {
        const val TICK_GAP_MILLIS = 45L
    }
}

@Composable
internal actual fun rememberFeedbackOutput(): FeedbackOutput? {
    val context = LocalContext.current.applicationContext
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    return remember(context) {
        val bank = SoundPoolBank(context.cacheDir)
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val gated = RingerGatedSounds(bank) { audio?.ringerMode ?: AudioManager.RINGER_MODE_SILENT }
        scope.launch { bank.load() }
        AndroidFeedbackOutput(gated, view, scope) { bank.release() }
    }
}
