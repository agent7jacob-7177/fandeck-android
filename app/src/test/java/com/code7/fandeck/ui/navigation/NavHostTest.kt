package com.code7.fandeck.ui.navigation

import android.Manifest
import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.model.Signature
import com.code7.fandeck.data.model.SignatureStyle
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.JavaRandom
import com.code7.fandeck.domain.table.Dealer
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.ui.RepositoryHarness
import com.code7.fandeck.ui.card.CardOverlayUiState
import com.code7.fandeck.ui.card.CardOverlayViewModel
import com.code7.fandeck.ui.feedback.CardFeedback
import com.code7.fandeck.ui.feedback.FeedbackEvent
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.search.SearchViewModel
import com.code7.fandeck.ui.table.TableUiState
import com.code7.fandeck.ui.table.TableViewModel
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.code7.fandeck.work.StatsChange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** The real nav host over the fixture pack and recorded responses. Nothing uses the network. */
private class RecordingFeedback : CardFeedback {
    val events = mutableListOf<FeedbackEvent>()
    val signatures = mutableListOf<String>()

    override fun play(event: FeedbackEvent) {
        events += event
    }

    override fun hasSignature(id: String) = true

    override fun signatureAudible() = true

    override fun playSignature(id: String) {
        signatures += id
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class NavHostTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val harness = RepositoryHarness(UnconfinedTestDispatcher())
    private val db =
        Room.inMemoryDatabaseBuilder(context, FanDeckDatabase::class.java).allowMainThreadQueries().build()
    private val user = UserRepository(db.userDao())
    private val interests = InterestRepository(db.interestDao(), io = Dispatchers.IO)
    private val ready = MutableStateFlow(true)
    private var linked by mutableStateOf<CardLink?>(null)
    private lateinit var table: TableViewModel

    /** Given to every athlete the overlay loads; no pack has one yet. */
    private var signature: Signature? = null
    private lateinit var overlay: CardOverlayViewModel
    private lateinit var search: SearchViewModel
    private var back: OnBackPressedDispatcher? = null
    private val feedback = RecordingFeedback()

    @Before
    fun setUp() {
        runBlocking { harness.content.load() }
    }

    @After
    fun tearDown() {
        db.close()
        harness.close()
    }

    private fun show(link: CardLink? = null) {
        linked = link
        val factories =
            NavFactories(
                table =
                    viewModelFactory {
                        initializer {
                            TableViewModel(
                                harness.content,
                                user,
                                interests,
                                Dealer(JavaRandom(1)),
                                ready,
                                random = JavaRandom(2),
                            ).also { table = it }
                        }
                    },
                overlay =
                    viewModelFactory {
                        initializer {
                            CardOverlayViewModel(
                                loadAthlete = ::load,
                                sport = harness.content::sport,
                                user = user,
                                interests = interests,
                            ).also { overlay = it }
                        }
                    },
                search =
                    viewModelFactory {
                        initializer { SearchViewModel(harness.repository, ready, harness.content).also { search = it } }
                    },
                versionName = { "9.9.9" },
            )
        rule.setContent {
            back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            CompositionLocalProvider(LocalInspectionMode provides true, LocalCardFeedback provides feedback) {
                FanDeckTheme(darkTheme = true) {
                    FanDeckNavHost(link = linked, onLinkHandled = { linked = null }, factories = factories)
                }
            }
        }
    }

    private suspend fun load(id: String) =
        harness.repository
            .athlete(id)
            .getOrNull()
            ?.copy(signature = signature)

    /** Idles compose and the main looper (search debounces on it) until [condition] holds. */
    private fun waitFor(condition: () -> Boolean) {
        repeat(500) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
            rule.waitForIdle()
            if (condition()) return
            Thread.sleep(10)
        }
        check(condition()) { "condition not reached" }
    }

    private fun count(matcher: androidx.compose.ui.test.SemanticsMatcher) =
        rule.onAllNodes(matcher).fetchSemanticsNodes().size

    private fun cards() = (table.state.value as? TableUiState.Dealt)?.cards.orEmpty()

    private fun card(name: String) = hasContentDescription(name, substring = true) and hasClickAction()

    private fun openId() = (overlay.state.value as? CardOverlayUiState.Open)?.athlete?.id

    private fun waitForLifted(id: String) {
        waitFor { openId() == id && count(hasText("Tap a year to turn the card to it")) > 0 }
    }

    private fun close() {
        rule.onNode(hasContentDescription("Close card")).performClick()
        waitFor { overlay.state.value == CardOverlayUiState.Closed }
    }

    @Test
    fun theOpenAthletesSignatureReachesTheLineAndTheSound() {
        signature = Signature("HEY NOW!", "Their shout", SignatureStyle.SHOUT, "crowd_siuuu", "https://example.org/a")
        show()
        waitFor { cards().size == 3 }

        rule.runOnIdle { overlay.open(cards().first().athlete.key) }

        waitFor { feedback.signatures == listOf("crowd_siuuu") }
        val line = rule.onNodeWithTag("card-signature-line")
        line.assertContentDescriptionEquals("Signature: HEY NOW!, Their shout")
        line.performClick()
        waitFor { feedback.signatures.size == 2 }
    }

    @Test
    fun searchOpenCloseLeavesTheCardOnTheTable() {
        show()
        waitFor { cards().size == 3 }
        rule.onNode(hasContentDescription("Search athletes")).performClick()
        rule.onNode(hasSetTextAction()).performTextInput("messi")
        // The table lies blurred under search, out of TalkBack's reach; the one Messi card is the result.
        waitFor { count(card("Sunil Chhetri")) == 0 && count(card("Lionel Messi")) == 1 }
        rule.onNode(card("Lionel Messi")).performClick()

        waitForLifted("Q615")
        // Search stays open under the lifted card (review 338): its term is only cleared when it closes.
        assertEquals("messi", search.state.value.term)
        close()
        assertEquals("", search.state.value.term)

        assertEquals(1, cards().single { it.athlete.id == "Q615" }.landings)
        rule.onNode(card("Lionel Messi")).assertExists()
        rule.onNode(hasSetTextAction()).assertDoesNotExist()
    }

    @Test
    fun holdingASearchResultStepsItsPinThroughTheSharedControl() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        show()
        waitFor { cards().size == 3 }
        rule.onNode(hasContentDescription("Search athletes")).performClick()
        rule.onNode(hasSetTextAction()).performTextInput("messi")
        waitFor { count(card("Sunil Chhetri")) == 0 && count(card("Lionel Messi")) == 1 }
        assertEquals("Pin with alerts", holdLabel(card("Lionel Messi")))

        rule.onNode(card("Lionel Messi")).performSemanticsAction(SemanticsActions.OnLongClick)
        // The label steps while the pin is being saved; the line comes once it is, and leaves after 2 s.
        waitFor { count(hasText("Pinned · alerts on")) == 1 }
        waitFor { runBlocking { user.pins.first() }.any { it.athleteId == "Q615" && it.notify } }
        waitFor { holdLabel(card("Lionel Messi")) == "Turn alerts off" }
        // No sheet: the search stays as it was.
        rule.onNode(hasSetTextAction()).assertExists()

        rule.onNode(card("Lionel Messi")).performSemanticsAction(SemanticsActions.OnLongClick)
        waitFor { holdLabel(card("Lionel Messi")) == "Unpin" }
        waitFor { runBlocking { user.pins.first() }.singleOrNull()?.notify == false }
    }

    private fun holdLabel(matcher: androidx.compose.ui.test.SemanticsMatcher) =
        rule
            .onNode(matcher)
            .fetchSemanticsNode()
            .config[SemanticsActions.OnLongClick]
            .label

    @Test
    fun aboutOpensFromTheOverflowAndBackReturnsToTheTable() {
        show()
        waitFor { cards().size == 3 }
        rule.onNode(hasContentDescription("More options")).performClick()
        rule.onNode(hasText("About & credits")).performClick()
        waitFor { count(hasText("Version 9.9.9")) == 1 }
        rule.onNode(hasContentDescription("Back")).performClick()
        waitFor { count(hasText("Version 9.9.9")) == 0 && cards().size == 3 }
        rule.onNode(card("Sunil Chhetri")).assertExists()
    }

    @Test
    fun aLinkOpensTheTableWithThatCardLiftedAndClosingPutsItDown() {
        show(link = CardLink("Q36159", "basketball"))
        waitForLifted("Q36159")
        assertEquals(null, linked)

        close()

        waitFor { cards().any { it.athlete.id == "Q36159" } }
        rule.onNode(card("LeBron James")).assertExists()
    }

    @Test
    fun aLinkReplacesTheCardThatIsUp() {
        show()
        waitFor { cards().size == 3 }
        rule.onNode(card("Sunil Chhetri")).performClick()
        waitForLifted("Q561004")

        rule.runOnIdle { linked = CardLink("Q36159") }

        waitForLifted("Q36159")
        assertEquals(1, cards().single { it.athlete.id == "Q561004" }.landings)
    }

    @Test
    fun aLinkedCardClosedBeforeTheDealStillLandsOnTheTable() {
        ready.value = false
        show(link = CardLink("Q36159", "basketball"))
        waitForLifted("Q36159")
        close()

        ready.value = true

        waitFor { cards().any { it.athlete.id == "Q36159" } }
    }

    @Test
    fun searchOpensOverTheTableAndBackClosesIt() {
        show()
        waitFor { cards().size == 3 }
        rule.onNode(hasContentDescription("Search athletes")).performClick()
        rule.onNode(hasSetTextAction()).assertExists()
        // The table's own bar is gone under the overlay; its search button is not reachable.
        assertEquals(0, count(hasContentDescription("Search athletes") and hasClickAction() and !hasSetTextAction()))

        rule.runOnIdle { checkNotNull(back).onBackPressed() }

        waitFor { count(hasSetTextAction()) == 0 }
        rule.onNode(card("Sunil Chhetri")).assertExists()
    }

    @Test
    fun theBarsArrowClosesSearch() {
        show()
        waitFor { cards().size == 3 }
        rule.onNode(hasContentDescription("Search athletes")).performClick()
        rule.onNode(hasClickAction() and hasContentDescription("Close search")).performClick()
        waitFor { count(hasSetTextAction()) == 0 }
        rule.onNode(card("Sunil Chhetri")).assertExists()
    }

    // A tapped alert lands on the card and marks what changed (CARD_FEEL section 3).

    private fun lebronPinnedWithAChange() {
        runBlocking {
            val lebron = harness.repository.athlete("basketball/Q36159").getOrThrow()
            user.pin(lebron, notify = true)
            user.recordChanges(lebron.id, listOf(StatsChange.CareerStatChanged("NBA", "games", "1621", "1622")))
        }
    }

    /** Waits for [condition] on the compose clock and the main looper, without sleeping. */
    private fun await(condition: () -> Boolean) {
        rule.waitUntil(timeoutMillis = AWAIT_MILLIS) {
            shadowOf(Looper.getMainLooper()).idle()
            condition()
        }
    }

    private fun markLine() = rule.onAllNodesWithTag("card-marks-line", useUnmergedTree = true)

    private fun lineText(): String =
        markLine()
            .onFirst()
            .fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription]
            .single()

    @Test
    fun aLinkFromAColdStartLiftsTheCardAndMarksWhatChanged() {
        lebronPinnedWithAChange()

        show(link = CardLink("Q36159", "basketball"))

        await { openId() == "Q36159" }
        await { markLine().fetchSemanticsNodes().isNotEmpty() }
        assertEquals("New: 1,622 games, up 1 (NBA)", lineText())
        await { feedback.events.contains(FeedbackEvent.ALERT_LANDED) }
        assertEquals(1, feedback.events.count { it == FeedbackEvent.ALERT_LANDED })
    }

    @Test
    fun aLinkWhileTheAppRunsDoesTheSame() {
        lebronPinnedWithAChange()
        show()
        waitFor { cards().size == 3 }

        rule.runOnIdle { linked = CardLink("Q36159", "basketball") }
        rule.waitForIdle()

        await { openId() == "Q36159" }
        await { markLine().fetchSemanticsNodes().isNotEmpty() }
        assertEquals("New: 1,622 games, up 1 (NBA)", lineText())
        assertEquals(null, linked)
    }

    @Test
    fun aLinkPutsDownTheCardThatIsUpAndLiftsTheMarkedOne() {
        lebronPinnedWithAChange()
        show()
        waitFor { cards().size == 3 }
        rule.onNode(card("Sunil Chhetri")).performClick()
        waitForLifted("Q561004")
        assertEquals(0, markLine().fetchSemanticsNodes().size)

        rule.runOnIdle { linked = CardLink("Q36159", "basketball") }
        rule.waitForIdle()

        await { openId() == "Q36159" }
        await { markLine().fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, cards().single { it.athlete.id == "Q561004" }.landings)
    }

    @Test
    fun aLinkToACardThatIsNotOnTheTableLiftsItWithoutMarksOrSound() {
        show()
        waitFor { cards().size == 3 }
        val off = listOf("Q615", "Q213854").first { id -> cards().none { it.athlete.id == id } }

        rule.runOnIdle { linked = CardLink(off, if (off == "Q615") null else "cricket") }

        await { openId() == off }
        assertEquals(0, markLine().fetchSemanticsNodes().size)
        assertFalse(feedback.events.contains(FeedbackEvent.ALERT_LANDED))
    }

    @Test
    fun theMarksAreGoneAfterTheCardIsClosed() {
        lebronPinnedWithAChange()
        show(link = CardLink("Q36159", "basketball"))
        await { markLine().fetchSemanticsNodes().isNotEmpty() }

        close()

        await { runBlocking { user.recordedChanges("Q36159") }.isEmpty() }
        rule.runOnIdle { linked = CardLink("Q36159", "basketball") }
        await { openId() == "Q36159" }
        assertEquals(0, markLine().fetchSemanticsNodes().size)
    }

    @Test
    fun aLinkClosesAboutAndSettingsAndLiftsTheCardOverTheTable() {
        lebronPinnedWithAChange()
        show()
        waitFor { cards().size == 3 }
        rule.onNode(hasContentDescription("More options")).performClick()
        rule.onNode(hasText("About & credits")).performClick()
        waitFor { count(hasText("Version 9.9.9")) == 1 }

        rule.runOnIdle { linked = CardLink("Q36159", "basketball") }
        rule.waitForIdle()

        await { openId() == "Q36159" }
        await { count(hasText("Version 9.9.9")) == 0 }
    }

    private companion object {
        const val AWAIT_MILLIS = 20_000L
    }
}
