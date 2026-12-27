package com.code7.fandeck.ui

import android.content.Context
import android.os.Bundle
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.data.settings.SettingsRepository
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.JavaRandom
import com.code7.fandeck.domain.table.Dealer
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.ui.card.CardOverlayUiState
import com.code7.fandeck.ui.card.CardOverlayViewModel
import com.code7.fandeck.ui.feedback.CardFeedback
import com.code7.fandeck.ui.feedback.FeedbackEvent
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.navigation.FanDeckNavHost
import com.code7.fandeck.ui.navigation.NavFactories
import com.code7.fandeck.ui.search.SearchViewModel
import com.code7.fandeck.ui.settings.SportsViewModel
import com.code7.fandeck.ui.table.TableSamples
import com.code7.fandeck.ui.table.TableUiState
import com.code7.fandeck.ui.table.TableViewModel
import com.code7.fandeck.ui.theme.FanDeckTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import java.io.File
import java.time.Duration
import java.util.concurrent.Executor

/** One screen of a foldable: its size in dp, its smallest width and its density. */
data class Screen(
    val width: Int,
    val height: Int,
    val density: String,
) {
    val smallest = minOf(width, height)
    val size = DpSize(width.dp, height.dp)
    val qualifiers =
        "sw${smallest}dp-w${width}dp-h${height}dp-${if (width > height) "land" else "port"}-$density"

    override fun toString() = "${width}x$height"
}

/** How the window changes size. */
enum class Resize {
    /**
     * A real fold: size, smallest width and density change together and, as the manifest declares no
     * `android:configChanges`, the activity is recreated from its saved state and its ViewModels.
     */
    FOLD,

    /** The window alone changes under a running composition (split screen on iOS). */
    LIVE,
}

/** An activity that shows [content] again each time it is created. */
class ResizeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { checkNotNull(content).invoke() }
    }

    companion object {
        var content: (@androidx.compose.runtime.Composable () -> Unit)? = null
    }
}

class RecordingCardFeedback : CardFeedback {
    val events = mutableListOf<FeedbackEvent>()

    override fun play(event: FeedbackEvent) {
        events += event
    }

    fun count(event: FeedbackEvent) = events.count { it == event }
}

/**
 * The real nav host and ViewModels over the fixture pack, in a [ResizeActivity]. The ViewModels live in
 * the activity's store, so a recreation keeps them only as the app would; the test holds no UI state.
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalCoilApi::class)
class ResizeHarness(
    private val rule: ComposeTestRule,
    private val mode: Resize,
    start: Screen,
    other: Screen,
) {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    val repositories = RepositoryHarness(UnconfinedTestDispatcher())

    // Room on the calling thread, not its own threads: a write is done, and shown by the flows, once the
    // main looper is idle. On its own threads [settle] could not wait for it, and a dropped card's spot could
    // still be the one saved as the drag began (task 2932).
    private val db =
        Room
            .inMemoryDatabaseBuilder(context, FanDeckDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryCoroutineContext(Executor(Runnable::run).asCoroutineDispatcher())
            .build()
    val user = UserRepository(db.userDao())
    val interests = InterestRepository(db.interestDao(), io = Dispatchers.Unconfined)
    private val scope = CoroutineScope(Dispatchers.Unconfined + Job())
    private val settings =
        SettingsRepository(
            PreferenceDataStoreFactory.create(scope = scope) {
                File(context.cacheDir, "resize-${System.nanoTime()}.preferences_pb")
            },
        )
    val feedback = RecordingCardFeedback()
    lateinit var table: TableViewModel
    lateinit var overlay: CardOverlayViewModel
    lateinit var search: SearchViewModel

    var screen = start
        private set
    private var window by mutableStateOf(start.size)
    private lateinit var activity: ActivityController<ResizeActivity>

    init {
        // For a live resize the display holds both windows, and keeps the first one's smallest width.
        val display =
            if (mode == Resize.FOLD) {
                start.qualifiers
            } else {
                val width = maxOf(start.width, other.width)
                val height = maxOf(start.height, other.height, width + 1)
                "sw${start.smallest}dp-w${width}dp-h${height}dp-port-${start.density}"
            }
        RuntimeEnvironment.setQualifiers(display)
        runBlocking {
            settings.finishSportsStep()
            repositories.content.load()
        }
    }

    private val factories =
        NavFactories(
            table =
                viewModelFactory {
                    initializer {
                        TableViewModel(
                            repositories.content,
                            user,
                            interests,
                            Dealer(JavaRandom(1)),
                            MutableStateFlow(true),
                            random = JavaRandom(2),
                        ).also { table = it }
                    }
                },
            overlay =
                viewModelFactory {
                    initializer {
                        CardOverlayViewModel(
                            loadAthlete = { repositories.repository.athlete(it).getOrNull() },
                            sport = repositories.content::sport,
                            user = user,
                            interests = interests,
                        ).also { overlay = it }
                    }
                },
            search =
                viewModelFactory {
                    initializer {
                        SearchViewModel(repositories.repository, MutableStateFlow(true), repositories.content)
                            .also { search = it }
                    }
                },
            versionName = { "1.0" },
            sports = viewModelFactory { initializer { SportsViewModel(settings, {}, {}) } },
        )

    fun show() {
        val image = TableSamples.photo().asImage()
        ResizeActivity.content = {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalCardFeedback provides feedback,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = true) {
                    Box(Modifier.requiredSize(window).testTag(WINDOW)) { FanDeckNavHost(factories = factories) }
                }
            }
        }
        activity = Robolectric.buildActivity(ResizeActivity::class.java).setup()
        waitFor { cards().isNotEmpty() }
    }

    /** Changes the window to [to] and checks that the layout really has that size now. */
    fun resize(to: Screen) {
        val before = windowSize()
        rule.runOnUiThread {
            window = to.size
            Snapshot.sendApplyNotifications()
        }
        if (mode == Resize.FOLD) recreate(to)
        screen = to
        // With the clock held, a frame or two so the new size is composed and laid out.
        if (!rule.mainClock.autoAdvance) repeat(2) { rule.mainClock.advanceTimeByFrame() }
        rule.waitForIdle()
        assertWindow(to)
        check(windowSize() != before) { "the window did not change: $before" }
    }

    private fun recreate(to: Screen) {
        val old = activity.get()
        val oldDensity = old.resources.configuration.densityDpi
        val oldSmallest = old.resources.configuration.smallestScreenWidthDp
        RuntimeEnvironment.setQualifiers(to.qualifiers)
        activity.configurationChange().visible()
        shadowOf(Looper.getMainLooper()).idle()
        val new = activity.get()
        assertNotSame(old, new)
        val configuration = new.resources.configuration
        assertEquals(to.width, configuration.screenWidthDp)
        assertEquals(to.height, configuration.screenHeightDp)
        assertEquals(to.smallest, configuration.smallestScreenWidthDp)
        check(configuration.densityDpi != oldDensity && configuration.smallestScreenWidthDp != oldSmallest)
    }

    private fun windowSize(): DpSize {
        val bounds = windowBounds()
        return DpSize(bounds.right - bounds.left, bounds.bottom - bounds.top)
    }

    fun windowBounds() = rule.onNodeWithTag(WINDOW).getUnclippedBoundsInRoot()

    fun assertWindow(screen: Screen) {
        val size = windowSize()
        // Whole pixels: a dp size can be off by less than one.
        check((size.width - screen.width.dp).value in -1f..1f && (size.height - screen.height.dp).value in -1f..1f) {
            "window is $size, not $screen"
        }
    }

    /** Idles compose and the main looper (search debounces on it) until [condition] holds. */
    fun waitFor(condition: () -> Boolean) {
        repeat(ATTEMPTS) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(STEP))
            rule.waitForIdle()
            if (condition()) return
            Thread.sleep(STEP / 2)
        }
        check(condition()) { "condition not reached" }
    }

    /** Lets everything the app still has queued run, such as a deal that should not come. */
    fun settle() {
        repeat(SETTLE_STEPS) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(STEP * SETTLE_STEPS))
            rule.waitForIdle()
        }
    }

    /** Runs the held clock and the main looper a frame at a time until [condition] holds. */
    fun frameUntil(condition: () -> Boolean) {
        repeat(ATTEMPTS) {
            if (condition()) return
            shadowOf(Looper.getMainLooper()).idle()
            rule.mainClock.advanceTimeByFrame()
            Thread.sleep(1)
        }
        check(condition()) { "condition not reached" }
    }

    fun deal() = table.state.value as TableUiState.Dealt

    fun cards() = (table.state.value as? TableUiState.Dealt)?.cards.orEmpty()

    /** The deal's number and its cards. */
    fun dealt() = deal().let { deal -> deal.number to deal.cards.map { it.athlete.key } }

    fun openCard() = overlay.state.value as? CardOverlayUiState.Open

    fun close() {
        activity.pause().stop().destroy()
        ResizeActivity.content = null
        scope.cancel()
        db.close()
        repositories.close()
    }

    companion object {
        const val WINDOW = "resize-window"
        private const val ATTEMPTS = 500
        private const val SETTLE_STEPS = 10
        private const val STEP = 20L
    }
}
