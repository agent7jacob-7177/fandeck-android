package com.code7.fandeck.data.wikidata

/**
 * The position and photo credit rules of docs/DATA_FORMAT.md ("Pack data rules"), for live lookups.
 * A port of `tools/content/wikidata_map.py`; both are tested against
 * `fixtures/rules/data_rules.json`, so a change here needs the same change there.
 */
internal object DataRules {
    const val UNKNOWN_AUTHOR = "Unknown author"

    /** Position vocabulary per sport id; each value is the position's group, null for a group itself. */
    val positions: Map<String, Map<String, String?>> =
        mapOf(
            "soccer" to
                mapOf(
                    "goalkeeper" to null,
                    "defender" to null,
                    "centre-back" to "defender",
                    "full-back" to "defender",
                    "wing-back" to "defender",
                    "sweeper" to "defender",
                    "midfielder" to null,
                    "defensive midfielder" to "midfielder",
                    "central midfielder" to "midfielder",
                    "attacking midfielder" to "midfielder",
                    "forward" to null,
                    "winger" to "forward",
                    "centre-forward" to "forward",
                    "striker" to "forward",
                ),
        )

    /** Wikidata labels that name a vocabulary position in other words. */
    val aliases: Map<String, Map<String, String>> =
        mapOf(
            "soccer" to
                mapOf(
                    "10" to "attacking midfielder",
                    "number 10" to "attacking midfielder",
                    "playmaker" to "attacking midfielder",
                    "center-back" to "centre-back",
                    "centre back" to "centre-back",
                    "center back" to "centre-back",
                    "central defender" to "centre-back",
                    "fullback" to "full-back",
                    "full back" to "full-back",
                    "wingback" to "wing-back",
                    "libero" to "sweeper",
                    "center forward" to "centre-forward",
                    "centre forward" to "centre-forward",
                    "center-forward" to "centre-forward",
                    "left winger" to "winger",
                    "right winger" to "winger",
                    "inverted winger" to "winger",
                    "left-back" to "full-back",
                    "right-back" to "full-back",
                    "left back" to "full-back",
                    "right back" to "full-back",
                    "attacker" to "forward",
                    "stopper" to "centre-back",
                ),
        )

    /** Archaic positions and the modern one used only when no modern position is listed. */
    val archaic: Map<String, Map<String, String>> =
        mapOf(
            "soccer" to
                mapOf(
                    "wing half" to "midfielder",
                    "centerhalf" to "midfielder",
                    "half-back" to "midfielder",
                    "inside forward" to "forward",
                    "outside forward" to "winger",
                ),
        )

    // As in AthleteMapper: no inline (?U) flag, which Android's regex engine rejects.
    private val whitespace = Regex("""[\s\p{Z}\u0085]+""")
    private val number = Regex("""\d+""")
    private val tag = Regex("<[^>]+>")
    private val hidden =
        Regex(
            // [\s\S] rather than DOT_MATCHES_ALL, which common code does not have.
            """<(\w+)\b[^>]*\bstyle="[^"]*display:\s*none[^"]*"[^>]*>[\s\S]*?</\1>""",
            RegexOption.IGNORE_CASE,
        )
    private val filePrefix =
        Regex("""^(?:File:.+?\.(?:jpe?g|png|gif|tiff?|svg|webp):\s*)+""", RegexOption.IGNORE_CASE)
    private val emptyAuthor = Regex("""(?:(?:^|\s+)Author:)+$""", RegexOption.IGNORE_CASE)
    private val repeat = Regex("""(.{3,}?)(?:\s*\1)+""")

    /**
     * [labels] in the sport's vocabulary: aliases mapped, archaic positions dropped when a modern one
     * is listed (else replaced), bare numbers and duplicates dropped, a position before its group.
     */
    fun normalisePositions(
        labels: List<String>,
        sport: String,
    ): List<String> {
        val groups = positions[sport].orEmpty()
        val modern = mutableListOf<String>()
        val fallback = mutableListOf<String>()
        for (label in labels) {
            val plain = collapse(label).lowercase()
            val key = aliases[sport]?.get(plain) ?: plain
            val replacement = archaic[sport]?.get(key)
            if (replacement != null) {
                fallback.add(replacement)
            } else if (!number.matches(key)) {
                modern.add(key)
            }
        }
        val chosen = modern.ifEmpty { fallback }.distinct()
        val out = LinkedHashSet<String>()
        for (position in chosen) {
            if (position in out) continue
            out.addAll(chosen.filter { groups[it] == position })
            out.add(position)
        }
        return out.toList()
    }

    /**
     * The credit for a Commons `Artist` value: null when there is none, [UNKNOWN_AUTHOR] when
     * nothing readable is left of it.
     */
    fun credit(artist: String?): String? =
        artist?.takeIf { collapse(it).isNotEmpty() }?.let { clean(it).ifEmpty { UNKNOWN_AUTHOR } }

    private fun clean(artist: String): String {
        var text = collapse(tag.replace(hidden.replace(artist, ""), ""))
        text = emptyAuthor.replace(filePrefix.replace(text, ""), "").trim()
        return repeat.matchEntire(text)?.let { it.groupValues[1].trim() } ?: text
    }

    private fun collapse(text: String): String = text.split(whitespace).filter { it.isNotEmpty() }.joinToString(" ")
}
