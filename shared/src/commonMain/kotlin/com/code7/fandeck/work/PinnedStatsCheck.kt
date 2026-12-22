package com.code7.fandeck.work

import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.PinSnapshot
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.data.wikidata.AthleteMapper
import com.code7.fandeck.data.wikidata.WikidataApi
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject

/** Shows a pin's changes to the user (a notification) and names them for the card's badge. */
interface PinNotifier {
    fun post(
        pin: Pin,
        changes: List<StatsChange>,
    )

    /** The short text for the card: the last stat that went up ("+2 goals"), else what was added. */
    fun badge(changes: List<StatsChange>): String
}

/**
 * The daily check of pinned athletes with alerts on, run by WorkManager on Android and by a
 * background refresh task on iOS. The first check of a pin only saves its snapshot.
 *
 * @param sports suspends until the content index is loaded.
 * @param notifier the platform's notifier for the sports' stat labels.
 */
class PinnedStatsCheck(
    private val users: UserRepository,
    private val wikidata: WikidataApi,
    private val sports: suspend () -> List<SportConfig>,
    private val notifier: suspend (List<SportConfig>) -> PinNotifier,
) {
    /** Runs the check; false when it has to be tried again (the request failed). */
    suspend fun run(): Boolean {
        val ids = watched().keys.toList()
        val current = if (ids.isEmpty()) emptyMap() else fetch(ids)
        if (current != null) apply(current)
        return current != null
    }

    private suspend fun apply(current: Map<String, PinSnapshot>) {
        // Read the pins again: one may have been removed or re-enabled while the request ran.
        val pins = watched()
        val notifier = notifier(sports())
        current.forEach { (id, snapshot) -> pins[id]?.let { check(it, snapshot, notifier) } }
    }

    private suspend fun watched(): Map<String, Pin> =
        users.pins
            .first()
            .filter { it.notify }
            .associateBy { it.athleteId }

    /** Current snapshots by athlete id, or null when the check has to be tried again. */
    private suspend fun fetch(ids: List<String>): Map<String, PinSnapshot>? {
        // Without the sport list no stats would be mapped, and they would all look new next time.
        val sports = sports()
        val entities: Map<String, JsonObject>? =
            if (sports.isEmpty()) null else wikidata.entities(ids).getOrNull()
        val referenced = entities?.values?.flatMap(AthleteMapper::referencedIds)?.distinct()
        val labels = referenced?.let { wikidata.labels(it).getOrNull() }
        return labels?.let {
            entities.mapValues { (_, entity) ->
                val athlete = AthleteMapper.map(entity, labels, sports)
                PinSnapshot(athlete.teams, athlete.awards, PinSnapshot.AWARDS_VERSION)
            }
        }
    }

    private suspend fun check(
        pin: Pin,
        current: PinSnapshot,
        notifier: PinNotifier,
    ) {
        val old = pin.snapshot
        // A career that is suddenly empty is a broken item; keep what was known.
        if (old == current || (old != null && current.isEmpty)) return
        if (old != null) {
            val changes = StatsDiff.diff(old, current)
            if (changes.isNotEmpty()) {
                notifier.post(pin, changes)
                users.setBadge(pin.athleteId, notifier.badge(changes))
            }
        }
        users.setSnapshot(pin.athleteId, current)
    }
}
