package com.code7.fandeck.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.code7.fandeck.FanDeckApp
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.PinSnapshot
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.data.wikidata.AthleteMapper
import com.code7.fandeck.data.wikidata.WikidataApi
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject

/** What the check needs from the app. [sports] suspends until the content index is loaded. */
class PinnedStatsDeps(
    val users: UserRepository,
    val wikidata: WikidataApi,
    val sports: suspend () -> List<SportConfig>,
) {
    companion object {
        fun from(context: Context): PinnedStatsDeps {
            val container = (context.applicationContext as FanDeckApp).container
            return PinnedStatsDeps(container.userRepository, container.wikidataApi) {
                container.ready.first { it }
                container.contentRepository.index.value
                    ?.sports
                    .orEmpty()
            }
        }
    }
}

/** The daily check of pinned athletes with alerts on. The first check of a pin only saves its snapshot. */
class PinnedStatsWorker(
    context: Context,
    params: WorkerParameters,
    private val deps: PinnedStatsDeps,
) : CoroutineWorker(context, params) {
    /** Used by WorkManager's default factory. */
    constructor(context: Context, params: WorkerParameters) :
        this(context, params, PinnedStatsDeps.from(context))

    override suspend fun doWork(): Result {
        val ids = watched().keys.toList()
        val current = if (ids.isEmpty()) emptyMap() else fetch(ids)
        if (current != null) apply(current)
        return if (current == null) Result.retry() else Result.success()
    }

    private suspend fun apply(current: Map<String, PinSnapshot>) {
        // Read the pins again: one may have been removed or re-enabled while the request ran.
        val pins = watched()
        val notifier = PinnedNotifier(applicationContext, deps.sports())
        current.forEach { (id, snapshot) -> pins[id]?.let { check(it, snapshot, notifier) } }
    }

    private suspend fun watched(): Map<String, Pin> =
        deps.users.pins
            .first()
            .filter { it.notify }
            .associateBy { it.athleteId }

    /** Current snapshots by athlete id, or null when the check has to be tried again. */
    private suspend fun fetch(ids: List<String>): Map<String, PinSnapshot>? {
        // Without the sport list no stats would be mapped, and they would all look new next time.
        val sports = deps.sports()
        val entities: Map<String, JsonObject>? =
            if (sports.isEmpty()) null else deps.wikidata.entities(ids).getOrNull()
        val referenced = entities?.values?.flatMap(AthleteMapper::referencedIds)?.distinct()
        val labels = referenced?.let { deps.wikidata.labels(it).getOrNull() }
        return labels?.let {
            entities.mapValues { (_, entity) ->
                val athlete = AthleteMapper.map(entity, labels, sports)
                PinSnapshot(athlete.teams, athlete.awards)
            }
        }
    }

    private suspend fun check(
        pin: Pin,
        current: PinSnapshot,
        notifier: PinnedNotifier,
    ) {
        val old = pin.snapshot
        // A career that is suddenly empty is a broken item; keep what was known.
        if (old == current || (old != null && current == PinSnapshot())) return
        if (old != null) {
            val changes = StatsDiff.diff(old, current)
            if (changes.isNotEmpty()) {
                notifier.post(pin, changes)
                deps.users.setBadge(pin.athleteId, notifier.badge(changes))
            }
        }
        deps.users.setSnapshot(pin.athleteId, current)
    }
}
