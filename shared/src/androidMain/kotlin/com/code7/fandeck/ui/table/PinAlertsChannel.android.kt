package com.code7.fandeck.ui.table

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** The notification channel of pinned-card alerts ("Pinned cards"), created by the app's notifier. */
object PinAlertsChannel {
    const val ID = "pinned_cards"
}

@Composable
internal actual fun rememberPinAlerts(onPermissionResult: (granted: Boolean) -> Unit): PinAlerts {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onPermissionResult)
    return remember(context, launcher) {
        object : PinAlerts {
            override val revision = 0

            override fun needsPermission() = needsPermission(context)

            override fun requestPermission() = launcher.launch(Manifest.permission.POST_NOTIFICATIONS)

            override fun block(wanted: Boolean) = alertsBlock(context, wanted)

            override fun openSettings(block: AlertsBlock?) = openNotificationSettings(context, block)

            override fun refresh() = Unit
        }
    }
}

/**
 * What stops alerts for a pin, or null when nothing does. A missing permission only counts when
 * alerts were [wanted]; otherwise turning the switch on asks for it.
 */
internal fun alertsBlock(
    context: Context,
    wanted: Boolean,
): AlertsBlock? {
    val manager = NotificationManagerCompat.from(context)
    val channel = manager.getNotificationChannelCompat(PinAlertsChannel.ID)
    return when {
        needsPermission(context) -> AlertsBlock.PERMISSION.takeIf { wanted }
        !manager.areNotificationsEnabled() -> AlertsBlock.APP
        channel?.importance == NotificationManagerCompat.IMPORTANCE_NONE -> AlertsBlock.CHANNEL
        else -> null
    }
}

/** The system's notification settings for the app, or for the "Pinned cards" channel when that is what is off. */
private fun openNotificationSettings(
    context: Context,
    block: AlertsBlock?,
) {
    val intent =
        if (block == AlertsBlock.CHANNEL) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_CHANNEL_ID, PinAlertsChannel.ID)
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        }.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    // A device with no settings screen for this must not crash the app.
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Unit
    }
}

private fun needsPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
