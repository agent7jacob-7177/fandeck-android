package com.code7.fandeck.work

import com.code7.fandeck.data.user.Pin

/**
 * The platform's side of the night. By day until [night] is set. With [holds] it keeps the notifications
 * itself, as iOS does; without, it only hears that the app has to run at 08:00, as on Android.
 */
internal class FakeMorning(
    private val holds: Boolean = false,
) : MorningAlerts {
    var night = false

    /** What it was last asked to tell at 08:00, by athlete. */
    val kept = mutableMapOf<String, List<StatsChange>>()

    override fun isNight(): Boolean = night

    override suspend fun held(): Set<String> = if (holds) kept.keys.toSet() else emptySet()

    override suspend fun hold(
        pin: Pin,
        changes: List<StatsChange>,
    ): Boolean {
        kept[pin.athleteId] = changes
        return holds
    }

    override suspend fun drop(ids: Set<String>) {
        ids.forEach(kept::remove)
    }

    /** 08:00: the system shows what it held, without the app. */
    fun morningComes(): Map<String, List<StatsChange>> {
        night = false
        return kept.toMap().also { kept.clear() }
    }
}
