package com.code7.fandeck.work

import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.pins_badge_award
import com.code7.fandeck.resources.pins_badge_career_stat
import com.code7.fandeck.resources.pins_badge_stat
import com.code7.fandeck.resources.pins_badge_team
import com.code7.fandeck.resources.pins_badge_update
import com.code7.fandeck.resources.pins_career_stat
import com.code7.fandeck.resources.pins_career_stat_changed
import com.code7.fandeck.resources.pins_career_stat_delta
import com.code7.fandeck.resources.pins_line_award
import com.code7.fandeck.resources.pins_line_award_year
import com.code7.fandeck.resources.pins_line_stats
import com.code7.fandeck.resources.pins_line_team
import com.code7.fandeck.resources.pins_stat
import com.code7.fandeck.resources.pins_stat_delta
import com.code7.fandeck.resources.pins_title_numbers
import com.code7.fandeck.resources.pins_title_update
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter

/**
 * The "Pinned cards" alert on iOS, one per athlete (a new one replaces the last), with the same
 * texts as Android's notifier. A tap opens the card; the Unpin action unpins it ([IosNotifications]).
 */
internal class IosPinNotifier private constructor(
    private val sports: List<SportConfig>,
    private val texts: Map<StringResource, String>,
) : PinNotifier {
    private val statLabels =
        sports.flatMap { it.teamStatKeys }.associate { it.key to it.label.lowercase() }

    override fun post(
        pin: Pin,
        changes: List<StatsChange>,
    ) {
        val announced = changes.mapNotNull { change -> line(pin.sport, change)?.let { change to it } }
        if (announced.isEmpty()) return
        val title =
            if (announced.any { it.first is StatsChange.StatsChanged || it.first is StatsChange.CareerStatChanged }) {
                Res.string.pins_title_numbers
            } else {
                Res.string.pins_title_update
            }
        val content =
            UNMutableNotificationContent().apply {
                setTitle(text(title, pin.name))
                setBody(announced.joinToString("\n") { it.second })
                setSound(UNNotificationSound.defaultSound)
                setCategoryIdentifier(IosNotifications.CATEGORY_PIN)
                setThreadIdentifier(IosNotifications.CATEGORY_PIN)
                setUserInfo(
                    mapOf<Any?, Any>(
                        IosNotifications.KEY_ATHLETE_ID to pin.athleteId,
                        IosNotifications.KEY_SPORT to pin.sport,
                    ),
                )
            }
        val request = UNNotificationRequest.requestWithIdentifier(pin.athleteId, content, trigger = null)
        // Without permission iOS drops the request; the badge on the card is still set.
        UNUserNotificationCenter.currentNotificationCenter().addNotificationRequest(
            request,
            withCompletionHandler = null,
        )
    }

    override fun announces(
        pin: Pin,
        change: StatsChange,
    ): Boolean = line(pin.sport, change) != null

    override fun badge(changes: List<StatsChange>): String {
        val rise = changes.mapNotNull(::statRise).lastOrNull()
        val hasAnnounced =
            changes.any {
                it !is StatsChange.CareerStatChanged || CareerStatFormat.describe(sports, null, it) != null
            }
        return when {
            rise != null -> rise
            changes.any { it is StatsChange.TeamAdded } -> text(Res.string.pins_badge_team)
            changes.any { it is StatsChange.AwardAdded } -> text(Res.string.pins_badge_award)
            changes.any { it is StatsChange.ClubAdded } -> text(Res.string.pins_badge_team)
            changes.any { it is StatsChange.StatsRise } -> rise ?: text(Res.string.pins_badge_update)
            hasAnnounced -> text(Res.string.pins_badge_update)
            else -> ""
        }
    }

    private fun statRise(change: StatsChange): String? =
        when (change) {
            is StatsChange.StatsChanged -> {
                change.stats.lastOrNull { (it.delta ?: 0) > 0 }?.let {
                    text(Res.string.pins_badge_stat, it.delta, label(it.key))
                }
            }

            is StatsChange.CareerStatChanged -> {
                val info = CareerStatFormat.describe(sports, null, change)
                info?.positiveDelta?.let {
                    text(Res.string.pins_badge_career_stat, it, info.inSentence)
                }
            }

            else -> {
                null
            }
        }

    private fun label(key: String) = statLabels[key] ?: key

    private fun line(
        sportId: String,
        change: StatsChange,
    ): String? =
        when (change) {
            is StatsChange.TeamAdded -> {
                text(Res.string.pins_line_team, change.teamName)
            }

            is StatsChange.StatsChanged -> {
                text(Res.string.pins_line_stats, change.teamName, change.stats.joinToString(", ", transform = ::stat))
            }

            is StatsChange.AwardAdded -> {
                val year = change.award.year?.year
                if (year == null) {
                    text(Res.string.pins_line_award, change.award.name)
                } else {
                    text(Res.string.pins_line_award_year, change.award.name, year.toString())
                }
            }

            is StatsChange.CareerStatChanged -> {
                careerStatLine(sportId, change)
            }

            is StatsChange.ClubAdded -> {
                text(Res.string.pins_line_team, change.teamName)
            }

            is StatsChange.StatsRise -> {
                text(Res.string.pins_line_stats, change.teamName, text(Res.string.pins_stat_delta, change.new, label(change.key), "+${change.new - change.old}"))
            }
        }

    private fun careerStatLine(
        sportId: String,
        change: StatsChange.CareerStatChanged,
    ): String? {
        val info = CareerStatFormat.describe(sports, sportId, change) ?: return null
        val statText =
            if (info.isCount) {
                if (info.signedDelta != null) {
                    text(Res.string.pins_career_stat_delta, info.new, info.inSentence, info.signedDelta)
                } else {
                    text(Res.string.pins_career_stat, info.new, info.inSentence)
                }
            } else {
                text(Res.string.pins_career_stat_changed, info.label, info.old, info.new)
            }
        return if (info.scope.isNotBlank()) text(Res.string.pins_line_stats, info.scope, statText) else statText
    }

    private fun stat(stat: StatValue): String {
        val delta = stat.delta
        return if (delta == null || delta == 0) {
            text(Res.string.pins_stat, stat.value, label(stat.key))
        } else {
            // Android's %+d.
            text(Res.string.pins_stat_delta, stat.value, label(stat.key), if (delta > 0) "+$delta" else "$delta")
        }
    }

    /** [res]'s text with `%N$s` / `%N$d` replaced by [args], as Compose resources format it. */
    private fun text(
        res: StringResource,
        vararg args: Any?,
    ): String = checkNotNull(texts[res]).replace(Placeholder) { args[it.groupValues[1].toInt() - 1].toString() }

    companion object {
        private val Placeholder = Regex("""%(\d+)\$[ds]""")

        private val Templates =
            listOf(
                Res.string.pins_title_numbers,
                Res.string.pins_title_update,
                Res.string.pins_line_stats,
                Res.string.pins_stat,
                Res.string.pins_stat_delta,
                Res.string.pins_line_team,
                Res.string.pins_line_award,
                Res.string.pins_line_award_year,
                Res.string.pins_badge_stat,
                Res.string.pins_badge_team,
                Res.string.pins_badge_award,
                Res.string.pins_badge_update,
                Res.string.pins_career_stat_changed,
                Res.string.pins_career_stat,
                Res.string.pins_career_stat_delta,
                Res.string.pins_badge_career_stat,
            )

        /** Loads the texts (Compose resources read them asynchronously), then builds the notifier. */
        suspend fun create(sports: List<SportConfig>): IosPinNotifier =
            IosPinNotifier(sports, Templates.associateWith { getString(it) })
    }
}
