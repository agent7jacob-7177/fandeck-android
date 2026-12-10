package com.code7.fandeck.ui.navigation

/**
 * A screen to open at launch, named by a `-screen <name>` launch argument
 * (`xcrun simctl launch … -screen card/Q11571`): the iOS app takes it for screenshots and UI checks.
 */
sealed interface StartScreen {
    /** The table (also what the app opens without the argument). */
    data object Table : StartScreen

    /** The table with card [id] (a Wikidata id) lifted, as a tapped alert opens it. */
    data class Card(
        val id: String,
    ) : StartScreen

    /** Search over the table, with [term] typed in (empty: the empty search). */
    data class Search(
        val term: String,
    ) : StartScreen

    companion object {
        private val CardId = Regex("Q[0-9]+")

        /**
         * The screen [arguments] name: `table`, `card/<Q-id>`, `search` or `search/<term>`; null when
         * absent or unknown.
         */
        fun parse(arguments: List<String>): StartScreen? {
            val flag = arguments.indexOf("-screen")
            val name = arguments.getOrNull(flag + 1)?.takeIf { flag >= 0 } ?: return null
            return when {
                name == "table" -> Table
                name == "search" -> Search("")
                name.startsWith("search/") -> Search(name.removePrefix("search/"))
                name.startsWith("card/") -> name.removePrefix("card/").takeIf(CardId::matches)?.let(::Card)
                else -> null
            }
        }
    }
}
