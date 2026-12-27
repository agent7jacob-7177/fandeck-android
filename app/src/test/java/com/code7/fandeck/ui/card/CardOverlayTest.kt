package com.code7.fandeck.ui.card

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.PinSnapshot
import com.code7.fandeck.data.user.TableSpot
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.JavaRandom
import com.code7.fandeck.domain.table.Dealer
import com.code7.fandeck.ui.RepositoryHarness
import com.code7.fandeck.ui.table.TableScreen
import com.code7.fandeck.ui.table.TableUiState
import com.code7.fandeck.ui.table.TableViewModel
import com.code7.fandeck.ui.theme.FanDeckTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The overlay on the real table: the fixture pack (Messi, Rapinoe, Chhetri) dealt by a real
 * [TableViewModel], the overlay driven by a real [CardOverlayViewModel], and live athletes served
 * from the recorded fixtures. Nothing uses the network.
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class CardOverlayTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val harness = RepositoryHarness(UnconfinedTestDispatcher())
    private val db =
        Room.inMemoryDatabaseBuilder(context, FanDeckDatabase::class.java).allowMainThreadQueries().build()
    private val user = UserRepository(db.userDao())
    private val interests = InterestRepository(db.interestDao(), io = Dispatchers.IO)
    private lateinit var table: TableViewModel
    private lateinit var overlay: CardOverlayViewModel

    // Owns the ViewModels, so tearDown can cancel their database collectors before the database closes.
    private val viewModels = ViewModelStore()

    // Search over the table, as the app's nav host sets and clears it.
    private var searching by mutableStateOf(false)
    private lateinit var view: View

    @Before
    fun setUp() {
        // Granted, so a first step goes straight to alerts; the permission's own tests are PinHostTest.
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        runBlocking { harness.content.load() }
        val factory =
            viewModelFactory {
                initializer {
                    TableViewModel(
                        harness.content,
                        user,
                        interests,
                        Dealer(JavaRandom(1)),
                        MutableStateFlow(true),
                        random = JavaRandom(2),
                    )
                }
                initializer {
                    CardOverlayViewModel(
                        loadAthlete = { id -> harness.repository.athlete(id).getOrNull() },
                        sport = harness.content::sport,
                        user = user,
                        interests = interests,
                    )
                }
            }
        val provider = ViewModelProvider.create(viewModels, factory)
        table = provider[TableViewModel::class]
        overlay = provider[CardOverlayViewModel::class]
        val image = Bitmap.createBitmap(20, 30, Bitmap.Config.ARGB_8888).asImage()
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = true) {
                    view = LocalView.current
                    TableScreen(
                        viewModel = table,
                        overlayViewModel = overlay,
                        onSearch = {},
                        reduceMotion = false,
                        search = if (searching) ({ _ -> }) else null,
                        onSearchDone = { searching = false },
                    )
                }
            }
        }
    }

    @After
    fun tearDown() {
        viewModels.clear()
        db.close()
        harness.close()
    }

    private fun cards() = (table.state.value as? TableUiState.Dealt)?.cards.orEmpty()

    private fun tableCard(name: String) = hasContentDescription(name, substring = true) and hasClickAction()

    /** Idles compose and the main looper until [condition] holds; Room answers on its own threads. */
    private fun waitFor(condition: () -> Boolean) {
        repeat(500) {
            composeTestRule.waitForIdle()
            if (condition()) return
            Thread.sleep(10)
        }
        check(condition()) { "condition not reached" }
    }

    private fun waitForText(text: String) = waitFor { composeTestRule.onAllNodesWithTextCount(text) > 0 }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithTextCount(text: String) =
        onAllNodes(
            androidx.compose.ui.test
                .hasText(text),
        ).fetchSemanticsNodes().size

    private fun waitForTable(count: Int) {
        waitFor { cards().size == count }
        composeTestRule.waitForIdle()
    }

    @Test
    fun openTurnToAYearAndCloseBackOntoTheTable() {
        waitForTable(3)
        val dealt = cards().map { it.athlete.id }
        composeTestRule.onNode(tableCard("Lionel Messi")).performClick()

        // Lifted: the front, then the rail beside it.
        waitForText("League and country only · cup games not counted")
        waitForText("Tap a year to turn the card to it")
        composeTestRule
            .onNodeWithContentDescription(
                "Close card",
            ).assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule
            .onNodeWithContentDescription("Not pinned. Pin with alerts")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithContentDescription("Share card").assertDoesNotExist()
        // The table under the card is out of TalkBack's reach while the card is up.
        composeTestRule.onNode(tableCard("Megan Rapinoe")).assertDoesNotExist()

        composeTestRule.onNodeWithText("2009").performClick()
        waitForText("turned 22 that year")
        assertEquals(2009, (overlay.state.value as CardOverlayUiState.Open).year)

        composeTestRule.onNodeWithText("Back to today").assertHeightIsAtLeast(48.dp).performClick()
        waitForText("League and country only · cup games not counted")
        assertNull((overlay.state.value as CardOverlayUiState.Open).year)

        composeTestRule.onNodeWithText("2009").performClick()
        waitForText("turned 22 that year")
        composeTestRule.onNodeWithContentDescription("Close card").performClick()

        waitFor { overlay.state.value == CardOverlayUiState.Closed }
        composeTestRule.waitForIdle()
        // Messi is back in his place on the table, landed, and the deal is unchanged.
        assertEquals(dealt, cards().map { it.athlete.id })
        assertEquals(1, cards().single { it.athlete.id == "Q615" }.landings)
        composeTestRule.onNode(tableCard("Lionel Messi")).assertExists()
        composeTestRule.onNodeWithText("Lionel Messi is back on the table").assertExists()
        assertTrue(runBlocking { interests.weights.first() }.isNotEmpty())
    }

    @Test
    fun theStatusBarHasLightIconsOnSearchAndTheCardAndDarkOnesBackOnTheTable() {
        waitForTable(3)
        val bars =
            composeTestRule.runOnIdle {
                WindowCompat.getInsetsController((view.context as Activity).window, view)
            }
        // As enableEdgeToEdge leaves it in the light theme: "light status bars", so dark icons.
        composeTestRule.runOnIdle { bars.isAppearanceLightStatusBars = true }
        val darkIcons = { composeTestRule.runOnIdle { bars.isAppearanceLightStatusBars } }

        composeTestRule.runOnIdle { searching = true }
        assertFalse(darkIcons())
        composeTestRule.runOnIdle { searching = false }
        assertTrue(darkIcons())

        composeTestRule.onNode(tableCard("Lionel Messi")).performClick()
        waitForText("Tap a year to turn the card to it")
        assertFalse(darkIcons())
        composeTestRule.onNodeWithContentDescription("Close card").performClick()
        waitFor { overlay.state.value == CardOverlayUiState.Closed }
        assertTrue(darkIcons())

        // A card from search: closing it closes search too, and the table is back.
        composeTestRule.runOnIdle { searching = true }
        composeTestRule.runOnIdle { overlay.open("Q36159") }
        waitForText("Tap a year to turn the card to it")
        assertFalse(darkIcons())
        composeTestRule.onNodeWithContentDescription("Close card").performClick()
        waitFor { overlay.state.value == CardOverlayUiState.Closed }
        assertFalse(searching)
        assertTrue(darkIcons())
    }

    @Test
    fun aCardOpenedFromSearchIsPutDownInAFreeSlot() {
        waitForTable(3)
        // A live athlete, as a search result would open it (T17 wires the search screen to this).
        composeTestRule.runOnIdle { overlay.open("Q36159") }
        waitForText("Tap a year to turn the card to it")
        composeTestRule.onNodeWithText("LEBRON JAMES").assertExists()

        composeTestRule.onNodeWithContentDescription("Close card").performClick()
        waitFor { overlay.state.value == CardOverlayUiState.Closed }
        composeTestRule.waitForIdle()

        assertEquals(4, cards().size)
        assertEquals("Q36159", cards().last().athlete.id)
        composeTestRule.onNode(tableCard("LeBron James")).assertExists()
    }

    @Test
    fun thePinButtonStepsThePinAndTheTableShowsIt() {
        waitForTable(3)
        composeTestRule.onNode(tableCard("Sunil Chhetri")).performClick()
        waitForText("Tap a year to turn the card to it")

        composeTestRule.onNodeWithContentDescription("Not pinned. Pin with alerts").performClick()
        waitForDescription("Pinned, alerts on. Turn alerts off")
        waitForText("Pinned · alerts on")
        assertTrue(runBlocking { user.pins.first() }.single { it.athleteId == "Q561004" }.notify)

        composeTestRule.onNodeWithContentDescription("Pinned, alerts on. Turn alerts off").performClick()
        waitForDescription("Pinned, alerts off. Unpin")
        assertFalse(runBlocking { user.pins.first() }.single().notify)

        composeTestRule.onNodeWithContentDescription("Close card").performClick()
        waitFor { overlay.state.value == CardOverlayUiState.Closed }
        // The pinned card saves the slot it lies in, so it keeps it at the next deal.
        waitFor { runBlocking { user.pins.first() }.single().slot != null }
        assertTrue(cards().single { it.athlete.id == "Q561004" }.pinned)
    }

    @Test
    fun holdingATableCardStepsItsPinAndTheLabelNamesTheNextStep() {
        waitForTable(3)
        val card = tableCard("Sunil Chhetri")
        assertEquals("Pin with alerts", holdLabel(card))
        composeTestRule.onNode(card).performSemanticsAction(SemanticsActions.OnLongClick)
        waitFor { cards().single { it.athlete.id == "Q561004" }.pinned }
        assertEquals(CardOverlayUiState.Closed, overlay.state.value)
        assertTrue(runBlocking { user.pins.first() }.single().notify)
        waitForText("Pinned · alerts on")

        waitFor { holdLabel(card) == "Turn alerts off" }
        composeTestRule.onNode(card).performSemanticsAction(SemanticsActions.OnLongClick)
        waitFor { holdLabel(card) == "Unpin" }
        assertFalse(runBlocking { user.pins.first() }.single().notify)

        composeTestRule.onNode(card).performSemanticsAction(SemanticsActions.OnLongClick)
        waitFor { cards().none { it.pinned } }
        waitForText("Unpinned")
    }

    @Test
    fun undoPutsBackThePinWithItsSlotSpotSnapshotAndBadge() {
        waitForTable(3)
        val chhetri = cards().single { it.athlete.id == "Q561004" }.athlete
        runBlocking {
            user.pin(chhetri, notify = false)
            user.setSlot(chhetri.id, 2)
            user.setSpot(chhetri.id, TableSpot(0.4f, 0.6f))
            user.setBadge(chhetri.id, "+1 goal")
            user.setSnapshot(chhetri.id, PinSnapshot(awardsVersion = 3))
        }
        val before = runBlocking { db.userDao().find(chhetri.id) }
        waitFor { cards().single { it.athlete.id == "Q561004" }.pinned }

        composeTestRule.onNode(tableCard("Sunil Chhetri")).performSemanticsAction(SemanticsActions.OnLongClick)
        waitFor { cards().none { it.pinned } }
        waitForText("Undo")
        composeTestRule.onNodeWithText("Undo").performClick()
        waitFor { cards().single { it.athlete.id == "Q561004" }.pinned }
        assertEquals(before, runBlocking { db.userDao().find(chhetri.id) })
    }

    private fun waitForDescription(text: String) =
        waitFor { composeTestRule.onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty() }

    /** The label of the card's hold action, which a screen reader lists. */
    private fun holdLabel(card: SemanticsMatcher) =
        composeTestRule
            .onNode(card)
            .fetchSemanticsNode()
            .config[SemanticsActions.OnLongClick]
            .label

    @Test
    fun anAthleteThatCannotBeLoadedSaysSoAndCloses() {
        waitForTable(3)
        harness.down = true
        composeTestRule.runOnIdle { overlay.open("Q999999") }
        waitForText("This card could not be loaded")
        composeTestRule.onNodeWithContentDescription("Close card").performClick()
        waitFor { overlay.state.value == CardOverlayUiState.Closed }
        assertEquals(3, cards().size)
    }
}
