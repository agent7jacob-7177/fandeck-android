package com.code7.fandeck

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import coil3.ImageLoader
import com.code7.fandeck.data.athlete.AthleteRepository
import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.content.ContentSource
import com.code7.fandeck.data.content.ContentUpdater
import com.code7.fandeck.data.currentTimeMillis
import com.code7.fandeck.data.feed.BlueskyFeed
import com.code7.fandeck.data.feed.YouTubeFeed
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.settings.SettingsRepository
import com.code7.fandeck.data.stats.StatsUpdater
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.data.wikidata.CommonsApi
import com.code7.fandeck.data.wikidata.WikidataApi
import com.code7.fandeck.data.wikidata.WikimediaClient
import com.code7.fandeck.data.wikidata.WikipediaApi
import com.code7.fandeck.data.wikidata.fanDeckUserAgent
import com.code7.fandeck.domain.table.WindowDp
import com.code7.fandeck.work.MorningAlerts
import com.code7.fandeck.work.NumbersCheck
import com.code7.fandeck.work.PinNotifier
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.io.files.Path
import kotlinx.serialization.json.Json
import com.code7.fandeck.data.net.httpEngine as defaultHttpEngine

/** What each platform gives the [AppContainer]: storage, platform services and background scheduling. */
interface AppPlatform {
    /** Where downloaded content is kept (`<files>/content` on Android). */
    val contentCacheDir: Path

    /** The content bundled with the app (APK assets on Android, the app bundle on iOS). */
    fun bundledContent(): ContentSource

    fun database(): FanDeckDatabase

    /** The `settings` preferences DataStore. */
    fun settingsDataStore(): DataStore<Preferences>

    /** The app's version name, for the User-Agent. */
    fun versionName(): String

    /** Coil's loader for athlete photos, sending [userAgent]. */
    fun imageLoader(userAgent: String): ImageLoader

    /** Whether the device has a working network: the current answer first, then every change. */
    fun online(): Flow<Boolean>

    /** The window in dp at startup, for the first deal's guess at how many cards fit. */
    fun window(): WindowDp

    /** The HTTP engine for the Wikimedia, YouTube and Bluesky clients. */
    fun httpEngine(): HttpClientEngine = defaultHttpEngine()

    /** Schedules the platform's background work (pack downloads, pinned-card alerts) from [AppContainer.start]. */
    fun startBackgroundWork(
        container: AppContainer,
        scope: CoroutineScope,
    ) = Unit
}

/**
 * Hand-wired dependencies, created once by the platform shell (Android: `androidAppContainer` in
 * `:app`; iOS: `iosAppContainer`). Construction does no IO and no network.
 */
class AppContainer(
    private val platform: AppPlatform,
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
            platform.bundledContent(),
            platform.contentCacheDir,
            json,
            Dispatchers.IO,
        )
    }

    val database: FanDeckDatabase by lazy { platform.database() }

    val userRepository: UserRepository by lazy { UserRepository(database.userDao()) }

    val interestRepository: InterestRepository by lazy {
        InterestRepository(database.interestDao(), io = Dispatchers.IO)
    }

    val settingsRepository: SettingsRepository by lazy { SettingsRepository(platform.settingsDataStore()) }

    val versionName: String by lazy { platform.versionName() }

    val wikimediaClient: WikimediaClient by lazy {
        WikimediaClient(platform.httpEngine(), versionName, Dispatchers.IO)
    }

    /** Coil's loader for athlete photos: the FanDeck User-Agent and a disk cache. */
    val imageLoader: ImageLoader by lazy { platform.imageLoader(fanDeckUserAgent(versionName)) }

    /** Whether the device has a working network, for the table's offline note. */
    val online: Flow<Boolean> by lazy { platform.online() }

    /** Downloads newer packs (featured and extra) and the index from GitHub Pages. */
    val contentUpdater: ContentUpdater by lazy {
        ContentUpdater(wikimediaClient, contentRepository, json, followedSports = { contentRepository.followed.value })
    }

    /** Fetches `stats.json`, the near-real-time numbers of soccer pack players (docs/STATS_JSON.md). */
    val statsUpdater: StatsUpdater by lazy { StatsUpdater(wikimediaClient, contentRepository) }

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
            ::currentTimeMillis,
            Dispatchers.IO,
        )
    }

    /** The near-real-time check of soccer pack players, with the platform's notifier and 08:00 alerts. */
    fun numbersCheck(
        morning: MorningAlerts,
        now: () -> Long = { currentTimeMillis() },
        notifier: suspend (List<SportConfig>) -> PinNotifier,
    ): NumbersCheck =
        NumbersCheck(
            userRepository,
            statsUpdater,
            contentRepository,
            settingsRepository,
            ready,
            notifier,
            morning,
            now,
        )

    /** The window in dp right now (the table's first deal is sized from it). */
    fun window(): WindowDp = platform.window()

    /** Loads the bundled content, then marks the container ready (also when nothing could be loaded). */
    suspend fun start() {
        // Before anything writes settings: an empty store is a first start (the sports picker).
        settingsRepository.startSports()
        contentRepository.followed.value = settingsRepository.followedSports.first()
        scope.launch { settingsRepository.followedSports.collect { contentRepository.followed.value = it } }
        platform.startBackgroundWork(this, scope)
        contentRepository.load()
        _ready.value = true
    }
}

/** The running app's [AppContainer], set once at startup by the platform shell (ViewModel factories read it). */
object AppGraph {
    lateinit var container: AppContainer
}
