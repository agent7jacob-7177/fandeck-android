package com.code7.fandeck.ui.feedback

import android.media.AudioManager
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CardFeedbackTest {
    private class Recorder : FeedbackOutput {
        val sounds = mutableListOf<String>()
        val vibrations = mutableListOf<Vibration>()

        override fun playSound(file: String) {
            sounds += file
        }

        override fun vibrate(vibration: Vibration) {
            vibrations += vibration
        }

        val signatures = mutableListOf<String>()
        var silent = false

        val preloads = mutableListOf<List<String>>()

        override fun preloadSignatures(first: List<String>) {
            preloads += first
        }

        override fun playSignature(id: String) {
            signatures += id
        }

        override fun isSilent() = silent

        override fun release() = Unit
    }

    private var now = 0L
    private var sounds = true
    private var vibration = true
    private val out = Recorder()
    private val feedback = SwitchedCardFeedback(out, FeedbackRateLimits { now }, { sounds }, { vibration })

    @Test
    fun theContractsTableIsTheEventsFilesAndVibrations() {
        val table =
            mapOf(
                FeedbackEvent.PICK_UP to ("pick.wav" to Vibration.LIGHT),
                FeedbackEvent.PUT_DOWN to ("down.wav" to Vibration.SOFT),
                FeedbackEvent.TURN to ("flip.wav" to Vibration.LIGHT),
                FeedbackEvent.YEAR_TICK to ("year.wav" to Vibration.LIGHT),
                FeedbackEvent.DEAL to ("deal.wav" to Vibration.THREE_LIGHT),
                FeedbackEvent.SELECT to ("quiet.wav" to Vibration.LIGHT),
                FeedbackEvent.PIN_ALERTS to ("pin.wav" to Vibration.SOFT),
                FeedbackEvent.PIN_QUIET to ("quiet.wav" to Vibration.LIGHT),
                FeedbackEvent.UNPIN to ("unpin.wav" to Vibration.LIGHT),
                FeedbackEvent.ALERT_LANDED to ("alert.wav" to Vibration.TWO_LIGHT),
            )
        assertEquals(FeedbackEvent.entries.toSet(), table.keys)
        table.forEach { (event, expected) -> assertEquals(expected, event.soundFile to event.vibration, event.name) }
        assertEquals(3, Vibration.THREE_LIGHT.count)
        assertEquals(2, Vibration.TWO_LIGHT.count)
    }

    @Test
    fun everyEventPlaysItsSoundAndVibration() {
        FeedbackEvent.entries.forEach { event ->
            now += 1_000
            out.sounds.clear()
            out.vibrations.clear()
            feedback.play(event)
            assertEquals(listOf(event.soundFile), out.sounds, event.name)
            assertEquals(listOf(event.vibration), out.vibrations, event.name)
        }
    }

    @Test
    fun soundsOffKeepsOnlyTheVibration() {
        sounds = false
        feedback.play(FeedbackEvent.TURN)
        assertEquals(emptyList(), out.sounds)
        assertEquals(listOf(Vibration.LIGHT), out.vibrations)
    }

    @Test
    fun vibrationOffKeepsOnlyTheSound() {
        vibration = false
        feedback.play(FeedbackEvent.TURN)
        assertEquals(listOf("flip.wav"), out.sounds)
        assertEquals(emptyList(), out.vibrations)
    }

    @Test
    fun bothOffIsSilent() {
        sounds = false
        vibration = false
        feedback.play(FeedbackEvent.DEAL)
        assertEquals(emptyList(), out.sounds)
        assertEquals(emptyList(), out.vibrations)
    }

    @Test
    fun signaturesObeyTheSwitchAndTheAppsListAndAreNotRateLimited() {
        feedback.playSignature("stomps_hush")
        feedback.playSignature("stomps_hush")
        feedback.playSignature("missing")
        assertTrue(feedback.signatureAudible())
        sounds = false
        assertFalse(feedback.signatureAudible())
        feedback.playSignature("stomps_hush")
        assertEquals(listOf("stomps_hush", "stomps_hush"), out.signatures)
    }

    @Test
    fun signaturesInViewStartThePreloadOnlyWithSoundsOn() {
        val out = Recorder()
        var sounds = false
        val feedback = SwitchedCardFeedback(out, FeedbackRateLimits { 0 }, { sounds }, { true })
        feedback.signaturesInView(listOf("stomps_hush"))
        sounds = true
        feedback.signaturesInView(listOf("stomps_hush", "not_in_the_app"))
        feedback.signaturesInView(emptyList())
        assertEquals(listOf(listOf("stomps_hush"), emptyList()), out.preloads)
    }

    @Test
    fun aSilentPhoneMakesASignatureInaudible() {
        out.silent = true
        assertFalse(feedback.signatureAudible())
    }

    @Test
    fun rateLimitedEventsAreDropped() {
        feedback.play(FeedbackEvent.YEAR_TICK)
        now += 30
        feedback.play(FeedbackEvent.YEAR_TICK)
        assertEquals(1, out.sounds.size)
        assertEquals(1, out.vibrations.size)
    }

    @Test
    fun everySoundFileExistsAndIsAReadableWav() {
        val dir = File("src/commonMain/composeResources/${FeedbackEvent.SOUND_DIR}")
        FeedbackEvent.entries.forEach { event ->
            val file = File(dir, event.soundFile)
            assertTrue(file.isFile && file.canRead() && file.length() > 44, "${file.path} missing")
            val head = file.inputStream().use { it.readNBytes(12) }
            assertEquals("RIFF", String(head, 0, 4), file.name)
            assertEquals("WAVE", String(head, 8, 4), file.name)
        }
    }

    private class Bank : SoundBank {
        val played = mutableListOf<String>()

        override fun play(file: String) {
            played += file
        }
    }

    @Test
    fun soundPlaysOnlyWhenTheRingerIsNormal() {
        val bank = Bank()
        var mode = AudioManager.RINGER_MODE_NORMAL
        val gated = RingerGatedSounds(bank) { mode }
        gated.play("pick.wav")
        mode = AudioManager.RINGER_MODE_SILENT
        gated.play("down.wav")
        mode = AudioManager.RINGER_MODE_VIBRATE
        gated.play("flip.wav")
        assertEquals(listOf("pick.wav"), bank.played)
    }
}
