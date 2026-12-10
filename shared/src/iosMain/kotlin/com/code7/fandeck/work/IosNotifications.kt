package com.code7.fandeck.work

import com.code7.fandeck.AppGraph
import com.code7.fandeck.IosApp
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.pins_action_open
import com.code7.fandeck.resources.pins_action_unpin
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
    private const val ACTION_OPEN = "open_card"
    private const val ACTION_UNPIN = "unpin"

    /** Only Wikidata item ids are opened, as on Android. */
    private val EntityId = Regex("Q[0-9]+")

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
        athleteId: String,
        done: () -> Unit,
    ) {
        when (action) {
            ACTION_UNPIN -> {
                IosApp.start()
                MainScope().launch {
                    try {
                        AppGraph.container.userRepository.unpin(athleteId)
                    } finally {
                        done()
                    }
                }
                return
            }

            ACTION_OPEN, UNNotificationDefaultActionIdentifier -> {
                IosApp.pendingCardId.value = athleteId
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
            val id = (info[KEY_ATHLETE_ID] as? String)?.takeIf(EntityId::matches)
            if (id == null) {
                withCompletionHandler()
            } else {
                respond(didReceiveNotificationResponse.actionIdentifier, id, withCompletionHandler)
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
