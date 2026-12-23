package com.code7.fandeck.ui.feedback

/** A vibration: [count] ticks, light or [soft] (CARD_FEEL section 1). */
enum class Vibration(
    val soft: Boolean,
    val count: Int,
) {
    LIGHT(soft = false, count = 1),
    SOFT(soft = true, count = 1),
    THREE_LIGHT(soft = false, count = 3),
    TWO_LIGHT(soft = false, count = 2),
}

/** What the user did that the card answers with a sound and a vibration (the table in CARD_FEEL section 1). */
enum class FeedbackEvent(
    /** The file in `files/sounds/`. */
    val soundFile: String,
    val vibration: Vibration,
) {
    PICK_UP("pick.wav", Vibration.LIGHT),
    PUT_DOWN("down.wav", Vibration.SOFT),
    TURN("flip.wav", Vibration.LIGHT),
    YEAR_TICK("year.wav", Vibration.LIGHT),
    DEAL("deal.wav", Vibration.THREE_LIGHT),
    SELECT("quiet.wav", Vibration.LIGHT),
    PIN_ALERTS("pin.wav", Vibration.SOFT),
    PIN_QUIET("quiet.wav", Vibration.LIGHT),
    UNPIN("unpin.wav", Vibration.LIGHT),
    ALERT_LANDED("alert.wav", Vibration.TWO_LIGHT),
    ;

    companion object {
        /** The folder of the sound files, as a Compose resource path. */
        const val SOUND_DIR = "files/sounds"

        /** Every distinct sound file. */
        val soundFiles: List<String> = entries.map { it.soundFile }.distinct()
    }
}
