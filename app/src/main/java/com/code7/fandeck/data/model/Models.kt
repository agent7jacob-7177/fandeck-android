package com.code7.fandeck.data.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.element
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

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
)

@Serializable
data class StatKey(
    @SerialName("key")
    val key: String,
    @SerialName("label")
    val label: String,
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
    val licenceUrl: String,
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

@Serializable(with = TeamKindSerializer::class)
enum class TeamKind {
    @SerialName("club")
    CLUB,

    @SerialName("national")
    NATIONAL,

    @SerialName("youth")
    YOUTH,
}

object TeamKindSerializer : KSerializer<TeamKind> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("TeamKind")

    override fun serialize(
        encoder: Encoder,
        value: TeamKind,
    ) {
        val str =
            when (value) {
                TeamKind.CLUB -> "club"
                TeamKind.NATIONAL -> "national"
                TeamKind.YOUTH -> "youth"
            }
        encoder.encodeString(str)
    }

    override fun deserialize(decoder: Decoder): TeamKind {
        val str = decoder.decodeString()
        return when (str) {
            "club" -> TeamKind.CLUB
            "national" -> TeamKind.NATIONAL
            "youth" -> TeamKind.YOUTH
            else -> throw IllegalArgumentException("Unknown TeamKind: $str")
        }
    }
}

@Serializable(with = EventKindSerializer::class)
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

object EventKindSerializer : KSerializer<EventKind> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("EventKind")

    override fun serialize(
        encoder: Encoder,
        value: EventKind,
    ) {
        val str =
            when (value) {
                EventKind.DEBUT -> "debut"
                EventKind.MILESTONE -> "milestone"
                EventKind.RECORD -> "record"
                EventKind.INJURY -> "injury"
                EventKind.RETIREMENT -> "retirement"
                EventKind.OTHER -> "other"
            }
        encoder.encodeString(str)
    }

    override fun deserialize(decoder: Decoder): EventKind {
        val str = decoder.decodeString()
        return when (str) {
            "debut" -> EventKind.DEBUT
            "milestone" -> EventKind.MILESTONE
            "record" -> EventKind.RECORD
            "injury" -> EventKind.INJURY
            "retirement" -> EventKind.RETIREMENT
            "other" -> EventKind.OTHER
            else -> throw IllegalArgumentException("Unknown EventKind: $str")
        }
    }
}

@Serializable(with = ReviewStatusSerializer::class)
enum class ReviewStatus {
    @SerialName("draft")
    DRAFT,

    @SerialName("checked")
    CHECKED,

    @SerialName("approved")
    APPROVED,
}

object ReviewStatusSerializer : KSerializer<ReviewStatus> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("ReviewStatus")

    override fun serialize(
        encoder: Encoder,
        value: ReviewStatus,
    ) {
        val str =
            when (value) {
                ReviewStatus.DRAFT -> "draft"
                ReviewStatus.CHECKED -> "checked"
                ReviewStatus.APPROVED -> "approved"
            }
        encoder.encodeString(str)
    }

    override fun deserialize(decoder: Decoder): ReviewStatus {
        val str = decoder.decodeString()
        return when (str) {
            "draft" -> ReviewStatus.DRAFT
            "checked" -> ReviewStatus.CHECKED
            "approved" -> ReviewStatus.APPROVED
            else -> throw IllegalArgumentException("Unknown ReviewStatus: $str")
        }
    }
}
