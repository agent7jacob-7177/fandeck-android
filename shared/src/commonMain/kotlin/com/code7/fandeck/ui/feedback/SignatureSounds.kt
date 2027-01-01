package com.code7.fandeck.ui.feedback

/** The signature sounds the app has (CARD_FEEL section 5): the files of [DIR], by name without ".wav". */
object SignatureSounds {
    val ids =
        setOf(
            "airy_whoosh",
            "bedtime_notes",
            "bowl_ring",
            "camera_click",
            "cheer_thump",
            "count_chimes",
            "crowd_chum_jetze",
            "crowd_come_on",
            "crowd_here_we_go",
            "crowd_jazda",
            "crowd_lets_go",
            "crowd_omaha",
            "crowd_roar",
            "crowd_siuuu",
            "crowd_vamos",
            "drum_groove",
            "guitar_strum",
            "kiss_sparkle",
            "leap_land",
            "pot_bubble",
            "stomps_hush",
            "warm_swell",
            "wood_taps",
        )

    const val DIR = "${FeedbackEvent.SOUND_DIR}/signature"

    fun file(id: String) = "$id.wav"
}
