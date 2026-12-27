package com.code7.fandeck

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import com.code7.fandeck.ui.App
import com.code7.fandeck.ui.navigation.CardLink
import com.code7.fandeck.work.PinnedNotifier

class MainActivity : ComponentActivity() {
    /** The card (and sport) a tapped notification asks for, until the nav host has taken it. */
    private var link by mutableStateOf<CardLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A recreated activity has already shown its intent's card.
        if (savedInstanceState == null) link = linkedCard(intent)
        enableEdgeToEdge()
        setContent {
            // Test tags become resource ids, so the Maestro flows (.maestro/) find the same ids as on iOS.
            Box(Modifier.semantics { testTagsAsResourceId = true }, propagateMinConstraints = true) {
                App(link = link, onLinkHandled = { link = null })
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as? FanDeckApp)?.appOpened()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        linkedCard(intent)?.let { link = it }
    }
}

/**
 * The card [intent] asks to open, or null. Reopening the app from Recents replays the old
 * intent and asks for nothing. The activity is exported, so only a Wikidata item id is accepted,
 * and the sport only when it is a known one (an alert of 1.0 has none).
 */
internal fun linkedCard(intent: Intent?): CardLink? {
    if (intent == null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
    return CardLink.parse(
        intent.getStringExtra(PinnedNotifier.EXTRA_ATHLETE_ID),
        intent.getStringExtra(PinnedNotifier.EXTRA_SPORT),
    )
}
