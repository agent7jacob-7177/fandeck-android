package com.code7.fandeck.ui.feedback

import kotlinx.coroutines.delay

/**
 * Decides when a signature sounds (CARD_FEEL section 5). By itself it plays once per athlete and app
 * process: [heard] is kept in memory only. [replay] is the user's tap and always plays.
 */
class SignatureMoment(
    private val feedback: CardFeedback,
    private val heard: MutableSet<String> = heardThisProcess,
) {
    private var stops = 0

    /**
     * Call as the user's card is lifted, with `PICK_UP`. Waits [START_DELAY_MILLIS], then plays
     * [soundId] unless a rule forbids it, and says whether it did. [hasMarks] is read after the wait.
     * A [stop] during the wait, or cancelling the caller, drops the sound.
     */
    suspend fun startByItself(
        athleteKey: String,
        soundId: String,
        fromAlert: () -> Boolean,
        hasMarks: () -> Boolean,
    ): Boolean {
        val stopsBefore = stops
        feedback.prepareSignature(soundId) // At the lift, also for a card that only plays on a tap.
        delay(START_DELAY_MILLIS)
        val allowed =
            stops == stopsBefore &&
                athleteKey !in heard &&
                !fromAlert() &&
                !hasMarks() &&
                !feedback.screenReaderOn() &&
                feedback.hasSignature(soundId) &&
                feedback.signatureAudible()
        if (allowed) {
            heard += athleteKey
            feedback.playSignature(soundId)
        }
        return allowed
    }

    /** The signature line was tapped: from the start, also when one plays. */
    fun replay(soundId: String) = feedback.playSignature(soundId)

    /** The card starts to close or the app leaves the screen. */
    fun stop() {
        stops++
        feedback.stopSignature()
    }

    companion object {
        /** After `PICK_UP`. */
        const val START_DELAY_MILLIS = 320L

        private val heardThisProcess = mutableSetOf<String>()
    }
}
