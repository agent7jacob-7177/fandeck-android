package com.code7.fandeck

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.code7.fandeck.work.PinnedStatsSchedule
import com.code7.fandeck.work.androidNumbersCheck
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FanDeckApp :
    Application(),
    SingletonImageLoader.Factory {
    val container: AppContainer by lazy { androidAppContainer(this).also { AppGraph.container = it } }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        appScope.launch { container.start() }
    }

    /** The app came to the foreground: the stats check asks for the file if it is due. */
    fun appOpened() {
        // Null where WorkManager is not initialised (JVM tests): no request goes out from there.
        if (PinnedStatsSchedule.workManagerOrNull(this) == null) return
        appScope.launch { androidNumbersCheck(this@FanDeckApp, container).onOpen(container.online) }
    }

    /** Every `AsyncImage` loads through the container's loader, which sends the FanDeck User-Agent. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = container.imageLoader
}
