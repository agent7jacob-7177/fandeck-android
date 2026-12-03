package com.code7.fandeck.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.code7.fandeck.FanDeckApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** The notification's Unpin action. */
class UnpinReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val id = intent.getStringExtra(PinnedNotifier.EXTRA_ATHLETE_ID) ?: return
        NotificationManagerCompat.from(context).cancel(id, PinnedNotifier.NOTIFICATION_ID)
        val users = (context.applicationContext as FanDeckApp).container.userRepository
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                users.unpin(id)
            } finally {
                pending?.finish()
            }
        }
    }
}
