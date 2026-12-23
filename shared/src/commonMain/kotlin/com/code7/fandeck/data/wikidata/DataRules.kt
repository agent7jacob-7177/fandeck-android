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
            "cricket" to
                mapOf(
                    "batter" to null,
                    "opening batter" to "batter",
                    "top-order batter" to "batter",
                    "middle-order batter" to "batter",
                    "lower-order batter" to "batter",
                    "bowler" to null,
                    "fast bowler" to "bowler",
                    "medium-pace bowler" to "bowler",
                    "spin bowler" to "bowler",
                    "all-rounder" to null,
                    "batting all-rounder" to "all-rounder",
                    "bowling all-rounder" to "all-rounder",
                    "wicket-keeper" to null,
                ),
            "basketball" to
                mapOf(
                    "guard" to null,
                    "point guard" to "guard",
                    "shooting guard" to "guard",
                    "forward" to null,
                    "small forward" to "forward",
                    "power forward" to "forward",
                    "center" to null,
                ),
            "tennis" to emptyMap(),
            "baseball" to
                mapOf(
                    "pitcher" to null,
                    "starting pitcher" to "pitcher",
                    "relief pitcher" to "pitcher",
                    "closer" to "pitcher",
                    "catcher" to null,
                    "infielder" to null,
                    "first baseman" to "infielder",
                    "second baseman" to "infielder",
                    "third baseman" to "infielder",
                    "shortstop" to "infielder",
                    "outfielder" to null,
                    "left fielder" to "outfielder",
                    "center fielder" to "outfielder",
                    "right fielder" to "outfielder",
                    "designated hitter" to null,
                    "two-way player" to null,
                ),
            "american_football" to
                mapOf(
                    "quarterback" to null,
                    "running back" to null,
                    "fullback" to "running back",
                    "wide receiver" to null,
                    "tight end" to null,
                    "offensive lineman" to null,
                    "offensive tackle" to "offensive lineman",
                    "offensive guard" to "offensive lineman",
                    "center" to "offensive lineman",
                    "defensive lineman" to null,
                    "defensive end" to "defensive lineman",
                    "defensive tackle" to "defensive lineman",
                    "linebacker" to null,
                    "inside linebacker" to "linebacker",
                    "outside linebacker" to "linebacker",
                    "defensive back" to null,
                    "cornerback" to "defensive back",
                    "safety" to "defensive back",
                    "kicker" to null,
                    "punter" to null,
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
            "cricket" to
                mapOf(
                    "batsman" to "batter",
                    "batswoman" to "batter",
                    "opening batsman" to "opening batter",
                    "opening batswoman" to "opening batter",
                    "top-order batsman" to "top-order batter",
                    "top-order batswoman" to "top-order batter",
                    "top order batter" to "top-order batter",
                    "top order batsman" to "top-order batter",
                    "middle-order batsman" to "middle-order batter",
                    "middle-order batswoman" to "middle-order batter",
                    "middle order batter" to "middle-order batter",
                    "middle order batsman" to "middle-order batter",
                    "lower-order batsman" to "lower-order batter",
                    "lower-order batswoman" to "lower-order batter",
                    "lower order batter" to "lower-order batter",
                    "lower order batsman" to "lower-order batter",
                    "wicketkeeper" to "wicket-keeper",
                    "wicket keeper" to "wicket-keeper",
                    "wicket-keeper-batter" to "wicket-keeper",
                    "wicket-keeper batter" to "wicket-keeper",
                    "wicketkeeper-batter" to "wicket-keeper",
                    "wicketkeeper batter" to "wicket-keeper",
                    "wicket-keeper-batsman" to "wicket-keeper",
                    "wicket-keeper batsman" to "wicket-keeper",
                    "wicketkeeper-batsman" to "wicket-keeper",
                    "wicketkeeper batsman" to "wicket-keeper",
                    "wicket-keeper-batswoman" to "wicket-keeper",
                    "wicketkeeper-batswoman" to "wicket-keeper",
                    "allrounder" to "all-rounder",
                    "all rounder" to "all-rounder",
                    "batting allrounder" to "batting all-rounder",
                    "batting all rounder" to "batting all-rounder",
                    "bowling allrounder" to "bowling all-rounder",
                    "bowling all rounder" to "bowling all-rounder",
                    "pace bowler" to "fast bowler",
                    "medium bowler" to "medium-pace bowler",
                    "medium pace bowler" to "medium-pace bowler",
                    "spinner" to "spin bowler",
                    "off-spin bowler" to "spin bowler",
                    "leg-spin bowler" to "spin bowler",
                ),
            "basketball" to
                mapOf(
                    "centre" to "center",
                    "basketball center" to "center",
                    "basketball centre" to "center",
                    "point-guard" to "point guard",
                    "shooting-guard" to "shooting guard",
                    "small-forward" to "small forward",
                    "power-forward" to "power forward",
                    "combo guard" to "guard",
                ),
            "baseball" to
                mapOf(
                    "centre fielder" to "center fielder",
                    "centre-fielder" to "center fielder",
                    "center-fielder" to "center fielder",
                    "left-fielder" to "left fielder",
                    "right-fielder" to "right fielder",
                    "first-baseman" to "first baseman",
                    "second-baseman" to "second baseman",
                    "third-baseman" to "third baseman",
                    "short stop" to "shortstop",
                    "short-stop" to "shortstop",
                    "starting-pitcher" to "starting pitcher",
                    "starter" to "starting pitcher",
                    "relief-pitcher" to "relief pitcher",
                    "reliever" to "relief pitcher",
                    "closing pitcher" to "closer",
                    "designated-hitter" to "designated hitter",
                    "dh" to "designated hitter",
                    "two way player" to "two-way player",
                    "corner infielder" to "infielder",
                    "middle infielder" to "infielder",
                    "corner outfielder" to "outfielder",
                ),
            "american_football" to
                mapOf(
                    "centre" to "center",
                    "quarter-back" to "quarterback",
                    "quarter back" to "quarterback",
                    "running-back" to "running back",
                    "halfback" to "running back",
                    "half-back" to "running back",
                    "half back" to "running back",
                    "tailback" to "running back",
                    "full-back" to "fullback",
                    "full back" to "fullback",
                    "wide-receiver" to "wide receiver",
                    "tight-end" to "tight end",
                    "offensive-lineman" to "offensive lineman",
                    "offensive line" to "offensive lineman",
                    "offensive-tackle" to "offensive tackle",
                    "left tackle" to "offensive tackle",
                    "right tackle" to "offensive tackle",
                    "offensive-guard" to "offensive guard",
                    "left guard" to "offensive guard",
                    "right guard" to "offensive guard",
                    "guard" to "offensive guard",
                    "defensive-lineman" to "defensive lineman",
                    "defensive line" to "defensive lineman",
                    "defensive-end" to "defensive end",
                    "defensive-tackle" to "defensive tackle",
                    "nose tackle" to "defensive tackle",
                    "nose guard" to "defensive tackle",
                    "line-backer" to "linebacker",
                    "inside-linebacker" to "inside linebacker",
                    "middle linebacker" to "inside linebacker",
                    "outside-linebacker" to "outside linebacker",
                    "strongside linebacker" to "outside linebacker",
                    "strong-side linebacker" to "outside linebacker",
                    "weakside linebacker" to "outside linebacker",
                    "weak-side linebacker" to "outside linebacker",
                    "defensive-back" to "defensive back",
                    "corner-back" to "cornerback",
                    "corner back" to "cornerback",
                    "free safety" to "safety",
                    "strong safety" to "safety",
                    "placekicker" to "kicker",
                    "place-kicker" to "kicker",
                    "place kicker" to "kicker",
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
     * For sports in [positions] other than soccer, unknown labels are also dropped (tennis has an
     * empty vocabulary and always yields an empty list).
     */
    fun normalisePositions(
        labels: List<String>,
        sport: String,
    ): List<String> {
        val vocab = positions[sport]
        val dropUnknown = vocab != null && sport != "soccer"
        val groups = vocab.orEmpty()
        val modern = mutableListOf<String>()
        val fallback = mutableListOf<String>()
        for (label in labels) {
            val plain = collapse(label).lowercase()
            val key = aliases[sport]?.get(plain) ?: plain
            val replacement = archaic[sport]?.get(key)
            if (replacement != null) {
                fallback.add(replacement)
            } else if (dropUnknown) {
                if (key in groups) modern.add(key)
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
