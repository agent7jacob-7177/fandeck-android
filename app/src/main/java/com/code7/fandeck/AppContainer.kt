package com.code7.fandeck

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import coil3.ImageLoader
import com.code7.fandeck.data.athlete.AthleteRepository
import com.code7.fandeck.data.content.AssetContentSource
import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.content.ContentUpdater
import com.code7.fandeck.data.feed.BlueskyFeed
import com.code7.fandeck.data.feed.YouTubeFeed
import com.code7.fandeck.data.image.PhotoImageLoader
import com.code7.fandeck.data.net.onlineFlow
import com.code7.fandeck.data.settings.SettingsRepository
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.data.wikidata.CommonsApi
import com.code7.fandeck.data.wikidata.WikidataApi
import com.code7.fandeck.data.wikidata.WikimediaClient
import com.code7.fandeck.data.wikidata.WikipediaApi
import com.code7.fandeck.data.wikidata.fanDeckUserAgent
import com.code7.fandeck.work.ContentUpdateWorker
import com.code7.fandeck.work.PinnedStatsSchedule
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Hand-wired dependencies, created once by [FanDeckApp]. Construction does no IO and no network. */
class AppContainer(
    private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _ready = MutableStateFlow(false)

    /** True once the bundled index and packs are loaded. */
    val ready: StateFlow<Boolean> = _ready

    val json: Json by lazy {
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
    }

    val contentRepository: ContentRepository by lazy {
        ContentRepository(
            AssetContentSource(context),
            File(context.filesDir, "content"),
            json,
            Dispatchers.IO,
        )
    }

    val database: FanDeckDatabase by lazy { FanDeckDatabase.create(context) }

    val userRepository: UserRepository by lazy { UserRepository(database.userDao()) }

    val interestRepository: InterestRepository by lazy {
        InterestRepository(database.interestDao(), io = Dispatchers.IO)
    }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(context.applicationContext.settingsDataStore)
    }

    private val versionName: String by lazy {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
            null
        } ?: "0"
    }

    val wikimediaClient: WikimediaClient by lazy {
        WikimediaClient(OkHttp.create(), versionName, Dispatchers.IO)
    }

    /** Coil's loader for athlete photos: the FanDeck User-Agent and a disk cache. */
    val imageLoader: ImageLoader by lazy { PhotoImageLoader.create(context, fanDeckUserAgent(versionName)) }

    /** Whether the device has a working network, for the table's offline note. */
    val online: Flow<Boolean> by lazy { onlineFlow(context.applicationContext) }

    /** Downloads newer packs (featured and extra) and the index from GitHub Pages. */
    val contentUpdater: ContentUpdater by lazy { ContentUpdater(wikimediaClient, contentRepository, json) }

    val wikidataApi: WikidataApi by lazy { WikidataApi(wikimediaClient, json) }

    val wikipediaApi: WikipediaApi by lazy { WikipediaApi(wikimediaClient, json) }

    val commonsApi: CommonsApi by lazy { CommonsApi(wikimediaClient, json) }

    val youTubeFeed: YouTubeFeed by lazy { YouTubeFeed(wikimediaClient) }

    val blueskyFeed: BlueskyFeed by lazy { BlueskyFeed(wikimediaClient, json) }

    val athleteRepository: AthleteRepository by lazy {
        AthleteRepository(
            contentRepository,
            wikidataApi,
            wikipediaApi,
            commonsApi,
            database.athleteCacheDao(),
            json,
            System::currentTimeMillis,
            Dispatchers.IO,
        )
    }

    /** Loads the bundled content, then marks the container ready (also when nothing could be loaded). */
    suspend fun start() {
        schedulePinnedStats()
        // Null where WorkManager is not initialised (JVM tests): no download is scheduled there.
        PinnedStatsSchedule.workManagerOrNull(context)?.let(ContentUpdateWorker::schedule)
        contentRepository.load()
        _ready.value = true
    }

    /** Keeps the daily stats check scheduled exactly while a pin has alerts on. */
    private fun schedulePinnedStats() {
        // Null where WorkManager is not initialised (JVM tests); the database is then left unopened.
        val workManager = PinnedStatsSchedule.workManagerOrNull(context) ?: return
        scope.launch { PinnedStatsSchedule.follow(userRepository.pins, workManager) }
    }
}
