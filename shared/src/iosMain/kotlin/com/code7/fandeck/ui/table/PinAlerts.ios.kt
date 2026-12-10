package com.code7.fandeck.ui.table

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenNotificationSettingsURLString
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatus
import platform.UserNotifications.UNAuthorizationStatusDenied
import platform.UserNotifications.UNAuthorizationStatusNotDetermined
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * Pinned-card alerts on iOS: the permission is asked for the first time alerts are turned on; once
 * it is refused, the switch is blocked and the sheet offers the app's notification settings.
 */
@Composable
internal actual fun rememberPinAlerts(onPermissionResult: (granted: Boolean) -> Unit): PinAlerts {
    val onResult by rememberUpdatedState(onPermissionResult)
    return remember { IosPinAlerts { granted -> onResult(granted) } }
}

private class IosPinAlerts(
    private val onPermissionResult: (Boolean) -> Unit,
) : PinAlerts {
    private var status: UNAuthorizationStatus by mutableStateOf(UNAuthorizationStatusNotDetermined)
    private var reads by mutableIntStateOf(0)

    override val revision: Int get() = reads

    override fun needsPermission() = status == UNAuthorizationStatusNotDetermined

    override fun requestPermission() {
        val options = UNAuthorizationOptionAlert or UNAuthorizationOptionBadge or UNAuthorizationOptionSound
        UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(options) { granted, _ ->
            dispatch_async(dispatch_get_main_queue()) {
                onPermissionResult(granted)
                refresh()
            }
        }
    }

    override fun block(wanted: Boolean): AlertsBlock? =
        when (status) {
            UNAuthorizationStatusDenied -> AlertsBlock.APP
            else -> null
        }

    override fun openSettings(block: AlertsBlock?) {
        val url = NSURL.URLWithString(UIApplicationOpenNotificationSettingsURLString) ?: return
        UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>(), completionHandler = null)
    }

    override fun refresh() {
        UNUserNotificationCenter.currentNotificationCenter().getNotificationSettingsWithCompletionHandler { settings ->
            val read = settings?.authorizationStatus ?: return@getNotificationSettingsWithCompletionHandler
            dispatch_async(dispatch_get_main_queue()) {
                status = read
                reads++
            }
        }
    }
}
