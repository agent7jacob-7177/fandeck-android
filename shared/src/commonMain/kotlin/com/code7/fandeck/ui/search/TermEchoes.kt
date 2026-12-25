package com.code7.fandeck.ui.search

/**
 * Tells a term set from outside from the field's own edits coming back, which can be late: by then
 * the field may hold more letters, and putting the old term into it would lose them.
 *
 * [term] is the owner's term when the field is first shown.
 */
internal class TermEchoes(
    private var term: String,
) {
    /** The text the owner and the field last passed to each other. */
    private var passed = term

    /** Reported edits that have not come back yet, oldest first. */
    private val pending = ArrayDeque<String>()

    /** Whether [text], now in the field, is an edit to report to the owner. */
    fun report(text: String): Boolean {
        if (text == passed) return false
        passed = text
        pending.addLast(text)
        return true
    }

    /** Whether [incoming], the owner's term, is to be put into the field, which holds [text]. */
    fun isFromOutside(
        incoming: String,
        text: String,
    ): Boolean {
        if (incoming == term) return false
        term = incoming
        val echo = pending.indexOf(incoming)
        if (echo < 0) {
            pending.clear()
            passed = incoming
        } else {
            // The owner may skip reports, so the ones before this are done with too.
            repeat(echo + 1) { pending.removeFirst() }
            // Caught up with the field: nothing is on its way any more.
            if (incoming == text) pending.clear()
        }
        return echo < 0
    }
}
