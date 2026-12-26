package com.code7.fandeck.work

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.code7.fandeck.MainActivity
import com.code7.fandeck.R
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.ui.table.PinAlertsChannel
import java.util.Locale

/** Builds and posts the "Pinned cards" notification, one per athlete (screen 9). */
@Suppress("TooManyFunctions") // one small function per kind of change
class PinnedNotifier(
    private val context: Context,
    private val sports: List<SportConfig>,
) : PinNotifier {
    private val statLabels =
        sports.flatMap { it.teamStatKeys }.associate { it.key to it.label.lowercase(Locale.ROOT) }

    override fun post(
        pin: Pin,
        changes: List<StatsChange>,
    ) {
        val announced = announced(pin.sport, changes)
        if (announced.isEmpty()) return
        // Without the permission nothing is shown; the badge on the card still is.
        val denied =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
        if (denied) return
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat
                .Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.pins_channel_name))
                .build(),
        )
        val body = announced.joinToString("\n") { it.second }
        val title =
            if (announced.any { it.first is StatsChange.StatsChanged || it.first is StatsChange.CareerStatChanged }) {
                R.string.pins_title_numbers
            } else {
                R.string.pins_title_update
            }
        val notification =
            NotificationCompat
                .Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_pin)
                .setContentTitle(context.getString(title, pin.name))
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(openCard(pin))
                .setAutoCancel(true)
                .addAction(0, context.getString(R.string.pins_action_open), openCard(pin))
                .addAction(0, context.getString(R.string.pins_action_unpin), unpin(pin.athleteId))
                .build()
        manager.notify(pin.athleteId, NOTIFICATION_ID, notification)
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
            changes.any { it is StatsChange.TeamAdded } -> context.getString(R.string.pins_badge_team)
            changes.any { it is StatsChange.AwardAdded } -> context.getString(R.string.pins_badge_award)
            changes.any { it is StatsChange.ClubAdded } -> context.getString(R.string.pins_badge_team)
            changes.any { it is StatsChange.StatsRise } -> rise ?: context.getString(R.string.pins_badge_update)
            hasAnnounced -> context.getString(R.string.pins_badge_update)
            else -> ""
        }
    }

    private fun announced(
        sportId: String,
        changes: List<StatsChange>,
    ): List<Pair<StatsChange, String>> = changes.mapNotNull { change -> line(sportId, change)?.let { change to it } }

    private fun statRise(change: StatsChange): String? =
        when (change) {
            is StatsChange.StatsChanged -> {
                change.stats.lastOrNull { (it.delta ?: 0) > 0 }?.let {
                    context.getString(R.string.pins_badge_stat, it.delta, label(it.key))
                }
            }

            is StatsChange.CareerStatChanged -> {
                val info = CareerStatFormat.describe(sports, null, change)
                info?.positiveDelta?.let {
                    context.getString(R.string.pins_badge_career_stat, it, info.inSentence)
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
                context.getString(R.string.pins_line_team, change.teamName)
            }

            is StatsChange.StatsChanged -> {
                context.getString(
                    R.string.pins_line_stats,
                    change.teamName,
                    change.stats.joinToString(", ", transform = ::stat),
                )
            }

            is StatsChange.AwardAdded -> {
                val year = change.award.year?.year
                if (year == null) {
                    context.getString(R.string.pins_line_award, change.award.name)
                } else {
                    context.getString(R.string.pins_line_award_year, change.award.name, year.toString())
                }
            }

            is StatsChange.CareerStatChanged -> {
                careerStatLine(sportId, change)
            }

            is StatsChange.ClubAdded -> {
                context.getString(R.string.pins_line_team, change.teamName)
            }

            is StatsChange.StatsRise -> {
                context.getString(
                    R.string.pins_line_stats,
                    change.teamName,
                    context.getString(R.string.pins_stat_delta, change.new, label(change.key), "+${change.new - change.old}"),
                )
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
                    context.getString(R.string.pins_career_stat_delta, info.new, info.inSentence, info.signedDelta)
                } else {
                    context.getString(R.string.pins_career_stat, info.new, info.inSentence)
                }
            } else {
                context.getString(R.string.pins_career_stat_changed, info.label, info.old, info.new)
            }
        return if (info.scope.isNotBlank()) {
            context.getString(R.string.pins_line_stats, info.scope, statText)
        } else {
            statText
        }
    }

    private fun stat(stat: StatValue): String {
        val delta = stat.delta
        return if (delta == null || delta == 0) {
            context.getString(R.string.pins_stat, stat.value, label(stat.key))
        } else {
            context.getString(R.string.pins_stat_delta, stat.value, label(stat.key), delta)
        }
    }

    // Distinct actions keep one athlete's PendingIntent from replacing another's.
    private fun openCard(pin: Pin): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .setAction("$ACTION_OPEN_CARD.${pin.athleteId}")
                .putExtra(EXTRA_ATHLETE_ID, pin.athleteId)
                .putExtra(EXTRA_SPORT, pin.sport)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            FLAGS,
        )

    private fun unpin(athleteId: String): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, UnpinReceiver::class.java)
                .setAction("$ACTION_UNPIN.$athleteId")
                .putExtra(EXTRA_ATHLETE_ID, athleteId),
            FLAGS,
        )

    companion object {
        const val CHANNEL_ID = PinAlertsChannel.ID
        const val NOTIFICATION_ID = 1
        const val EXTRA_ATHLETE_ID = "com.code7.fandeck.extra.ATHLETE_ID"
        const val EXTRA_SPORT = "com.code7.fandeck.extra.SPORT"
        private const val ACTION_OPEN_CARD = "com.code7.fandeck.action.OPEN_CARD"
        private const val ACTION_UNPIN = "com.code7.fandeck.action.UNPIN"
        private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
