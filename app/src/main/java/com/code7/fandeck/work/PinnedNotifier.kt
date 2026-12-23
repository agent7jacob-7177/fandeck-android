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
class PinnedNotifier(
    private val context: Context,
    sports: List<SportConfig>,
) : PinNotifier {
    private val statLabels =
        sports.flatMap { it.teamStatKeys }.associate { it.key to it.label.lowercase(Locale.ROOT) }

    override fun post(
        pin: Pin,
        changes: List<StatsChange>,
    ) {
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
        val body = changes.joinToString("\n", transform = ::line)
        val title =
            if (changes.any { it is StatsChange.StatsChanged }) {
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
                .setContentIntent(openCard(pin.athleteId))
                .setAutoCancel(true)
                .addAction(0, context.getString(R.string.pins_action_open), openCard(pin.athleteId))
                .addAction(0, context.getString(R.string.pins_action_unpin), unpin(pin.athleteId))
                .build()
        manager.notify(pin.athleteId, NOTIFICATION_ID, notification)
    }

    override fun badge(changes: List<StatsChange>): String {
        val rise =
            changes
                .filterIsInstance<StatsChange.StatsChanged>()
                .flatMap { it.stats }
                .lastOrNull { (it.delta ?: 0) > 0 }
        return when {
            rise != null -> context.getString(R.string.pins_badge_stat, rise.delta, label(rise.key))
            changes.any { it is StatsChange.TeamAdded } -> context.getString(R.string.pins_badge_team)
            changes.any { it is StatsChange.AwardAdded } -> context.getString(R.string.pins_badge_award)
            else -> context.getString(R.string.pins_badge_update)
        }
    }

    private fun label(key: String) = statLabels[key] ?: key

    private fun line(change: StatsChange): String =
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
                "${change.key.replace('_', ' ')}: ${change.old} → ${change.new}"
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
    private fun openCard(athleteId: String): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .setAction("$ACTION_OPEN_CARD.$athleteId")
                .putExtra(EXTRA_ATHLETE_ID, athleteId)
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
        private const val ACTION_OPEN_CARD = "com.code7.fandeck.action.OPEN_CARD"
        private const val ACTION_UNPIN = "com.code7.fandeck.action.UNPIN"
        private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
