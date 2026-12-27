package com.code7.fandeck

import android.content.Context
import android.content.pm.PackageManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import coil3.ImageLoader
import com.code7.fandeck.data.content.AssetContentSource
import com.code7.fandeck.data.content.ContentSource
import com.code7.fandeck.data.image.PhotoImageLoader
import com.code7.fandeck.data.image.create
import com.code7.fandeck.data.net.onlineFlow
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.create
import com.code7.fandeck.domain.table.WindowDp
import com.code7.fandeck.work.ContentUpdateWorker
import com.code7.fandeck.work.PinnedStatsSchedule
import com.code7.fandeck.work.StatsCheckSchedule
import com.code7.fandeck.work.androidNumbersCheck
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.io.files.Path

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * The Android [AppContainer]: bundled content from the APK assets, downloads under
 * `files/content`, `fandeck.db`, the `settings` DataStore, and WorkManager for the pack updates and
 * pinned-card alerts. Construction does no IO and no network.
 */
fun androidAppContainer(context: Context): AppContainer = AppContainer(AndroidAppPlatform(context))

private class AndroidAppPlatform(
    private val context: Context,
) : AppPlatform {
    override val contentCacheDir = Path(context.filesDir.path, "content")

    override fun bundledContent(): ContentSource = AssetContentSource(context)

    override fun database(): FanDeckDatabase = FanDeckDatabase.create(context)

    override fun settingsDataStore(): DataStore<Preferences> = context.applicationContext.settingsDataStore

    override fun versionName(): String =
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (_: PackageManager.NameNotFoundException) {
            null
        } ?: "0"

    override fun imageLoader(userAgent: String): ImageLoader = PhotoImageLoader.create(context, userAgent)

    override fun online(): Flow<Boolean> = onlineFlow(context.applicationContext)

    override fun window(): WindowDp =
        context.resources.configuration.let {
            WindowDp(it.screenWidthDp, it.screenHeightDp, it.smallestScreenWidthDp, it.fontScale)
        }

    override fun startBackgroundWork(
        container: AppContainer,
        scope: CoroutineScope,
    ) {
        // Null where WorkManager is not initialised (JVM tests): nothing is scheduled there and the
        // database is left unopened.
        val workManager = PinnedStatsSchedule.workManagerOrNull(context) ?: return
        // Keeps the daily stats check scheduled exactly while a pin has alerts on.
        scope.launch { PinnedStatsSchedule.follow(container.userRepository.pins, workManager) }
        ContentUpdateWorker.schedule(workManager)
        // The near-real-time numbers: their own chain of jobs while a soccer pack player has alerts on.
        val check = androidNumbersCheck(context, container)
        scope.launch { StatsCheckSchedule.follow(check.wanted, workManager) }
        scope.launch { check.followPins() }
    }
}
