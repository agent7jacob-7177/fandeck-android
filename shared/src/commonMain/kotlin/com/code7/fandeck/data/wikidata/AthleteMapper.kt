package com.code7.fandeck.data.wikidata

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Award
import com.code7.fandeck.data.model.Links
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.Photo
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.data.model.Text
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.round

/**
 * Maps a Wikidata entity to an [Athlete] (docs/DATA_FORMAT.md section 7).
 * Port of `tools/content/wikidata_map.py`. Pure and total: a missing or wrongly typed field is absent.
 */
@Suppress("TooManyFunctions")
object AthleteMapper {
    private const val WIKIPEDIA_BASE = "https://en.wikipedia.org/wiki/"
    private const val WIKIDATA_BASE = "https://www.wikidata.org/wiki/"
    private const val SAFE_URL_CHARS = "_(),.'-:~"
    private const val HEX_RADIX = 16
    private const val BYTE_MASK = 0xFF
    private const val ASCII_LIMIT = 128
    private const val INTRO_LICENCE = "CC BY-SA 4.0"

    private val linkProps =
        listOf(
            "official_site" to "P856",
            "x" to "P2002",
            "instagram" to "P2003",
            "facebook" to "P2013",
            "youtube_channel_id" to "P2397",
            "bluesky" to "P12361",
        )
    private val labelProps = listOf("P19", "P27", "P1532", "P413", "P54", "P166")
    private val labelLanguages = listOf("en", "mul")

    private val youth = Regex("""under-\d+|\bU-?\d{2}\b""", RegexOption.IGNORE_CASE)
    private val national = Regex("""\bnational\b""", RegexOption.IGNORE_CASE)
    private val nonSeniorNational = Regex("""\b(?:B|C|A2|youth|League XI)\b|\bA['’](?!\w)""")
    private val allowedLicence =
        Regex(
            """^(CC BY(-SA)? \d(\.\d)?( [a-z-]+)?|CC0( \d\.\d)?|Public domain|PD.*)$""",
            RegexOption.IGNORE_CASE,
        )

    /** Returns the `"en"` label value, else `"mul"`, or null when neither is present and non-empty. */
    internal fun pickLabel(entity: JsonObject?): String? {
        val labels = entity?.obj("labels") ?: return null
        return labelLanguages.firstNotNullOfOrNull { lang ->
            labels.obj(lang)?.string("value")?.takeIf { it.isNotEmpty() }
        }
    }

    /** Ids whose English (or `mul`) labels [map] needs, in first-seen order. */
    fun referencedIds(entity: JsonObject): List<String> {
        val seen = LinkedHashSet<String>()
        for (prop in labelProps) {
            // Every place of birth: birthPlace may need the town behind a hospital.
            val statements = if (prop == "P19") Claims.allStatements(entity, prop) else Claims.statements(entity, prop)
            for (statement in statements) {
                Claims.itemId(statement.mainsnak())?.let { seen.add(it) }
            }
        }
        return seen.toList()
    }

    /** The Commons file name of the first usable `P18` image statement, or null. */
    fun photoFileName(entity: JsonObject): String? =
        Claims
            .statements(entity, "P18")
            .firstNotNullOfOrNull {
                (
                    Claims.value(
                        it.mainsnak(),
                    ) as? JsonPrimitive
                )?.takeIf(JsonPrimitive::isString)?.content
            }?.takeIf { it.isNotBlank() }

    /** The title of the `enwiki` sitelink, or null. */
    fun wikipediaTitle(entity: JsonObject): String? =
        entity
            .obj("sitelinks")
            ?.obj("enwiki")
            ?.string("title")
            ?.takeIf { it.isNotEmpty() }

    fun teamKind(label: String): TeamKind =
        when {
            youth.containsMatchIn(label) -> TeamKind.YOUTH
            national.containsMatchIn(label) && nonSeniorNational.containsMatchIn(label) -> TeamKind.YOUTH
            national.containsMatchIn(label) -> TeamKind.NATIONAL
            else -> TeamKind.CLUB
        }

    fun map(
        entity: JsonObject,
        labels: Map<String, String>,
        sports: List<SportConfig>,
        intro: Text? = null,
        photo: Photo? = null,
    ): Athlete {
        val id = entity.string("id").orEmpty()
        val sport = sportFor(entity, sports)
        val links = links(entity)
        val sources =
            listOfNotNull(
                WIKIDATA_BASE + id,
                links.wikipedia,
                photo?.pageUrl?.takeIf { it.isNotEmpty() },
            )
        return Athlete(
            id = id,
            name = pickLabel(entity) ?: id,
            description =
                entity
                    .obj("descriptions")
                    ?.obj("en")
                    ?.string("value")
                    ?.takeIf { it.isNotEmpty() },
            sport = sport?.id ?: "other",
            reviewed = false,
            birthDate = firstDate(entity, "P569"),
            deathDate = firstDate(entity, "P570"),
            birthPlace = Career.birthPlace(entity, labels),
            countries = Career.labelsOf(entity, "P1532", labels).ifEmpty { Career.labelsOf(entity, "P27", labels) },
            positions =
                DataRules.normalisePositions(Career.labelsOf(entity, "P413", labels), sport?.id ?: "other"),
            heightCm = Career.heightCm(entity)?.takeIf { it != 0 },
            intro = intro,
            photo = photo,
            teams = Career.teams(entity, labels, sport),
            awards = Career.awards(entity, labels),
            links = links,
            sources = sources,
        )
    }

    /** The data rules again, for an athlete cached by a version that kept the raw values. */
    fun applyDataRules(athlete: Athlete): Athlete =
        athlete.copy(
            positions = DataRules.normalisePositions(athlete.positions, athlete.sport),
            photo = athlete.photo?.let { it.copy(credit = DataRules.credit(it.credit) ?: DataRules.UNKNOWN_AUTHOR) },
        )

    /** Commons `imageinfo` (with `extmetadata` and a thumb URL) to [Photo], or null when not usable. */
    fun photoFromImageInfo(info: JsonObject?): Photo? {
        val meta = info?.obj("extmetadata")
        val licence =
            meta
                ?.obj("LicenseShortName")
                ?.string("value")
                ?.trim()
                .orEmpty()
        val credit = DataRules.credit(meta?.obj("Artist")?.string("value")).orEmpty()
        val pageUrl = info?.string("descriptionurl").orEmpty()
        val url = info?.string("thumburl").orEmpty().ifEmpty { info?.string("url").orEmpty() }
        val usable =
            licence.isNotEmpty() && credit.isNotEmpty() && pageUrl.isNotEmpty() && url.isNotEmpty() &&
                allowedLicence.matches(licence)
        return if (usable) {
            Photo(
                url = url,
                pageUrl = pageUrl,
                credit = credit,
                licence = licence,
                licenceUrl = meta?.obj("LicenseUrl")?.string("value")?.takeIf { it.isNotEmpty() },
            )
        } else {
            null
        }
    }

    /** Wikipedia REST summary to [Text], or null. */
    fun introFromSummary(summary: JsonObject?): Text? {
        val extract = summary?.string("extract").orEmpty()
        val url =
            summary
                ?.obj("content_urls")
                ?.obj("desktop")
                ?.string("page")
                .orEmpty()
        return if (extract.isEmpty() || url.isEmpty()) null else Text(extract, url, INTRO_LICENCE)
    }

    private fun firstDate(
        entity: JsonObject,
        prop: String,
    ): PartialDate? =
        Claims.statements(entity, prop).firstOrNull()?.let {
            Claims.partialDate(Claims.value(it.mainsnak()) as? JsonObject)
        }

    // Fields

    internal fun sportFor(
        entity: JsonObject,
        sports: List<SportConfig>,
    ): SportConfig? {
        val ids = Claims.statements(entity, "P641").mapNotNull { Claims.itemId(it.mainsnak()) }
        return ids.firstNotNullOfOrNull { item -> sports.firstOrNull { item in it.wikidataSportQids } }
    }

    private fun links(entity: JsonObject): Links {
        val title =
            entity
                .obj("sitelinks")
                ?.obj("enwiki")
                ?.string("title")
                ?.takeIf { it.isNotEmpty() }
        val found =
            linkProps.associate { (key, prop) ->
                key to
                    Claims
                        .statements(entity, prop)
                        .firstNotNullOfOrNull {
                            (
                                Claims.value(
                                    it.mainsnak(),
                                ) as? JsonPrimitive
                            )?.takeIf(JsonPrimitive::isString)
                        }?.content
                        ?.takeIf { it.isNotEmpty() }
            }
        return Links(
            wikipedia = title?.let { WIKIPEDIA_BASE + percentEncode(it.replace(' ', '_')) },
            officialSite = found["official_site"],
            x = found["x"],
            instagram = found["instagram"],
            facebook = found["facebook"],
            youtubeChannelId = found["youtube_channel_id"],
            bluesky = found["bluesky"],
        )
    }

    /** Same as Python `urllib.parse.quote(text, safe="_(),.'-:")`: UTF-8 bytes, upper-case hex. */
    private fun percentEncode(text: String): String {
        val out = StringBuilder()
        for (byte in text.encodeToByteArray()) {
            val code = byte.toInt() and BYTE_MASK
            val char = code.toChar()
            if (code < ASCII_LIMIT && (char.isAsciiLetterOrDigit() || char in SAFE_URL_CHARS)) {
                out.append(char)
            } else {
                out.append('%').append(code.toString(HEX_RADIX).uppercase().padStart(2, '0'))
            }
        }
        return out.toString()
    }

    private fun Char.isAsciiLetterOrDigit(): Boolean = this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'
}

private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.mainsnak(): JsonObject = obj("mainsnak") ?: JsonObject(emptyMap())

private object Claims {
    private const val MIN_YEAR_PRECISION = 9
    private const val MONTH_PRECISION = 10
    private const val YEAR_PRECISION = 9
    private val historyProps = setOf("P54", "P166", "P413")
    private val time = Regex("""^\+(\d{4})-(\d{2})-(\d{2})T""")
    private val number = Regex("""[+-]?(\d+(\.\d*)?|\.\d+)([eE][+-]?\d+)?""")

    fun statements(
        entity: JsonObject,
        prop: String,
    ): List<JsonObject> {
        val kept = allStatements(entity, prop)
        return if (prop in historyProps) {
            kept
        } else {
            kept.filter { it.string("rank") == "preferred" }.ifEmpty { kept }
        }
    }

    /** Statements with a value and not deprecated, whatever their rank. */
    fun allStatements(
        entity: JsonObject,
        prop: String,
    ): List<JsonObject> =
        (entity.obj("claims")?.get(prop) as? JsonArray)
            .orEmpty()
            .mapNotNull { it as? JsonObject }
            .filter { it.string("rank") != "deprecated" && it.mainsnak().string("snaktype") == "value" }

    fun value(snak: JsonObject): JsonElement? = snak.obj("datavalue")?.get("value")

    fun itemId(snak: JsonObject): String? = (value(snak) as? JsonObject)?.string("id")?.takeIf { it.isNotEmpty() }

    fun qualifier(
        statement: JsonObject,
        prop: String,
    ): JsonObject? =
        (statement.obj("qualifiers")?.get(prop) as? JsonArray)
            .orEmpty()
            .mapNotNull { it as? JsonObject }
            .firstOrNull { it.string("snaktype") == "value" }

    fun qualifierDate(
        statement: JsonObject,
        prop: String,
    ): PartialDate? = qualifier(statement, prop)?.let { partialDate(value(it) as? JsonObject) }

    /** Every readable date of a qualifier: one award statement often carries all the years it was won. */
    fun qualifierDates(
        statement: JsonObject,
        prop: String,
    ): List<PartialDate> =
        (statement.obj("qualifiers")?.get(prop) as? JsonArray)
            .orEmpty()
            .mapNotNull { it as? JsonObject }
            .filter { it.string("snaktype") == "value" }
            .mapNotNull { partialDate(value(it) as? JsonObject) }

    fun qualifierInt(
        statement: JsonObject,
        prop: String,
    ): Int? {
        val amount = ((qualifier(statement, prop)?.let(::value) as? JsonObject)?.string("amount"))
        return parseNumber(amount)?.toInt()
    }

    fun parseNumber(text: String?): Double? =
        text
            ?.trim()
            ?.takeIf { number.matches(it) }
            ?.toDoubleOrNull()
            ?.takeIf { it.isFinite() }

    // Dates

    fun partialDate(value: JsonObject?): PartialDate? {
        val match = value?.string("time")?.let { time.find(it) }
        val precision = (value?.get("precision") as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt() ?: 0
        if (match == null || precision < MIN_YEAR_PRECISION) return null
        val (year, month, day) = match.destructured
        val text =
            when (precision) {
                YEAR_PRECISION -> year
                MONTH_PRECISION -> "$year-$month"
                else -> "$year-$month-$day"
            }
        return PartialDate.parseOrNull(text)
    }
}

private object Career {
    private const val LOAN = "Q2914547"
    private const val METRE = "Q11573"
    private const val CENTIMETRE = "Q174728"
    private const val CENTIMETRES_PER_METRE = 100

    // "Hospital Dr. Nélio Mendonça", not "L'Hospitalet de Llobregat".
    private val building =
        Regex("""\b(hospital|clinic|clínica|clinique|klinik|maternity|infirmary)\b""", RegexOption.IGNORE_CASE)
    private val statProps = mapOf("appearances" to "P1350", "goals" to "P1351")

    fun labelsOf(
        entity: JsonObject,
        prop: String,
        labels: Map<String, String>,
    ): List<String> =
        Claims
            .statements(entity, prop)
            .mapNotNull { Claims.itemId(it.mainsnak())?.let(labels::get)?.takeIf { label -> label.isNotEmpty() } }
            .distinct()

    fun heightCm(entity: JsonObject): Int? =
        Claims.statements(entity, "P2048").firstNotNullOfOrNull { statement ->
            val value = Claims.value(statement.mainsnak()) as? JsonObject
            val amount = Claims.parseNumber(value?.string("amount"))
            when {
                amount == null -> {
                    null
                }

                value?.string("unit").orEmpty().substringAfterLast('/') == METRE -> {
                    round(amount * CENTIMETRES_PER_METRE).toInt()
                }

                value?.string("unit").orEmpty().substringAfterLast('/') == CENTIMETRE -> {
                    round(amount).toInt()
                }

                else -> {
                    null
                }
            }
        }

    fun teams(
        entity: JsonObject,
        labels: Map<String, String>,
        sport: SportConfig?,
    ): List<TeamSpell> {
        val statKeys = sport?.teamStatKeys.orEmpty().map { it.key }
        return Claims
            .statements(entity, "P54")
            .mapNotNull { spell(it, labels, statKeys) }
            .sortedWith(compareBy<TeamSpell> { it.start == null }.thenBy { it.start })
    }

    fun spell(
        statement: JsonObject,
        labels: Map<String, String>,
        statKeys: List<String>,
    ): TeamSpell? {
        val teamId = Claims.itemId(statement.mainsnak())
        val name = teamId?.let(labels::get)?.takeIf { it.isNotEmpty() }
        if (teamId == null || name == null) return null
        val transaction = Claims.qualifier(statement, "P1642")
        val stats = LinkedHashMap<String, Int>()
        for (key in statKeys) {
            statProps[key]?.let { Claims.qualifierInt(statement, it) }?.let { stats[key] = it }
        }
        return TeamSpell(
            teamId = teamId,
            teamName = name,
            kind = AthleteMapper.teamKind(name),
            start = Claims.qualifierDate(statement, "P580"),
            end = Claims.qualifierDate(statement, "P582"),
            loan = transaction != null && Claims.itemId(transaction) == LOAN,
            stats = stats,
        )
    }

    /** One award per date of each `P166` statement, one undated award for a statement without dates. */
    fun awards(
        entity: JsonObject,
        labels: Map<String, String>,
    ): List<Award> {
        val awards =
            Claims
                .statements(entity, "P166")
                .flatMap { statement ->
                    val name = Claims.itemId(statement.mainsnak())?.let(labels::get)?.takeIf { it.isNotEmpty() }
                    val dates = Claims.qualifierDates(statement, "P585").ifEmpty { listOf(null) }
                    if (name == null) emptyList() else dates.map { Award(name, it) }
                }.distinct()
        // "2015" next to "2015-11" is a second statement for the same win.
        val finer = awards.filterNot { it.isYearOnly() }.map { it.name to it.year?.year }.toSet()
        return awards.filterNot { it.isYearOnly() && (it.name to it.year?.year) in finer }
    }

    private fun Award.isYearOnly(): Boolean = year != null && year.month == null

    /** The label of `P19`; for a hospital, the town another statement names, when there is one. */
    fun birthPlace(
        entity: JsonObject,
        labels: Map<String, String>,
    ): String? {
        val place = labelsOf(entity, "P19", labels).firstOrNull()
        if (place == null || !building.containsMatchIn(place)) return place
        val places = Claims.allStatements(entity, "P19").mapNotNull { Claims.itemId(it.mainsnak())?.let(labels::get) }
        return places.firstOrNull { it.isNotEmpty() && !building.containsMatchIn(it) } ?: place
    }
}
