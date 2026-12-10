package com.code7.fandeck.data.user

import com.code7.fandeck.data.currentTimeMillis
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.domain.InterestScore
import com.code7.fandeck.domain.score
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.math.pow

/**
 * On-device interest model.
 *
 * Records interaction signals, applies a 30-day half-life decay, and exposes
 * the current weights as a Flow. The [score] function is pure and does not
 * touch the database.
 */
class InterestRepository(
    private val dao: InterestDao,
    private val now: () -> Long = { currentTimeMillis() },
    private val io: CoroutineDispatcher,
) {
    companion object {
        /** Half-life in milliseconds (30 days). */
        const val HALF_LIFE_MS = 30L * 24 * 60 * 60 * 1000

        /** Signal weights. */
        private val SIGNAL_WEIGHTS =
            mapOf<Signal, Double>(
                Signal.OPEN to 1.0,
                Signal.PIN to 3.0,
                Signal.DWELL to 0.5,
            )
    }

    /** Exposed weights as a Flow, with decay applied. */
    val weights: Flow<List<Interest>> =
        dao.all().map { raw ->
            raw.map { it.decayed(now() - it.updatedAt) }
        }

    /**
     * Record an interaction signal for an athlete.
     *
     * Adds weight to the athlete's sport, teams (senior spells), countries and positions.
     * The weight is accumulated atomically via [InterestDao.accumulate].
     */
    suspend fun record(
        athlete: Athlete,
        signal: Signal,
    ) {
        val weight = SIGNAL_WEIGHTS[signal] ?: return
        val timestamp = now()

        withContext(io) {
            // Sport
            dao.accumulate(athlete.sport, InterestKind.SPORT, weight, timestamp)

            // Senior teams (club and national)
            for (team in athlete.teams) {
                if (team.kind == TeamKind.CLUB || team.kind == TeamKind.NATIONAL) {
                    dao.accumulate(team.teamName, InterestKind.TEAM, weight, timestamp)
                }
            }

            // Countries
            for (country in athlete.countries) {
                dao.accumulate(country, InterestKind.COUNTRY, weight, timestamp)
            }

            // Positions
            for (position in athlete.positions) {
                dao.accumulate(position, InterestKind.POSITION, weight, timestamp)
            }
        }
    }

    /**
     * Reset all interests.
     */
    suspend fun reset() {
        withContext(io) {
            dao.clear()
        }
    }

    /**
     * Score an athlete against the latest weights from the database.
     */
    suspend fun score(athlete: Athlete): List<InterestScore> {
        val raw = dao.all().first()
        val currentWeights = raw.map { it.decayed(now() - it.updatedAt) }
        return score(athlete, currentWeights)
    }

    /**
     * Pure scoring function that takes explicit weights.
     */
    fun score(
        athlete: Athlete,
        weights: List<Interest>,
    ): List<InterestScore> =
        com.code7.fandeck.domain
            .score(athlete, weights)
            .sortedWith(
                compareByDescending<InterestScore> { it.weight }.thenBy { it.key },
            )
}

/** Interaction signal types. */
enum class Signal {
    /** User opened the athlete card. */
    OPEN,

    /** User pinned the athlete. */
    PIN,

    /** User dwelled on the athlete card for more than 5 seconds. */
    DWELL,
}

/**
 * Apply decay to this interest based on elapsed time since [updatedAt].
 * Weights halve every [InterestRepository.HALF_LIFE_MS] milliseconds.
 */
private fun Interest.decayed(elapsedMs: Long): Interest {
    if (elapsedMs <= 0) return this
    val halfLives = elapsedMs.toDouble() / InterestRepository.HALF_LIFE_MS
    val decayedWeight = this.weight * (0.5.pow(halfLives))
    return copy(weight = decayedWeight)
}
