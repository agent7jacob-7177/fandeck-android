package com.code7.fandeck.work

import com.code7.fandeck.AppGraph
import com.code7.fandeck.IosApp
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.pins_action_open
import com.code7.fandeck.resources.pins_action_unpin
import com.code7.fandeck.ui.navigation.CardLink
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationAction
import platform.UserNotifications.UNNotificationActionOptionDestructive
import platform.UserNotifications.UNNotificationActionOptionForeground
import platform.UserNotifications.UNNotificationCategory
import platform.UserNotifications.UNNotificationCategoryOptionNone
import platform.UserNotifications.UNNotificationDefaultActionIdentifier
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptionSound
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject

/**
 * Pinned-card alerts on iOS: the category with its Open card / Unpin actions, and the delegate
 * that opens a tapped card (Android: the notification's intent to MainActivity) or unpins it
 * (Android: UnpinReceiver).
 */
internal object IosNotifications {
    const val CATEGORY_PIN = "pinned_cards"
    const val KEY_ATHLETE_ID = "athlete_id"
    const val KEY_SPORT = "sport"
    private const val ACTION_OPEN = "open_card"
    private const val ACTION_UNPIN = "unpin"

    private val delegate = Delegate()

    /** Sets the delegate (before launch ends, so a tap that launched the app is seen) and the actions. */
    fun install() {
        val center = UNUserNotificationCenter.currentNotificationCenter()
        center.delegate = delegate
        MainScope().launch {
            val open =
                UNNotificationAction.actionWithIdentifier(
                    ACTION_OPEN,
                    getString(Res.string.pins_action_open),
                    UNNotificationActionOptionForeground,
                )
            val unpin =
                UNNotificationAction.actionWithIdentifier(
                    ACTION_UNPIN,
                    getString(Res.string.pins_action_unpin),
                    UNNotificationActionOptionDestructive,
                )
            val category =
                UNNotificationCategory.categoryWithIdentifier(
                    CATEGORY_PIN,
                    actions = listOf(open, unpin),
                    intentIdentifiers = emptyList<String>(),
                    options = UNNotificationCategoryOptionNone,
                )
            center.setNotificationCategories(setOf(category))
        }
    }

    private fun respond(
        action: String,
        link: CardLink,
        done: () -> Unit,
    ) {
        when (action) {
            ACTION_UNPIN -> {
                IosApp.start()
                MainScope().launch {
                    try {
                        AppGraph.container.userRepository.unpin(link.athleteId)
                        // Takes back an alert iOS may hold for 08:00, before iOS suspends the app again.
                        iosNumbersCheck(AppGraph.container).deliver()
                    } finally {
                        done()
                    }
                }
                return
            }

            ACTION_OPEN, UNNotificationDefaultActionIdentifier -> {
                IosApp.pendingLink.value = link
            }
        }
        done()
    }

    private class Delegate :
        NSObject(),
        UNUserNotificationCenterDelegateProtocol {
        override fun userNotificationCenter(
            center: UNUserNotificationCenter,
            didReceiveNotificationResponse: UNNotificationResponse,
            withCompletionHandler: () -> Unit,
        ) {
            val info = didReceiveNotificationResponse.notification.request.content.userInfo
            // Only Wikidata item ids are opened and only known sports are kept, as on Android.
            val link = CardLink.parse(info[KEY_ATHLETE_ID] as? String, info[KEY_SPORT] as? String)
            if (link == null) {
                withCompletionHandler()
            } else {
                respond(didReceiveNotificationResponse.actionIdentifier, link, withCompletionHandler)
            }
        }

        /** An alert that arrives while the app is open is still shown, as on Android. */
        override fun userNotificationCenter(
            center: UNUserNotificationCenter,
            willPresentNotification: UNNotification,
            withCompletionHandler: (UNNotificationPresentationOptions) -> Unit,
        ) {
            withCompletionHandler(
                UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList or
                    UNNotificationPresentationOptionSound,
            )
        }
    }
}
