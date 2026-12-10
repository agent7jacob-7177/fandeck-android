package com.code7.fandeck

import androidx.compose.runtime.getValue
import androidx.compose.ui.window.ComposeUIViewController
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.code7.fandeck.data.content.BundleContentSource
import com.code7.fandeck.data.content.ContentSource
import com.code7.fandeck.data.image.PhotoImageLoader
import com.code7.fandeck.data.net.onlineFlow
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.createFanDeckDatabase
import com.code7.fandeck.domain.table.WindowDp
import com.code7.fandeck.ui.App
import com.code7.fandeck.uikit.MainViewController
import com.code7.fandeck.work.IosBackgroundRefresh
import com.code7.fandeck.work.IosNotifications
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.io.files.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathDirectory
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIScreen
import kotlin.math.min
import kotlin.math.roundToInt

/** The iOS app's root view controller: the shared [App] (the Xcode project hosts it). */
fun MainViewController(): MainViewController {
    IosApp.start()
    return ComposeUIViewController {
        val linkedCardId by IosApp.pendingCardId.collectAsStateWithLifecycle()
        App(linkedCardId = linkedCardId, onLinkHandled = { IosApp.pendingCardId.value = null })
    }
}

/** App-wide iOS state: the [AppContainer], the card a tapped alert asks for, background tasks. */
object IosApp {
    /** The card a tapped pinned-card alert asks for, until the table has lifted it. */
    val pendingCardId = MutableStateFlow<String?>(null)

    private var started = false

    /**
     * Creates the [AppContainer] once (also from a background launch), sets Coil's image loader and
     * the notification delegate, and loads the bundled content. Call from the app delegate's
     * `didFinishLaunching`, so a tapped alert that launched the app is seen.
     */
    fun start() {
        if (started) return
        started = true
        val container = iosAppContainer()
        AppGraph.container = container
        SingletonImageLoader.setSafe { container.imageLoader }
        IosNotifications.install()
        MainScope().launch { container.start() }
    }

    /** Registers the background refresh task; call before the app finishes launching. */
    fun registerBackgroundTasks() = IosBackgroundRefresh.register()
}

/**
 * The iOS [AppContainer]: the bundled content from the app bundle, downloads, the database and
 * the settings under Application Support with Android's names (content/, fandeck.db,
 * settings.preferences_pb), the photo cache under Caches, and BGTaskScheduler for the daily work.
 */
fun iosAppContainer(): AppContainer = AppContainer(IosAppPlatform(directory(NSApplicationSupportDirectory)))

private class IosAppPlatform(
    private val dir: String,
) : AppPlatform {
    override val contentCacheDir = Path(dir, "content")

    override fun bundledContent(): ContentSource = BundleContentSource()

    override fun database(): FanDeckDatabase = createFanDeckDatabase("$dir/${FanDeckDatabase.NAME}")

    override fun settingsDataStore(): DataStore<Preferences> =
        PreferenceDataStoreFactory.createWithPath(produceFile = { "$dir/settings.preferences_pb".toPath() })

    override fun versionName(): String =
        NSBundle.mainBundle.infoDictionary?.get("CFBundleShortVersionString") as? String ?: "0"

    override fun imageLoader(userAgent: String): ImageLoader =
        PhotoImageLoader.build(PlatformContext.INSTANCE, userAgent, directory(NSCachesDirectory).toPath())

    override fun online(): Flow<Boolean> = onlineFlow()

    @OptIn(ExperimentalForeignApi::class)
    override fun window(): WindowDp =
        UIScreen.mainScreen.bounds.useContents {
            // Points are iOS's dp. Dynamic Type does not scale the table's cards, so the font scale is 1.
            val width = size.width.roundToInt()
            val height = size.height.roundToInt()
            WindowDp(width, height, min(width, height), 1f)
        }

    override fun startBackgroundWork(
        container: AppContainer,
        scope: CoroutineScope,
    ) = IosBackgroundRefresh.scheduleIfNeeded()
}

@OptIn(ExperimentalForeignApi::class)
private fun directory(kind: NSSearchPathDirectory): String {
    val url =
        NSFileManager.defaultManager.URLForDirectory(
            directory = kind,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = true,
            error = null,
        )
    return requireNotNull(url?.path) { "No directory $kind" }
}
