package com.code7.fandeck.data.user

import com.code7.fandeck.data.currentTimeMillis
import com.code7.fandeck.data.model.AllCompetitions
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Award
import com.code7.fandeck.data.model.CareerStats
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.work.StatsChange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Where the numbers of a [PinSnapshot] (teams, `all_competitions`, career stats) were read from. */
@Serializable
enum class NumbersSource {
    @SerialName("wikidata")
    WIKIDATA,

    /** The pack athlete with `stats.json` merged in (docs/STATS_JSON.md section 2). */
    @SerialName("pack")
    PACK,
}

/** The numbers of a snapshot, written by one job without touching the awards. */
data class SnapshotNumbers(
    val teams: List<TeamSpell>,
    val allCompetitions: AllCompetitions?,
    val careerStats: List<CareerStats>,
    val from: NumbersSource,
)

/** The awards of a snapshot, written by one job without touching the numbers. */
data class SnapshotAwards(
    val awards: List<Award>,
    val version: Int = PinSnapshot.AWARDS_VERSION,
)

/** A pin's snapshot before and after a write of one of its parts; [old] is null on the first. */
data class SnapshotUpdate(
    val old: PinSnapshot?,
    val new: PinSnapshot,
)

/** What a check found for a pin beside its new snapshot: what the alert and the card name, and the badge. */
data class PinNews(
    val changes: List<StatsChange>,
    val badge: String,
)

/**
 * An alert the user has not had yet (`pending_alert`). It is written with the snapshot that made it, so a
 * killed process loses none; changes found before it is told are added to it.
 */
@Serializable
data class PendingAlert(
    @SerialName("changes")
    val changes: List<StatsChange>,
    /** The system itself holds a notification with exactly these changes for 08:00 (iOS). */
    @SerialName("held")
    val held: Boolean = false,
)

/** What the stats checks compare against. */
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
    @SerialName("all_competitions")
    val allCompetitions: AllCompetitions? = null,
    /** Snapshots stored before this field are all from Wikidata. */
    @SerialName("numbers_from")
    val numbersFrom: NumbersSource = NumbersSource.WIKIDATA,
) {
    val isEmpty: Boolean
        get() = teams.isEmpty() && awards.isEmpty() && careerStats.isEmpty() && allCompetitions == null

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
    /** What the user still has to be told. */
    val pending: PendingAlert? = null,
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
    suspend fun restore(row: Favorite): Boolean {
        // Whatever the system held for this pin was dropped with it.
        val pending = decodePending(row.pendingAlert)?.copy(held = false)
        return dao.restore(row.copy(pendingAlert = pending?.let(::encodePending)), MAX_PINS)
    }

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
     * Replaces only the numbers of [id]'s snapshot, reading and writing in one transaction, so a write of
     * the awards at the same time is not lost. Null, changing nothing, when [id] is not pinned. What [news]
     * makes of the write is kept in the same transaction (see [updateSnapshot]).
     */
    suspend fun updateSnapshotNumbers(
        id: String,
        numbers: SnapshotNumbers,
        news: (SnapshotUpdate) -> PinNews? = { null },
    ): SnapshotUpdate? =
        updateSnapshot(id, news) {
            (it ?: PinSnapshot()).copy(
                teams = numbers.teams,
                allCompetitions = numbers.allCompetitions,
                careerStats = numbers.careerStats,
                numbersFrom = numbers.from,
            )
        }

    /** As [updateSnapshotNumbers], for the awards only. */
    suspend fun updateSnapshotAwards(
        id: String,
        awards: SnapshotAwards,
        news: (SnapshotUpdate) -> PinNews? = { null },
    ): SnapshotUpdate? =
        updateSnapshot(id, news) {
            (it ?: PinSnapshot()).copy(awards = awards.awards, awardsVersion = awards.version)
        }

    /**
     * Replaces [id]'s snapshot by what [change] makes of the stored one (null on the first), in one
     * transaction; a null or unchanged result writes nothing. When the pin's alerts are on, what [news]
     * makes of the write goes into the same transaction: the alert to tell, the card's marks and its badge.
     * Null when nothing was written. [change] and [news] run inside the transaction and must not suspend.
     *
     * A part of a snapshot that does not exist yet starts empty, with awards of no version: the first
     * awards and the first numbers from the packs are then nothing new.
     */
    suspend fun updateSnapshot(
        id: String,
        news: (SnapshotUpdate) -> PinNews? = { null },
        change: (PinSnapshot?) -> PinSnapshot?,
    ): SnapshotUpdate? {
        var update: SnapshotUpdate? = null
        dao.edit(id) { row ->
            val old = row.snapshot?.let(::decodeSnapshot)
            val new = change(old)
            if (new == null || new == old) {
                row
            } else {
                val written = SnapshotUpdate(old, new)
                update = written
                val kept = row.copy(snapshot = json.encodeToString(PinSnapshot.serializer(), new))
                news(written)?.takeIf { row.notify }?.let { kept.with(it) } ?: kept
            }
        }
        return update
    }

    private fun Favorite.with(news: PinNews): Favorite {
        val marks = RecordedChange.merge(decodeChanges(recordedChanges), RecordedChange.of(news.changes, now()))
        val before = decodePending(pendingAlert)
        val changes = StatsChange.merge(before?.changes.orEmpty(), news.changes)
        val pending =
            when {
                news.changes.isEmpty() -> before
                changes.isEmpty() -> null
                else -> PendingAlert(changes)
            }
        return copy(
            recordedChanges = encodeChanges(marks),
            pendingAlert = pending?.let(::encodePending),
            badge = news.badge.ifEmpty { badge },
        )
    }

    /** The system holds [told] for 08:00; nothing happens when more has been added to it since. */
    suspend fun holdAlert(
        id: String,
        told: PendingAlert,
    ) = dao.edit(id) { row ->
        val pending = decodePending(row.pendingAlert)
        if (pending?.changes == told.changes) row.copy(pendingAlert = encodePending(told.copy(held = true))) else row
    }

    /** The user has had [told]; nothing happens when more has been added to it since. */
    suspend fun alertTold(
        id: String,
        told: PendingAlert,
    ) = dao.edit(id) { row ->
        if (decodePending(row.pendingAlert)?.changes == told.changes) row.copy(pendingAlert = null) else row
    }

    private fun encodePending(pending: PendingAlert): String = json.encodeToString(PendingAlert.serializer(), pending)

    // Unreadable changes count as none.
    private fun decodePending(raw: String?): PendingAlert? =
        try {
            raw?.let { json.decodeFromString(PendingAlert.serializer(), it) }
        } catch (_: SerializationException) {
            null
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
            pending = decodePending(pendingAlert),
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
