package com.code7.fandeck.ui.feedback

/** The signature sounds the app has (CARD_FEEL section 5): the files of [DIR], by name without ".wav". */
object SignatureSounds {
    val ids = setOf("bedtime_notes", "crowd_siuuu", "stomps_hush")

    const val DIR = "${FeedbackEvent.SOUND_DIR}/signature"

    fun file(id: String) = "$id.wav"
}
