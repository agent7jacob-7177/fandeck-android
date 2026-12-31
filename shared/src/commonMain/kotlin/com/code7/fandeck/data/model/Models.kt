package com.code7.fandeck.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ContentIndex(
    @SerialName("schema_version")
    val schemaVersion: Int = 1,
    @SerialName("generated_at")
    val generatedAt: String? = null,
    @SerialName("sports")
    val sports: List<SportConfig> = emptyList(),
    @SerialName("packs")
    val packs: List<PackRef> = emptyList(),
    /** More packs per sport, downloaded and never bundled (DATA_FORMAT section 3, `extra_packs`). */
    @SerialName("extra_packs")
    val extraPacks: List<ExtraPackRef> = emptyList(),
    /** Decks that are a view over the extra packs by club (DATA_FORMAT section 3, `club_decks`). */
    @SerialName("club_decks")
    val clubDecks: List<ClubDeckRef> = emptyList(),
    /** Packs for the five non-soccer sports (DATA_FORMAT section 3, `sport_packs`). */
    @SerialName("sport_packs")
    val sportPacks: List<SportPackRef> = emptyList(),
)

@Serializable
data class SportConfig(
    @SerialName("id")
    val id: String,
    @SerialName("name")
    val name: String,
    @SerialName("wikidata_sport_qids")
    val wikidataSportQids: List<String> = emptyList(),
    @SerialName("position_label")
    val positionLabel: String,
    @SerialName("team_stat_keys")
    val teamStatKeys: List<StatKey> = emptyList(),
    @SerialName("card_stat_keys")
    val cardStatKeys: List<String> = emptyList(),
    /** Card profiles for this sport (DATA_FORMAT section 5c). Soccer has none. */
    @SerialName("card_profiles")
    val cardProfiles: List<CardProfile> = emptyList(),
)

@Serializable
data class StatKey(
    @SerialName("key")
    val key: String,
    @SerialName("label")
    val label: String,
)

/** Combine mode for a card stat (DATA_FORMAT section 5c). */
@Serializable
enum class Combine {
    @SerialName("sum")
    SUM,

    @SerialName("single")
    SINGLE,
}

/**
 * One large number or small tile of a card profile (DATA_FORMAT section 5c): one stat [key] over
 * [scopes], several [keys] of one scope added up, or the number of [awards] with one of these names.
 */
@Serializable
data class CardStat(
    /** Single stat key; present when [keys] and [awards] are null. */
    @SerialName("key")
    val key: String? = null,
    /** Multiple stat keys; present when [key] and [awards] are null. */
    @SerialName("keys")
    val keys: List<StatKey>? = null,
    @SerialName("label")
    val label: String,
    /** Scopes to look up; present when [awards] is null. */
    @SerialName("scopes")
    val scopes: List<String>? = null,
    @SerialName("combine")
    val combine: Combine? = null,
    @SerialName("split")
    val split: Boolean = false,
    /** Award names to count; present when [key] and [keys] are null. */
    @SerialName("awards")
    val awards: List<String>? = null,
)

/** A card profile for a sport (DATA_FORMAT section 5c). */
@Serializable
data class CardProfile(
    @SerialName("id")
    val id: String,
    @SerialName("positions")
    val positions: List<String> = emptyList(),
    @SerialName("covers")
    val covers: String? = null,
    @SerialName("hero")
    val hero: List<CardStat> = emptyList(),
    @SerialName("tiles")
    val tiles: List<CardStat> = emptyList(),
)

@Serializable
data class PackRef(
    @SerialName("sport")
    val sport: String,
    @SerialName("pack_version")
    val packVersion: Int,
    @SerialName("count")
    val count: Int,
    @SerialName("path")
    val path: String,
)

/** An `extra_packs` entry of the index (DATA_FORMAT section 3). */
@Serializable
data class ExtraPackRef(
    @SerialName("sport")
    val sport: String,
    @SerialName("pack_id")
    val packId: String,
    @SerialName("pack_version")
    val packVersion: Int,
    @SerialName("count")
    val count: Int = 0,
    @SerialName("path")
    val path: String,
    @SerialName("bundled")
    val bundled: Boolean = false,
    @SerialName("title")
    val title: String,
) {
    /**
     * Whether the entry is safe to use: [packId] names a file in the app's own directory and [path]
     * stays under the base URL. An entry that is not is skipped, never an error.
     */
    val usable: Boolean
        get() =
            PACK_ID.matches(packId) && PATH.matches(path) && !path.endsWith("/pack.json") &&
                path.startsWith("$sport/") && packVersion > 0 && title.isNotBlank()

    private companion object {
        val PACK_ID = Regex("^[a-z0-9][a-z0-9-]{0,63}$")
        val PATH = Regex("^[a-z0-9_]+/[a-z0-9][a-z0-9_-]*\\.json$")
    }
}

/** A `club_decks` entry of the index (DATA_FORMAT section 3), e.g. the Champions League. */
@Serializable
data class ClubDeckRef(
    @SerialName("deck_id")
    val deckId: String,
    @SerialName("sport")
    val sport: String,
    @SerialName("title")
    val title: String,
    /** Team names as the extra packs' athletes write them in `team`. */
    @SerialName("clubs")
    val clubs: List<String> = emptyList(),
) {
    /** Whether the entry can be offered; one that cannot is skipped, never an error. */
    val usable: Boolean
        get() = DECK_ID.matches(deckId) && title.isNotBlank() && clubs.isNotEmpty()

    private companion object {
        val DECK_ID = Regex("^[a-z0-9][a-z0-9-]{0,63}$")
    }
}

/** A `sport_packs` entry of the index (DATA_FORMAT section 3). */
@Serializable
data class SportPackRef(
    @SerialName("sport")
    val sport: String,
    @SerialName("pack_id")
    val packId: String,
    @SerialName("pack_version")
    val packVersion: Int,
    @SerialName("count")
    val count: Int = 0,
    @SerialName("path")
    val path: String,
    @SerialName("title")
    val title: String,
    @SerialName("featured")
    val featured: Boolean = false,
) {
    /** Whether the entry is safe to use. */
    val usable: Boolean
        get() =
            PACK_ID.matches(packId) &&
                PATH.matches(path) &&
                !path.endsWith("/pack.json") &&
                path.startsWith("$sport/") &&
                packVersion > 0 &&
                title.isNotBlank()

    private companion object {
        val PACK_ID = Regex("^[a-z0-9][a-z0-9-]{0,63}$")
        val PATH = Regex("^[a-z0-9_]+/[a-z0-9][a-z0-9_-]*\\.json$")
    }
}

@Serializable
data class Pack(
    @SerialName("schema_version")
    val schemaVersion: Int = 1,
    @SerialName("pack_version")
    val packVersion: Int,
    @SerialName("sport")
    val sport: String,
    @SerialName("generated_at")
    val generatedAt: String? = null,
    @SerialName("licence")
    val licence: String? = null,
    @SerialName("athletes")
    val athletes: List<Athlete> = emptyList(),
    /** Extra packs only (DATA_FORMAT section 4a). */
    @SerialName("pack_id")
    val packId: String? = null,
    @SerialName("title")
    val title: String? = null,
)

@Serializable
data class Athlete(
    @SerialName("id")
    val id: String,
    @SerialName("name")
    val name: String,
    @SerialName("description")
    val description: String? = null,
    @SerialName("sport")
    val sport: String,
    @SerialName("reviewed")
    val reviewed: Boolean,
    @SerialName("birth_date")
    val birthDate: PartialDate? = null,
    @SerialName("death_date")
    val deathDate: PartialDate? = null,
    @SerialName("birth_place")
    val birthPlace: String? = null,
    @SerialName("countries")
    val countries: List<String> = emptyList(),
    @SerialName("positions")
    val positions: List<String> = emptyList(),
    @SerialName("height_cm")
    val heightCm: Int? = null,
    @SerialName("intro")
    val intro: Text? = null,
    @SerialName("photo")
    val photo: Photo? = null,
    @SerialName("teams")
    val teams: List<TeamSpell> = emptyList(),
    @SerialName("awards")
    val awards: List<Award> = emptyList(),
    @SerialName("facts")
    val facts: List<Fact> = emptyList(),
    @SerialName("events")
    val events: List<Event> = emptyList(),
    @SerialName("links")
    val links: Links = Links(),
    @SerialName("sources")
    val sources: List<String> = emptyList(),
    @SerialName("review")
    val review: Review? = null,
    /** The team an extra pack lists the athlete for, e.g. "Argentina" (DATA_FORMAT section 5). */
    @SerialName("team")
    val team: String? = null,
    @SerialName("squad_number")
    val squadNumber: Int? = null,
    /** Tennis only: `Right-handed` or `Left-handed` (DATA_FORMAT section 5). */
    @SerialName("plays")
    val plays: String? = null,
    /** Career totals across all competitions, when the pack provides them. */
    @SerialName("all_competitions")
    val allCompetitions: AllCompetitions? = null,
    /** The revision the running spells were last read from; packs do not carry it yet (docs/STATS_JSON.md). */
    @SerialName("stats_revid")
    val statsRevid: Long? = null,
    /** Numbers by scope for the five non-soccer sports (DATA_FORMAT section 5b). */
    @SerialName("career_stats")
    val careerStats: List<CareerStats> = emptyList(),
    /** What the player is known for; null when there is none or the pack's is invalid (DATA_FORMAT "Signature"). */
    @SerialName("signature")
    @Serializable(with = SignatureOrNull::class)
    val signature: Signature? = null,
)

/** Career totals across all club competitions plus senior international (DATA_FORMAT section 5). */
@Serializable
data class AllCompetitions(
    @SerialName("goals")
    val goals: Int,
    @SerialName("appearances")
    val appearances: Int? = null,
    /** The league and senior international parts of the totals; the rest is cups. All four or none. */
    @SerialName("league_goals")
    val leagueGoals: Int? = null,
    @SerialName("league_appearances")
    val leagueAppearances: Int? = null,
    @SerialName("country_goals")
    val countryGoals: Int? = null,
    @SerialName("country_appearances")
    val countryAppearances: Int? = null,
    @SerialName("as_of")
    val asOf: PartialDate? = null,
    @SerialName("source_url")
    val sourceUrl: String? = null,
    @SerialName("revid")
    val revid: Long? = null,
)

/** Career stats for the five non-soccer sports (DATA_FORMAT section 5b). */
@Serializable
data class CareerStats(
    @SerialName("scope")
    val scope: String,
    @SerialName("stats")
    val stats: Map<String, String> = emptyMap(),
    @SerialName("as_of")
    val asOf: PartialDate? = null,
    @SerialName("through")
    val through: String? = null,
    @SerialName("source_url")
    val sourceUrl: String? = null,
    @SerialName("revid")
    val revid: Long? = null,
)

@Serializable
data class Text(
    @SerialName("text")
    val text: String,
    @SerialName("source_url")
    val sourceUrl: String? = null,
    @SerialName("licence")
    val licence: String? = null,
)

@Serializable
data class Photo(
    @SerialName("url")
    val url: String,
    @SerialName("page_url")
    val pageUrl: String,
    @SerialName("credit")
    val credit: String,
    @SerialName("licence")
    val licence: String,
    @SerialName("licence_url")
    val licenceUrl: String? = null,
    /** Centre of the face, each 0 to 1 across the picture; the crop centres on it. Absent: today's crop. */
    @SerialName("focus")
    val focus: PhotoFocus? = null,
)

/** A point in a picture as a fraction of its width and height (DATA_FORMAT `photo.focus`). */
@Serializable
data class PhotoFocus(
    @SerialName("x")
    val x: Float,
    @SerialName("y")
    val y: Float,
)

@Serializable
data class TeamSpell(
    @SerialName("team_id")
    val teamId: String,
    @SerialName("team_name")
    val teamName: String,
    @SerialName("kind")
    val kind: TeamKind,
    @SerialName("start")
    val start: PartialDate? = null,
    @SerialName("end")
    val end: PartialDate? = null,
    @SerialName("loan")
    val loan: Boolean = false,
    @SerialName("stats")
    val stats: Map<String, Int> = emptyMap(),
)

@Serializable
data class Award(
    @SerialName("name")
    val name: String,
    @SerialName("year")
    val year: PartialDate? = null,
)

@Serializable
data class Fact(
    @SerialName("text")
    val text: String,
    @SerialName("source_url")
    val sourceUrl: String? = null,
)

@Serializable
data class Event(
    @SerialName("date")
    val date: PartialDate? = null,
    @SerialName("kind")
    val kind: EventKind,
    @SerialName("text")
    val text: String,
    @SerialName("source_url")
    val sourceUrl: String? = null,
)

@Serializable
data class Links(
    @SerialName("wikipedia")
    val wikipedia: String? = null,
    @SerialName("official_site")
    val officialSite: String? = null,
    @SerialName("x")
    val x: String? = null,
    @SerialName("instagram")
    val instagram: String? = null,
    @SerialName("facebook")
    val facebook: String? = null,
    @SerialName("youtube_channel_id")
    val youtubeChannelId: String? = null,
    @SerialName("bluesky")
    val bluesky: String? = null,
)

@Serializable
data class Review(
    @SerialName("status")
    val status: ReviewStatus,
    @SerialName("checked_by")
    val checkedBy: String? = null,
    @SerialName("approved_by")
    val approvedBy: String? = null,
    @SerialName("flags")
    val flags: List<String> = emptyList(),
)

@Serializable
enum class TeamKind {
    @SerialName("club")
    CLUB,

    @SerialName("national")
    NATIONAL,

    @SerialName("youth")
    YOUTH,
}

@Serializable
enum class EventKind {
    @SerialName("debut")
    DEBUT,

    @SerialName("milestone")
    MILESTONE,

    @SerialName("record")
    RECORD,

    @SerialName("injury")
    INJURY,

    @SerialName("retirement")
    RETIREMENT,

    @SerialName("other")
    OTHER,
}

@Serializable
enum class ReviewStatus {
    @SerialName("draft")
    DRAFT,

    @SerialName("checked")
    CHECKED,

    @SerialName("approved")
    APPROVED,
}
