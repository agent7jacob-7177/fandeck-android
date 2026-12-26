package com.code7.fandeck.data.user

import com.code7.fandeck.data.currentTimeMillis
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Award
import com.code7.fandeck.data.model.CareerStats
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.data.model.AllCompetitions
import com.code7.fandeck.work.StatsChange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** What the daily stats check compares against. */
@Serializable
data class PinSnapshot(
    @SerialName("teams")
    val teams: List<TeamSpell> = emptyList(),
    @SerialName("awards")
    val awards: List<Award> = emptyList(),
    /** How the awards were read. Snapshots of 1.0.0 have none: they kept one year per award statement. */
    @SerialName("awards_version")
    val awardsVersion: Int = 1,
    @SerialName("career_stats")
    val careerStats: List<CareerStats> = emptyList(),
    /** Career totals from stats.json (task 2850). Null for old snapshots from Wikidata. */
    @SerialName("all_competitions")
    val allCompetitions: AllCompetitions? = null,
    /** Where the numbers come from: "stats" for stats.json, "wikidata" for Wikidata, null for old snapshots. */
    @SerialName("numbers_source")
    val numbersSource: String? = null,
) {
    val isEmpty: Boolean get() = teams.isEmpty() && awards.isEmpty() && careerStats.isEmpty() && allCompetitions == null

    companion object {
        const val AWARDS_VERSION = 3
    }
}

/**
 * Where a card lies on the table (task 555): its centre as a fraction of the table's width ([x])
 * and height ([y]), each 0..1, so it means the same spot after a rotation or on another screen.
 */
data class TableSpot(
    val x: Float,
    val y: Float,
)

data class Pin(
    val athleteId: String,
    val name: String,
    val sport: String,
    val addedAt: Long,
    val notify: Boolean,
    val snapshot: PinSnapshot?,
    val slot: Int?,
    val badge: String?,
    val spot: TableSpot? = null,
    /** Announced changes the user has not looked at yet, oldest first. */
    val recordedChanges: List<RecordedChange> = emptyList(),
)

// One entry point per pin column, plus taking a pin out whole and putting it back (Undo).
@Suppress("TooManyFunctions") // the rules for changes live in RecordedChange
class UserRepository(
    private val dao: UserDao,
    private val now: () -> Long = { currentTimeMillis() },
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val changesSerializer = ListSerializer(RecordedChange.serializer())

    val favorites: Flow<List<Favorite>> = dao.favorites()

    /** Every favourite is a pin; newest first. */
    val pins: Flow<List<Pin>> = favorites.map { rows -> rows.map { it.toPin() } }

    suspend fun toggleFavorite(athlete: Athlete): Boolean {
        if (dao.isFavorite(athlete.id)) {
            dao.remove(athlete.id)
            return false
        }
        dao.add(favorite(athlete, notify = false))
        return true
    }

    /**
     * Pins the athlete, or changes [notify] on an existing pin.
     * Turning [notify] on clears the saved snapshot, so the next stats check only saves a new one.
     * Returns false when [MAX_PINS] other athletes are already pinned.
     */
    suspend fun pin(
        athlete: Athlete,
        notify: Boolean,
    ): Boolean = dao.pin(favorite(athlete, notify), MAX_PINS)

    suspend fun unpin(id: String) = dao.remove(id)

    /**
     * Unpins [id] and returns its row whole (null when it was not pinned), for [restore]. The row
     * is the stored entity, so a column added later is carried along without a change here.
     */
    suspend fun takeOut(id: String): Favorite? = dao.takeOut(id)

    /** Puts a row from [takeOut] back. Returns false when [MAX_PINS] other cards are pinned now. */
    suspend fun restore(row: Favorite): Boolean = dao.restore(row, MAX_PINS)

    /** A null [slot] frees the position. Does nothing when [id] is not pinned. */
    suspend fun setSlot(
        id: String,
        slot: Int?,
    ) = dao.setSlot(id, slot)

    /** Keeps where pinned card [id] was dropped; null forgets it. Does nothing when [id] is not pinned. */
    suspend fun setSpot(
        id: String,
        spot: TableSpot?,
    ) = dao.setSpot(id, spot?.x?.coerceIn(0f, 1f), spot?.y?.coerceIn(0f, 1f))

    /** A null [text] clears the badge. Does nothing when [id] is not pinned. */
    suspend fun setBadge(
        id: String,
        text: String?,
    ) = dao.setBadge(id, text)

    suspend fun setSnapshot(
        id: String,
        snapshot: PinSnapshot,
    ) = dao.setSnapshot(id, json.encodeToString(PinSnapshot.serializer(), snapshot))

    /**
     * Update only the numbers (all_competitions) part of a snapshot, in one database transaction.
     * Used when stats.json stores numbers; the awards part stays from the old snapshot.
     */
    suspend fun updateSnapshotNumbers(
        id: String,
        allCompetitions: AllCompetitions,
    ) {
        val current = dao.find(id) ?: return
        val oldSnapshot = current.snapshot?.let(::decodeSnapshot) ?: PinSnapshot()
        val updated = oldSnapshot.copy(allCompetitions = allCompetitions)
        dao.setSnapshot(id, json.encodeToString(PinSnapshot.serializer(), updated))
    }

    /**
     * Update only the awards part of a snapshot, in one database transaction.
     * Used when the daily Wikidata check updates awards; the numbers part stays from the old snapshot.
     */
    suspend fun updateSnapshotAwards(
        id: String,
        awards: List<Award>,
        awardsVersion: Int,
    ) {
        val current = dao.find(id) ?: return
        val oldSnapshot = current.snapshot?.let(::decodeSnapshot) ?: PinSnapshot()
        val updated = oldSnapshot.copy(awards = awards, awardsVersion = awardsVersion)
        dao.setSnapshot(id, json.encodeToString(PinSnapshot.serializer(), updated))
    }

    /** The changes recorded for [id] and not cleared yet; empty when [id] is not pinned. */
    suspend fun recordedChanges(id: String): List<RecordedChange> = decodeChanges(dao.recordedChanges(id))

    /**
     * Adds [changes] (found now) to what is recorded for [id]; see [RecordedChange.merge].
     * Does nothing when [id] is not pinned.
     */
    suspend fun recordChanges(
        id: String,
        changes: List<StatsChange>,
    ) {
        val added = RecordedChange.of(changes, now())
        if (added.isEmpty()) return
        dao.mergeRecordedChanges(id) { stored ->
            encodeChanges(RecordedChange.merge(decodeChanges(stored), added))
        }
    }

    /** Forgets the changes recorded for [id]. */
    suspend fun clearRecordedChanges(id: String) = dao.setRecordedChanges(id, null)

    private fun encodeChanges(changes: List<RecordedChange>): String? =
        changes.takeIf { it.isNotEmpty() }?.let { json.encodeToString(changesSerializer, it) }

    // Unreadable changes count as none.
    private fun decodeChanges(raw: String?): List<RecordedChange> =
        try {
            raw?.let { json.decodeFromString(changesSerializer, it) }.orEmpty()
        } catch (_: SerializationException) {
            emptyList()
        }

    private fun favorite(
        athlete: Athlete,
        notify: Boolean,
    ) = Favorite(
        athleteId = athlete.id,
        name = athlete.name,
        sport = athlete.sport,
        addedAt = now(),
        notify = notify,
    )

    private fun Favorite.toPin() =
        Pin(
            athleteId = athleteId,
            name = name,
            sport = sport,
            addedAt = addedAt,
            notify = notify,
            snapshot = snapshot?.let(::decodeSnapshot),
            slot = slot,
            badge = badge,
            spot = if (spotX != null && spotY != null) TableSpot(spotX, spotY) else null,
            recordedChanges = decodeChanges(recordedChanges),
        )

    // An unreadable snapshot counts as none, so the next check saves a fresh one.
    private fun decodeSnapshot(raw: String): PinSnapshot? =
        try {
            json.decodeFromString(PinSnapshot.serializer(), raw)
        } catch (_: SerializationException) {
            null
        }

    companion object {
        const val MAX_PINS = 20
    }
}
