package com.code7.fandeck.ui.card

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Signature
import com.code7.fandeck.data.model.SignatureStyle
import com.code7.fandeck.domain.TimelineBuilder
import com.code7.fandeck.domain.railRows
import com.code7.fandeck.ui.feedback.CardFeedback
import com.code7.fandeck.ui.feedback.FeedbackEvent
import com.code7.fandeck.ui.pin.PinState
import kotlinx.serialization.json.Json

/** A made-up athlete: Rowan Vale plays for clubs that don't exist. */
internal object SignatureFixture {
    const val SOUND = "crowd_siuuu"

    private val athlete: Athlete =
        Json.decodeFromString(
            """
            {"id": "made-up-1", "name": "Rowan Vale", "sport": "soccer", "reviewed": true,
             "birth_date": "1996-04-02", "countries": ["Norland"], "positions": ["Forward"],
             "photo": {"url": "https://example.org/p.jpg", "page_url": "https://example.org/p",
                       "credit": "Test", "licence": "CC0", "licence_url": "https://example.org/l"},
             "teams": [
               {"team_id": "t1", "team_name": "Harbour Rovers", "kind": "club", "start": "2014", "end": "2019",
                "loan": false, "stats": {"appearances": 120, "goals": 61}},
               {"team_id": "t2", "team_name": "Northgate United", "kind": "club", "start": "2019",
                "loan": false, "stats": {"appearances": 180, "goals": 112}}
             ],
             "awards": [{"name": "Golden Boot", "year": "2022"}]}
            """,
        )

    val shout = signature("HEY NOW!", "Their shout after every goal", SignatureStyle.SHOUT)
    val soft = signature("Sleep tight", "Hands to their cheek after a late winner", SignatureStyle.SOFT)
    val stomp = signature("The Lantern", "They stomp, then lift an unseen lamp", SignatureStyle.STOMP)

    fun signature(
        words: String,
        note: String,
        style: SignatureStyle,
        sound: String? = SOUND,
    ) = Signature(words, note, style, sound, "https://example.org/a")

    fun open(
        signature: Signature?,
        id: String = athlete.id,
        year: Int? = null,
    ): CardOverlayUiState.Open {
        val of = athlete.copy(id = id, signature = signature)
        val rows = railRows(TimelineBuilder.build(of))
        return CardOverlayUiState.Open(of, sport = null, rows = rows, year = year, pin = PinState.OFF)
    }
}

/** Records the calls in order. It has [SignatureFixture.SOUND] only. */
internal class SignatureFeedback(
    var audible: Boolean = true,
) : CardFeedback {
    val calls = mutableListOf<String>()

    override fun play(event: FeedbackEvent) {
        calls += event.name
    }

    override fun hasSignature(id: String) = id == SignatureFixture.SOUND

    override fun signatureAudible() = audible

    override fun playSignature(id: String) {
        calls += "play $id"
    }

    override fun stopSignature() {
        calls += "stop"
    }
}
