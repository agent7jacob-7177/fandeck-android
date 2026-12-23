package com.code7.fandeck.domain

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.CardProfile
import com.code7.fandeck.data.model.CardStat
import com.code7.fandeck.data.model.CareerStats
import com.code7.fandeck.data.model.Combine
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.SportConfig

/** One part of a split hero number, e.g. the Test runs of a batter or the French Open titles. */
data class SportStatPart(
    val label: String,
    val value: String,
)

/** A large number of a card. [parts] is empty unless the profile asks for a split. */
data class SportHero(
    val label: String,
    val value: String,
    val parts: List<SportStatPart> = emptyList(),
)

/** A smaller number of a card. */
data class SportTile(
    val label: String,
    val value: String,
)

/**
 * What a card of a sport other than soccer shows (DATA_FORMAT section 5c).
 * [covers] is the text under the numbers: what they cover and how current they are.
 */
data class SportCardStats(
    val profileId: String,
    val hero: List<SportHero>,
    val tiles: List<SportTile>,
    val covers: String,
)

/**
 * The numbers of [athlete]'s card by the first card profile of [sport] that fits, or null when the sport has no
 * profile for the athlete or the athlete has none of the numbers. Numbers the athlete does not have are left out.
 */
fun sportCardStats(
    athlete: Athlete,
    sport: SportConfig?,
): SportCardStats? {
    val profile = sport?.let { profileFor(athlete, it) }
    val blocks = athlete.careerStats.associateBy { it.scope }
    val heroes = profile?.hero.orEmpty().mapNotNull { heroNumber(it, blocks) }
    val tiles = profile?.tiles.orEmpty().mapNotNull { tileNumber(it, blocks, athlete) }
    val source = heroes.firstOrNull()?.source ?: tiles.firstNotNullOfOrNull { it.source }
    return if (profile == null || (heroes.isEmpty() && tiles.isEmpty())) {
        null
    } else {
        SportCardStats(
            profileId = profile.id,
            hero = heroes.map { it.hero },
            tiles = tiles.map { SportTile(it.label, it.value) },
            covers = coversText(profile, source),
        )
    }
}

private class Source(
    val blocks: List<CareerStats>,
    val scopes: List<String>,
    val summed: Boolean,
)

private class HeroResult(
    val hero: SportHero,
    val source: Source,
)

private class TileResult(
    val label: String,
    val value: String,
    val source: Source?,
)

private class Number(
    val value: String,
    val source: Source,
)

private fun profileFor(
    athlete: Athlete,
    sport: SportConfig,
): CardProfile? {
    val names = athlete.positions.map { it.lowercase() }
    val withGroups = names + names.mapNotNull { SportText.POSITION_GROUPS[sport.id]?.get(it) }
    return sport.cardProfiles.firstOrNull { p -> p.positions.any { it in withGroups } }
        ?: sport.cardProfiles.firstOrNull { it.positions.isEmpty() }
}

private fun heroNumber(
    stat: CardStat,
    blocks: Map<String, CareerStats>,
): HeroResult? {
    val scopes = stat.scopes.orEmpty()
    val keys = stat.keys
    return if (keys !=
        null
    ) {
        slamHero(stat, keys.map { it.key to it.label }, scopes, blocks)
    } else {
        keyHero(stat, scopes, blocks)
    }
}

/** Several keys of one scope added up: a key the source leaves out counts 0 (DATA_FORMAT 5b, tennis). */
private fun slamHero(
    stat: CardStat,
    keys: List<Pair<String, String>>,
    scopes: List<String>,
    blocks: Map<String, CareerStats>,
): HeroResult? {
    val used = scopes.mapNotNull { blocks[it] }
    val parts = keys.map { (key, label) -> label to used.sumOf { SportText.tenths(it.stats[key]) ?: 0L } }
    val shown =
        if (stat.split) {
            parts
                .filter {
                    it.second != 0L
                }.map { SportStatPart(it.first, SportText.count(it.second)) }
        } else {
            emptyList()
        }
    return if (used.isEmpty()) {
        null
    } else {
        HeroResult(
            SportHero(
                stat.label,
                SportText.count(
                    parts.sumOf {
                        it.second
                    },
                ),
                shown,
            ),
            Source(used, scopes, true),
        )
    }
}

private fun keyHero(
    stat: CardStat,
    scopes: List<String>,
    blocks: Map<String, CareerStats>,
): HeroResult? {
    val key = stat.key
    val number = key?.let { number(stat, it, scopes, blocks) }
    val split = stat.split && stat.combine == Combine.SUM
    val parts =
        if (split) {
            number?.source?.blocks.orEmpty().map {
                SportStatPart(
                    it.scope,
                    SportText.count(SportText.tenths(it.stats[key]) ?: 0L),
                )
            }
        } else {
            emptyList()
        }
    return number?.let { HeroResult(SportHero(stat.label, it.value, parts), it.source) }
}

private fun tileNumber(
    stat: CardStat,
    blocks: Map<String, CareerStats>,
    athlete: Athlete,
): TileResult? {
    val awards = stat.awards?.let { names -> athlete.awards.count { it.name in names } }
    val number = stat.key?.let { number(stat, it, stat.scopes.orEmpty(), blocks) }
    return when {
        awards != null -> if (awards == 0) null else TileResult(stat.label, awards.toString(), null)
        number != null -> TileResult(stat.label, number.value, number.source)
        else -> null
    }
}

private fun number(
    stat: CardStat,
    key: String,
    scopes: List<String>,
    blocks: Map<String, CareerStats>,
): Number? {
    val used = scopes.mapNotNull { blocks[it] }
    val values = used.map { SportText.tenths(it.stats[key]) }
    return when {
        used.isEmpty() -> {
            null
        }

        // Only when every block of the athlete in these scopes has the key; a partial total is never shown.
        stat.combine == Combine.SUM -> {
            if (values.any { it == null }) {
                null
            } else {
                Number(
                    SportText.count(values.sumOf { it ?: 0L }),
                    Source(used, scopes, true),
                )
            }
        }

        else -> {
            used.first().stats[key]?.let {
                Number(
                    SportText.display(key, it),
                    Source(listOf(used.first()), scopes, false),
                )
            }
        }
    }
}

private fun coversText(
    profile: CardProfile,
    source: Source?,
): String {
    val have = source?.blocks.orEmpty().map { it.scope }
    // A summed number may leave out a scope the article lacks, so the card names what was added.
    val named = profile.covers == null || (source?.summed == true && have.size < source.scopes.size)
    val what =
        if (named) {
            SportText.names(
                have,
            )
        } else {
            profile.covers.orEmpty().replace("{scope}", have.firstOrNull().orEmpty())
        }
    return what + SportText.currency(source?.blocks.orEmpty())
}

private object SportText {
    private const val TEN = 10L
    private const val GROUP = 3
    private const val WEEK = "week"
    private val COUNT = Regex("""(\d+)(?:\.(\d))?""")
    private val WHOLE = Regex("""\d+""")
    private val RECORD = Regex("""\d+-\d+""")
    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    /** "Test", "Test and ODI", "Test, ODI and T20I". */
    fun names(scopes: List<String>): String =
        if (scopes.size < 2) scopes.joinToString() else scopes.dropLast(1).joinToString(", ") + " and " + scopes.last()

    /** How current the numbers are: the period the source named, else the year, else the latest date. */
    fun currency(blocks: List<CareerStats>): String {
        val through = blocks.singleOrNull()?.through
        val asOf = blocks.mapNotNull { it.asOf }.maxOrNull()
        return when {
            through != null -> (if (WEEK in through) ", to " else ", through ") + through
            asOf == null -> ""
            asOf.month == null -> ", through ${asOf.year}"
            else -> " · " + date(asOf)
        }
    }

    private fun date(date: PartialDate): String {
        val month = MONTHS[(date.month ?: 1) - 1]
        return date.day?.let { "$it $month ${date.year}" } ?: "$month ${date.year}"
    }

    /** Value text exactly as stored, with digits grouped, a win-loss dash and "No." before a ranking. */
    fun display(
        key: String,
        value: String,
    ): String =
        when {
            key == "best_ranking" || key == "current_ranking" -> "No. $value"
            RECORD.matches(value) -> value.replace('-', '–')
            WHOLE.matches(value) -> groupDigits(value)
            else -> value
        }

    private fun groupDigits(digits: String): String =
        digits
            .reversed()
            .chunked(GROUP)
            .joinToString(",")
            .reversed()

    /** A count in tenths: whole or half numbers add up exactly. Null when the text is not a count. */
    fun tenths(text: String?): Long? {
        val match = text?.let { COUNT.matchEntire(it) }
        val fraction = match?.groupValues?.get(2).orEmpty()
        return match?.let { it.groupValues[1].toLong() * TEN + (fraction.toLongOrNull() ?: 0L) }
    }

    fun count(tenths: Long): String {
        val whole = groupDigits((tenths / TEN).toString())
        return if (tenths % TEN == 0L) whole else "$whole.${tenths % TEN}"
    }

    /** Position to group by sport (DATA_FORMAT section 5d); only entries that have a group. */
    val POSITION_GROUPS: Map<String, Map<String, String>> =
        mapOf(
            "cricket" to
                mapOf(
                    "opening batter" to "batter",
                    "top-order batter" to "batter",
                    "middle-order batter" to "batter",
                    "lower-order batter" to "batter",
                    "fast bowler" to "bowler",
                    "medium-pace bowler" to "bowler",
                    "spin bowler" to "bowler",
                    "batting all-rounder" to "all-rounder",
                    "bowling all-rounder" to "all-rounder",
                ),
            "basketball" to
                mapOf(
                    "point guard" to "guard",
                    "shooting guard" to "guard",
                    "small forward" to "forward",
                    "power forward" to "forward",
                ),
            "baseball" to
                mapOf(
                    "starting pitcher" to "pitcher",
                    "relief pitcher" to "pitcher",
                    "closer" to "pitcher",
                    "first baseman" to "infielder",
                    "second baseman" to "infielder",
                    "third baseman" to "infielder",
                    "shortstop" to "infielder",
                    "left fielder" to "outfielder",
                    "center fielder" to "outfielder",
                    "right fielder" to "outfielder",
                ),
            "american_football" to
                mapOf(
                    "fullback" to "running back",
                    "offensive tackle" to "offensive lineman",
                    "offensive guard" to "offensive lineman",
                    "center" to "offensive lineman",
                    "defensive end" to "defensive lineman",
                    "defensive tackle" to "defensive lineman",
                    "inside linebacker" to "linebacker",
                    "outside linebacker" to "linebacker",
                    "cornerback" to "defensive back",
                    "safety" to "defensive back",
                ),
        )
}
