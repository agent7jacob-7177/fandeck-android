package com.code7.fandeck.ui.table

import androidx.compose.runtime.Composable

/** Why alerts can't reach the user. */
internal enum class AlertsBlock {
    /** Notifications are off for the whole app. */
    APP,

    /** The "Pinned cards" channel is off. */
    CHANNEL,

    /** Alerts were on, and the notification permission was taken back since (API 33+). */
    PERMISSION,
}

/** The platform side of the pin control's alerts: the notification permission and settings. */
internal interface PinAlerts {
    /** Changes when an asynchronous read of the notification settings completes (iOS); 0 on Android. */
    val revision: Int

    /** Whether going to alerts has to ask for the notification permission first. */
    fun needsPermission(): Boolean

    /** Asks for the permission; the answer goes to the callback given to [rememberPinAlerts]. */
    fun requestPermission()

    /**
     * What stops alerts for a pin, or null when nothing does. A missing permission only counts when
     * alerts were [wanted]; otherwise going to alerts asks for it.
     */
    fun block(wanted: Boolean): AlertsBlock?

    /** The system's notification settings for the app, or for the alerts' channel when that is what is off. */
    fun openSettings(block: AlertsBlock?)

    /** Reads the notification settings again (the screen was resumed). */
    fun refresh()
}

/** The platform's [PinAlerts]; [onPermissionResult] gets the answer to [PinAlerts.requestPermission]. */
@Composable
internal expect fun rememberPinAlerts(onPermissionResult: (granted: Boolean) -> Unit): PinAlerts
