package com.code7.fandeck.work

import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.content.packAthlete
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.settings.SettingsRepository
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.data.stats.StatsUpdater
import com.code7.fandeck.data.user.NumbersSource
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.PinNews
import com.code7.fandeck.data.user.PinSnapshot
import com.code7.fandeck.data.user.UserRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** What [new] means for [pin] after [old]: what its alert and card name; null when nothing is new. */
internal fun PinNotifier.news(
    pin: Pin,
    old: PinSnapshot?,
    new: PinSnapshot,
    soccer: SportConfig?,
): PinNews? {
    val changes = old?.let { StatsDiff.diff(it, new, soccer) }.orEmpty()
    return if (changes.isEmpty()) null else PinNews(changes.filter { announces(pin, it) }, badge(changes))
}

/**
 * The near-real-time check of soccer pack players (docs/STATS_JSON.md), the same on Android and iOS:
 * fetch `stats.json`, compare the merged pack numbers of every pin with alerts on with its snapshot, tell
 * what is new. The daily [PinnedStatsCheck] keeps doing their awards.
 *
 * It writes only the numbers of a snapshot. Nothing here runs on a schedule of its own.
 *
 * @param ready true once the content is loaded; every function waits for it.
 * @param notifier the platform's notifier for the sports' stat labels.
 * @param now the wall clock in milliseconds.
 */
@Suppress("LongParameterList") // one collaborator each, wired once in AppContainer
class NumbersCheck(
    private val users: UserRepository,
    private val updater: StatsUpdater,
    private val content: ContentRepository,
    private val settings: SettingsRepository,
    private val ready: StateFlow<Boolean>,
    private val notifier: suspend (List<SportConfig>) -> PinNotifier,
    private val morning: MorningAlerts,
    private val now: () -> Long,
) {
    private companion object {
        /** The app's opening and a background job do not ask for the file twice. */
        val asking = Mutex()
    }

    private val followed: suspend () -> Set<String> = { settings.followedSports.first() }

    private val alerts = PinAlerts(users, morning, followed, ::notifier)

    private suspend fun notifier(): PinNotifier {
        ready.first { it }
        return notifier(
            content.index.value
                ?.sports
                .orEmpty(),
        )
    }

    /** Whether a followed soccer pack player is pinned with alerts on: only then background checks run. */
    val wanted: Flow<Boolean> =
        flow {
            ready.first { it }
            emitAll(
                // The content's own choice of sports, which packAthlete() goes by.
                combine(
                    users.pins,
                    content.followed,
                    content.packs,
                    content.extraPacks,
                    content.sportPacks,
                ) { pins, followed, _, _, _ ->
                    pins.any { watches(it, followed ?: Sports.ALL.toSet()) }
                }.distinctUntilChanged(),
            )
        }

    private fun watches(
        pin: Pin,
        followed: Set<String>,
    ): Boolean =
        pin.notify &&
            pin.sport == Sports.SOCCER &&
            Sports.SOCCER in followed &&
            content.packAthlete(pin.athleteId)?.sport == Sports.SOCCER

    /** Only tells what waits, without reading any numbers. */
    suspend fun deliver() {
        ready.first { it }
        alerts.deliver()
    }

    /** The time until the file may be asked for again, kept between the shortest and longest interval. */
    suspend fun untilDue(): Duration =
        (settings.statsDueAt.first() - now())
            .milliseconds
            .coerceIn(StatsUpdater.MIN_INTERVAL, StatsUpdater.MAX_INTERVAL)

    /** Asks for the file and compares; returns the time until the next check, also after a failure. */
    suspend fun run(): Duration = asking.withLock { ask() }

    private suspend fun ask(): Duration {
        ready.first { it }
        val next = updater.fetch().nextCheck
        settings.setStatsDueAt(now() + next.inWholeMilliseconds)
        apply()
        return next
    }

    /**
     * On opening the app, with or without pins: compares with the file at hand, then asks for a newer
     * one once [online] and only when the last answer's `max-age` is over.
     */
    suspend fun onOpen(online: Flow<Boolean>) {
        apply()
        online.first { it }
        asking.withLock {
            val wait = settings.statsDueAt.first() - now()
            // Further ahead than any answer allows: the clock was set back.
            if (wait <= 0 || wait > StatsUpdater.MAX_INTERVAL.inWholeMilliseconds) ask()
        }
    }

    /**
     * Compares the stored file, merged into the packs, with every watched pin, without asking for a new
     * one, and tells what waits. A pin's first reading only saves it.
     */
    suspend fun apply() {
        ready.first { it }
        // First, so an alert the system has shown is not named again by the next one.
        alerts.deliver()
        val file = content.stats.value ?: return
        val followed = followed()
        val watched = users.pins.first().filter { watches(it, followed) }
        if (watched.isEmpty()) return
        val notifier = notifier()
        val soccer = content.sport(Sports.SOCCER)
        watched.forEach { pin ->
            val athlete = content.packAthlete(pin.athleteId) ?: return@forEach
            val numbers = NumbersAlert.reading(athlete, file) ?: return@forEach
            alerts.keeping {
                users.updateSnapshotNumbers(pin.athleteId, numbers) { notifier.news(pin, it.old, it.new, soccer) }
            }
        }
        alerts.deliver()
    }

    /**
     * While the app's process lives: takes a new pin's numbers as they stand, so the next file can already
     * alert, and tells or drops what waits when a pin changes. Never returns.
     */
    suspend fun followPins() {
        ready.first { it }
        users.pins
            .map { pins ->
                pins.map {
                    listOf(it.athleteId, it.notify, it.snapshot?.numbersFrom == NumbersSource.PACK, it.pending != null)
                }
            }.distinctUntilChanged()
            .collect { apply() }
    }
}
