package com.code7.fandeck

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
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

    /** Every `AsyncImage` loads through the container's loader, which sends the FanDeck User-Agent. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = container.imageLoader
}
