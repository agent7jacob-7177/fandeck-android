package com.code7.fandeck.work

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.data.stats.StatsFile
import com.code7.fandeck.data.user.NumbersSource
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.PinSnapshot
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.data.wikidata.AthleteMapper
import com.code7.fandeck.data.wikidata.WikidataApi
import com.code7.fandeck.domain.sportNumberText
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject
import kotlin.math.abs
import kotlin.math.roundToInt

/** Shows a pin's changes to the user (a notification) and names them for the card's badge. */
interface PinNotifier {
    fun post(
        pin: Pin,
        changes: List<StatsChange>,
    )

    /** Whether [post] names [change] for [pin]; only those are recorded with the pin. */
    fun announces(
        pin: Pin,
        change: StatsChange,
    ): Boolean = true

    /** The short text for the card: the last stat that went up ("+2 goals"), else what was added. */
    fun badge(changes: List<StatsChange>): String
}

/**
 * Display details for a profiled [StatsChange.CareerStatChanged]. [scope] is empty when [label] already starts
 * with it ("ODI average"); [inSentence] is the label after a number ("214 runs", "2 French Open titles").
 */
data class CareerStatPresentation(
    val scope: String,
    val label: String,
    val inSentence: String,
    val isCount: Boolean,
    val old: String,
    val new: String,
    val positiveDelta: String?,
    val signedDelta: String?,
)

/** Looks up `card_profiles` labels and count differences for [StatsChange.CareerStatChanged]. */
object CareerStatFormat {
    private const val HALF_UNITS = 2

    // The card names only the tournament, as a part of "Grand Slam titles".
    private val slamTitles =
        mapOf(
            "australian_open_titles" to "Australian Open titles",
            "french_open_titles" to "French Open titles",
            "wimbledon_titles" to "Wimbledon titles",
            "us_open_titles" to "US Open titles",
        )

    private val countKeys =
        setOf(
            "matches",
            "runs",
            "hundreds",
            "wickets",
            "five_wicket_hauls",
            "games",
            "australian_open_titles",
            "french_open_titles",
            "wimbledon_titles",
            "us_open_titles",
            "singles_titles",
            "home_runs",
            "rbi",
            "hits",
            "strikeouts",
            "passing_yards",
            "passing_touchdowns",
            "passing_interceptions",
            "rushing_yards",
            "rushing_touchdowns",
            "carries",
            "receiving_yards",
            "receiving_touchdowns",
            "receptions",
            "tackles",
            "sacks",
            "interceptions",
            "forced_fumbles",
        )

    /**
     * Returns presentation info for [change] using [sports]'s `card_profiles`, or null when no
     * profile for [sportId] (or any sport when [sportId] is null) names that key in [change.scope].
     */
    fun describe(
        sports: List<SportConfig>,
        sportId: String?,
        change: StatsChange.CareerStatChanged,
    ): CareerStatPresentation? {
        val profiled = label(sports, sportId, change.scope, change.key) ?: return null
        val label = slamTitles[change.key] ?: profiled
        val isCount = change.key in countKeys
        val (positive, signed) = if (isCount) countDeltas(change.old, change.new) else null to null
        return CareerStatPresentation(
            scope = if (label.startsWith("${change.scope} ")) "" else change.scope,
            label = label,
            inSentence = if (change.key in slamTitles) label else inSentence(label),
            isCount = isCount,
            old = sportNumberText(change.key, change.old),
            new = sportNumberText(change.key, change.new),
            positiveDelta = positive,
            signedDelta = signed,
        )
    }

    /** Lower case, but an abbreviation stays: "Home runs" is "home runs", "RBI" is "RBI". */
    private fun inSentence(label: String): String =
        label.split(" ").joinToString(" ") { word ->
            if (word.drop(1).any { it.isUpperCase() }) word else word.lowercase()
        }

    private fun label(
        sports: List<SportConfig>,
        sportId: String?,
        scope: String,
        key: String,
    ): String? {
        val candidates =
            if (sportId != null) sports.filter { it.id == sportId } else sports
        return candidates.firstNotNullOfOrNull { labelInSport(it, scope, key) }
    }

    private fun labelInSport(
        sport: SportConfig,
        scope: String,
        key: String,
    ): String? =
        sport.cardProfiles
            .asSequence()
            .flatMap { (it.hero + it.tiles).asSequence() }
            .filter { it.awards == null && (it.scopes == null || scope in it.scopes) }
            .firstNotNullOfOrNull { stat ->
                when {
                    stat.key == key -> stat.label
                    else -> stat.keys?.firstOrNull { it.key == key }?.label
                }
            }

    private fun countDeltas(
        old: String,
        new: String,
    ): Pair<String?, String?> {
        val oldNum = old.toDoubleOrNull()
        val newNum = new.toDoubleOrNull()
        val halfDelta =
            if (oldNum != null && newNum != null) {
                (newNum * HALF_UNITS).roundToInt() - (oldNum * HALF_UNITS).roundToInt()
            } else {
                0
            }
        return if (halfDelta == 0) {
            null to null
        } else {
            val absHalf = abs(halfDelta)
            val magnitude =
                if (absHalf % HALF_UNITS == 0) (absHalf / HALF_UNITS).toString() else "${absHalf / HALF_UNITS}.5"
            val signed = if (halfDelta > 0) "+$magnitude" else "-$magnitude"
            val positive = if (halfDelta > 0) magnitude else null
            positive to signed
        }
    }
}

/**
 * The daily check of pinned athletes with alerts on, run by WorkManager on Android and by a
 * background refresh task on iOS. The first check of a pin only saves its snapshot.
 *
 * For soccer pack players it writes the awards only: their numbers come from the packs and `stats.json`
 * ([NumbersCheck]). Until a `stats.json` that lists a player has been stored, and their snapshot holds
 * numbers from the packs, it compares that player's teams and numbers from Wikidata as before.
 *
 * @param sports suspends until the content index is loaded.
 * @param notifier the platform's notifier for the sports' stat labels.
 * @param packAthlete returns the installed pack athlete (used for `career_stats`, which Wikidata lacks).
 * @param followed the sports the user follows; pins of other sports are not checked.
 * @param statsFile the stored `stats.json`.
 * @param morning what keeps an alert until 08:00 when it is night.
 */
class PinnedStatsCheck(
    private val users: UserRepository,
    private val wikidata: WikidataApi,
    private val sports: suspend () -> List<SportConfig>,
    private val notifier: suspend (List<SportConfig>) -> PinNotifier,
    private val morning: MorningAlerts,
    private val packAthlete: (String) -> Athlete? = { null },
    private val followed: suspend () -> Set<String> = { Sports.ALL.toSet() },
    private val statsFile: () -> StatsFile? = { null },
) {
    private val alerts = PinAlerts(users, morning, followed) { notifier(sports()) }

    /** Runs the check; false when it has to be tried again (the request failed). */
    suspend fun run(): Boolean {
        val ids = watched().keys.toList()
        val current = if (ids.isEmpty()) emptyMap() else fetch(ids)
        if (current != null) apply(current)
        return current != null
    }

    private suspend fun apply(current: Map<String, PinSnapshot>) {
        alerts.deliver()
        // Read the pins again: one may have been removed or re-enabled while the request ran.
        val pins = watched()
        val notifier = notifier(sports())
        current.forEach { (id, snapshot) -> pins[id]?.let { check(it, snapshot, notifier) } }
        alerts.deliver()
    }

    // A pin of a sport that is switched off is not checked; it is again when the sport is on.
    private suspend fun watched(): Map<String, Pin> {
        val followed = followed()
        return users.pins
            .first()
            .filter { it.notify && it.sport in followed }
            .associateBy { it.athleteId }
    }

    /** Current snapshots by athlete id, or null when the check has to be tried again. */
    private suspend fun fetch(ids: List<String>): Map<String, PinSnapshot>? {
        // Without the sport list no stats would be mapped, and they would all look new next time.
        val sports = sports()
        val entities: Map<String, JsonObject>? =
            if (sports.isEmpty()) null else wikidata.entities(ids).getOrNull()
        val referenced = entities?.values?.flatMap(AthleteMapper::referencedIds)?.distinct()
        val labels = referenced?.let { wikidata.labels(it).getOrNull() }
        return labels?.let {
            entities.mapValues { (id, entity) ->
                val athlete = AthleteMapper.map(entity, labels, sports)
                PinSnapshot(
                    athlete.teams,
                    athlete.awards,
                    PinSnapshot.AWARDS_VERSION,
                    packAthlete(id)?.careerStats.orEmpty(),
                )
            }
        }
    }

    private suspend fun check(
        pin: Pin,
        current: PinSnapshot,
        notifier: PinNotifier,
    ) {
        // Which parts are written is decided on the snapshot as it is inside the write: the check of the
        // numbers may have written it since this one started.
        alerts.keeping {
            users.updateSnapshot(pin.athleteId, { notifier.news(pin, it.old, it.new, soccer = null) }) { old ->
                if (awardsOnly(pin, old)) awards(old, current) else whole(old, current)
            }
        }
    }

    // A snapshot with numbers from the packs never goes back to Wikidata's, whatever became of the file.
    private fun awardsOnly(
        pin: Pin,
        old: PinSnapshot?,
    ): Boolean =
        pin.sport == Sports.SOCCER &&
            (old?.numbersFrom == NumbersSource.PACK || listed(packAthlete(pin.athleteId)))

    private fun listed(athlete: Athlete?): Boolean =
        athlete?.sport == Sports.SOCCER && statsFile()?.players?.containsKey(athlete.id) == true

    // Null writes nothing. An answer without teams and awards is a broken item; keep what was known.
    private fun awards(
        old: PinSnapshot?,
        current: PinSnapshot,
    ): PinSnapshot? =
        if (old != null && current.teams.isEmpty() && current.awards.isEmpty()) {
            null
        } else {
            (old ?: PinSnapshot()).copy(awards = current.awards, awardsVersion = current.awardsVersion)
        }

    private fun whole(
        old: PinSnapshot?,
        current: PinSnapshot,
    ): PinSnapshot? =
        when {
            old == null -> {
                current
            }

            // A career that is suddenly empty is a broken item; keep what was known.
            current.isEmpty -> {
                null
            }

            // When Wikidata returns no teams/awards while the pack still supplies career_stats, keep the old
            // teams/awards. The version stays too: the next full answer is still compared by the rules of
            // the old one.
            current.teams.isEmpty() && current.awards.isEmpty() -> {
                current.copy(teams = old.teams, awards = old.awards, awardsVersion = old.awardsVersion)
            }

            else -> {
                current
            }
        }
}
