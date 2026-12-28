package com.code7.fandeck.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.code7.fandeck.data.content.athletes
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.user.Signal
import com.code7.fandeck.domain.TimelineBuilder
import com.code7.fandeck.domain.railRows
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.ui.card.CardOverlayUiState
import com.code7.fandeck.ui.feedback.FeedbackEvent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * Task 2883: what is on screen survives a change of the window's size, between a foldable's cover and
 * inner screens and back, both by a real fold ([Resize.FOLD]) and under a running composition
 * ([Resize.LIVE]). Motion is on. Every change is checked to have changed the layout ([ResizeHarness.resize]).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class FoldableCardResizeTest(
    private val first: Screen,
    private val second: Screen,
    mode: Resize,
) {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val app = ResizeHarness(rule, mode, first, second)
    private val live = mode == Resize.LIVE

    @After
    fun tearDown() = app.close()

    @Test
    fun anOpenCardKeepsItsYearAndCareerList() {
        app.show()
        val dealt = app.dealt()
        openMessi()
        val row = yearRow(2009)
        rule.onNodeWithTag(row).performScrollTo().performClick()
        app.waitFor { app.openCard()?.year == 2009 }
        // The reader then drags the list so that 2009 lies well inside it, with older years under it.
        val top = { rule.onNodeWithTag(row).getUnclippedBoundsInRoot().top }
        val before = top()
        rule.onNodeWithTag(row).performTouchInput {
            swipe(center, center - Offset(0f, LIST_DRAG.toPx()), SWIPE_MILLIS)
        }
        rule.waitForIdle()
        assertTrue("the list did not scroll: $before ${top()}", top() < before)
        rule.onNodeWithTag(row).assertIsDisplayed()

        for (screen in listOf(second, first)) {
            app.resize(screen)
            app.waitFor { count(hasText("that year", substring = true)) > 0 }
            assertEquals(MESSI, app.openCard()?.athlete?.id)
            assertEquals(2009, app.openCard()?.year)
            rule.onNodeWithTag(row).assertIsDisplayed().assertIsSelected()
        }
        assertSameDeal(dealt, pickUps = 1)
    }

    @Test
    fun aSearchKeepsItsTermResultsAndFocus() {
        app.show()
        val dealt = app.dealt()
        rule.onNode(hasContentDescription("Search athletes")).performClick()
        rule.onNode(hasSetTextAction()).performTextInput("messi")
        app.waitFor { onlyTheResultIsLeft() }

        for (screen in listOf(second, first)) {
            app.resize(screen)
            app.waitFor { count(hasSetTextAction()) == 1 && onlyTheResultIsLeft() }
            assertEquals("messi", app.search.state.value.term)
            rule.onNode(hasSetTextAction() and hasText("messi")).assertIsDisplayed().assertIsFocused()
            rule.onNode(card("Lionel Messi")).assertIsDisplayed()
        }

        rule.onNode(card("Lionel Messi")).performClick()
        waitForLifted(MESSI)
        assertSameDeal(dealt, pickUps = 1)
    }

    @Test
    fun settingsStayOpen() {
        app.show()
        val dealt = app.dealt()
        openMenu("Sports")
        assertStaysOpen(hasText("Sports you follow"))
        assertSameDeal(dealt, pickUps = 0)
    }

    @Test
    fun theDeckSheetStaysOpen() {
        installWorldCupDeck()
        app.show()
        val dealt = app.dealt()
        openMenu("Choose deck")
        assertStaysOpen(hasText("Choose a deck"))
        assertSameDeal(dealt, pickUps = 0)
    }

    @Test
    fun theWhySheetStaysOpen() {
        runBlocking {
            val messi =
                app.repositories.repository
                    .athlete(MESSI)
                    .getOrThrow()
            app.interests.record(messi, Signal.PIN)
        }
        app.show()
        val dealt = app.dealt()
        openMenu("Why these cards?")
        assertStaysOpen(hasText("Learned on this phone", substring = true))
        assertSameDeal(dealt, pickUps = 0)
    }

    @Test
    fun movedPinsStayOnScreenAndReturnToTheirPlaces() {
        pinEveryone()
        app.show()
        app.waitFor { app.cards().size == NAMES.size && app.cards().all { it.pinned } }
        val dealt = app.dealt()
        // The first deal's toast has left, as it has by the time anyone folds the phone.
        dismissNote()
        dragPins()
        app.waitFor { runBlocking { app.user.pins.first() }.all { it.spot != null } }
        app.settle()
        val places = places()
        val spots = app.cards().map { it.spot }

        app.resize(second)
        app.settle()
        assertEquals(NAMES.toSet(), NAMES.filter { count(card(it)) == 1 }.toSet())
        places().forEach(::assertInWindow)

        app.resize(first)
        app.settle()
        places.zip(places()).forEach { (was, now) -> assertSamePlace(was, now) }
        assertEquals(spots, app.cards().map { it.spot })
        // The three drags picked a card up each; the resizes none.
        assertSameDeal(dealt, pickUps = NAMES.size)
    }

    @Test
    fun dealtCardsKeepTheirPlacesOnceTheNoteIsGone() {
        app.show()
        val dealt = app.dealt()
        app.resize(second)
        app.resize(first)
        dismissNote()
        val places = places()

        app.resize(second)
        app.resize(first)
        app.settle()

        places.zip(places()).forEach { (was, now) -> assertSamePlace(was, now) }
        assertSameDeal(dealt, pickUps = 0)
    }

    @Test
    fun aResizeDuringADragLeavesTheTableUsable() {
        app.show()
        val dealt = app.dealt()
        val name = NAMES.first()
        val dealtAt = rule.onNode(card(name)).getUnclippedBoundsInRoot()
        rule.onNode(card(name)).performTouchInput {
            down(center)
            moveBy(Offset(30.dp.toPx(), 30.dp.toPx()))
        }
        rule.waitForIdle()
        assertTrue("no drag", rule.onNode(card(name)).getUnclippedBoundsInRoot() != dealtAt)

        app.resize(second)
        // A live window keeps the finger down; a recreated activity never sees it lift.
        if (live) {
            rule.onNode(card(name)).performTouchInput {
                moveBy(Offset(10.dp.toPx(), 10.dp.toPx()))
                up()
            }
        }
        app.settle()
        assertInWindow(rule.onNode(card(name)).getUnclippedBoundsInRoot())
        app.resize(first)
        app.settle()
        assertInWindow(rule.onNode(card(name)).getUnclippedBoundsInRoot())

        // One drag, one pick-up: the resizes play none.
        assertEquals(1, app.feedback.count(FeedbackEvent.PICK_UP))
        // The table takes the next gesture.
        rule.onNode(card(name)).performClick()
        app.waitFor { app.openCard() != null }
        assertEquals(dealt, app.dealt())
    }

    @Test
    fun aResizeDuringTheLiftStillBringsTheCardUp() {
        app.show()
        val dealt = app.dealt()
        rule.mainClock.autoAdvance = false
        rule.onNode(card("Lionel Messi")).performClick()
        app.frameUntil { app.openCard() != null }
        rule.mainClock.advanceTimeBy(MID_MOTION_MILLIS)
        assertEquals("the rail is up: the lift was over", 0, count(hasText(RAIL_HINT)))

        app.resize(second)
        rule.mainClock.autoAdvance = true
        waitForLifted(MESSI)
        rule.onNodeWithTag("card-close-button").assertIsDisplayed()
        val disturbed = pixels()
        assertSameDeal(dealt, pickUps = 1)
        closeCard()
        openMessi()
        // The card is drawn as one lifted with nothing in the way.
        assertLooksAlike(pixels(), disturbed)
        app.resize(first)
        waitForLifted(MESSI)
        closeCard()
        rule.onNode(card("Lionel Messi")).assertIsDisplayed()
    }

    @Test
    fun aResizeDuringTheDropPutsTheCardDown() {
        app.show()
        val dealt = app.dealt()
        app.resize(second)
        val resting = pixels("Lionel Messi")
        app.resize(first)
        openMessi()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("card-close-button").performClick()
        rule.mainClock.advanceTimeBy(MID_MOTION_MILLIS)
        assertEquals("the drop was over", true, app.openCard()?.closing)

        app.resize(second)
        rule.mainClock.autoAdvance = true
        app.waitFor { app.overlay.state.value == CardOverlayUiState.Closed }
        app.settle()
        assertInWindow(rule.onNode(card("Lionel Messi")).assertIsDisplayed().getUnclippedBoundsInRoot())
        // Drawn where it lies, not an empty place.
        assertLooksAlike(resting, pixels("Lionel Messi"))
        assertSameDeal(dealt, pickUps = 1)
        openMessi()
        closeCard()
        app.resize(first)
    }

    @Test
    fun fiveQuickChangesInARow() {
        app.show()
        val dealt = app.dealt()
        openMessi()
        rule.mainClock.autoAdvance = false
        listOf(second, first, second, first, second).forEach {
            app.resize(it)
            rule.mainClock.advanceTimeBy(QUICK_MILLIS)
        }
        rule.mainClock.autoAdvance = true
        waitForLifted(MESSI)
        assertInWindow(rule.onNodeWithTag("card-close-button").getUnclippedBoundsInRoot())
        closeCard()
        rule.onNode(card("Lionel Messi")).assertIsDisplayed()
        assertSameDeal(dealt, pickUps = 1)
    }

    private fun count(matcher: SemanticsMatcher) = rule.onAllNodes(matcher).fetchSemanticsNodes().size

    private fun card(name: String) = hasContentDescription(name, substring = true) and hasClickAction()

    /** The table under the search is out of reach, so the one Messi card is the result. */
    private fun onlyTheResultIsLeft() = count(card("Sunil Chhetri")) == 0 && count(card("Lionel Messi")) == 1

    private fun waitForLifted(id: String) =
        app.waitFor { app.openCard()?.athlete?.id == id && count(hasText(RAIL_HINT)) > 0 }

    private fun openMessi() {
        rule.onNode(card("Lionel Messi")).performClick()
        waitForLifted(MESSI)
    }

    private fun closeCard() {
        rule.onNodeWithTag("card-close-button").performClick()
        app.waitFor { app.overlay.state.value == CardOverlayUiState.Closed }
    }

    /** The window's pixels once the toasts are gone; with [name], those in the middle of that card. */
    private fun pixels(name: String? = null): IntArray {
        rule.mainClock.advanceTimeBy(TOAST_MILLIS)
        app.settle()
        val window = rule.onNodeWithTag(ResizeHarness.WINDOW)
        val image = window.captureToImage()
        var left = 0
        var top = 0
        var width = image.width
        var height = image.height
        if (name != null) {
            val at = app.windowBounds()
            val bounds = rule.onNode(card(name)).getUnclippedBoundsInRoot()
            val scale = image.width / (at.right - at.left).value
            width = ((bounds.right - bounds.left).value * scale / 2).toInt()
            height = ((bounds.bottom - bounds.top).value * scale / 2).toInt()
            left = ((bounds.left - at.left).value * scale + width / 2).toInt()
            top = ((bounds.top - at.top).value * scale + height / 2).toInt()
        }
        return IntArray(width * height).also { image.readPixels(it, left, top, width, height) }
    }

    private fun assertLooksAlike(
        expected: IntArray,
        actual: IntArray,
    ) {
        assertEquals(expected.size, actual.size)
        val differing = expected.indices.count { expected[it] != actual[it] }
        assertTrue("$differing of ${expected.size} pixels differ", differing < expected.size * PIXEL_SHARE)
    }

    private fun dismissNote() {
        rule.mainClock.advanceTimeBy(TOAST_MILLIS)
        app.waitFor { app.deal().notice == null }
    }

    private fun openMenu(item: String) {
        rule.onNode(hasContentDescription("More options")).performClick()
        rule.onNode(hasText(item)).performClick()
    }

    private fun assertStaysOpen(marker: SemanticsMatcher) {
        app.waitFor { count(marker) == 1 }
        for (screen in listOf(second, first)) {
            app.resize(screen)
            app.waitFor { count(marker) == 1 }
            assertInWindow(rule.onNode(marker).assertIsDisplayed().getUnclippedBoundsInRoot())
        }
    }

    private fun yearRow(year: Int): String {
        val messi =
            runBlocking {
                app.repositories.repository
                    .athlete(MESSI)
                    .getOrThrow()
            }
        val index = railRows(TimelineBuilder.build(messi)).indexOfFirst { it.year == year }
        return "card-year-$index"
    }

    private fun installWorldCupDeck() {
        fun fixture(path: String) = checkNotNull(javaClass.getResource("/fixtures/$path")).readText()
        val index = Json { ignoreUnknownKeys = true }.decodeFromString<ContentIndex>(fixture("wc2026/index.json"))
        runBlocking {
            check(app.repositories.content.installExtraPack(index.extraPacks.single(), fixture("soccer/wc2026.json")))
        }
    }

    private fun pinEveryone() =
        runBlocking {
            app.repositories.content
                .athletes()
                .forEach { app.user.pin(it, notify = false) }
        }

    /** Drops each card somewhere of its own, well away from where it was dealt. */
    private fun dragPins() {
        NAMES.forEachIndexed { index, name ->
            val window = app.windowBounds()
            val from = rule.onNode(card(name)).getUnclippedBoundsInRoot()
            val (across, down) = DROPS[index]
            val width = window.right - window.left
            val height = window.bottom - window.top
            rule.onNode(card(name)).performTouchInput {
                val to = Offset((window.left + width * across).toPx(), (window.top + height * down).toPx())
                val by = to - Offset((from.left + from.right).toPx() / 2, (from.top + from.bottom).toPx() / 2)
                swipe(center, center + by, SWIPE_MILLIS)
            }
            app.settle()
        }
    }

    /** Where each card lies, measured from the window's top left corner. */
    private fun places() =
        NAMES.map { name ->
            val window = app.windowBounds()
            val card = rule.onNode(card(name)).getUnclippedBoundsInRoot()
            DpRect(card.left - window.left, card.top - window.top, card.right - window.left, card.bottom - window.top)
        }

    /** [bounds] as [places] measures them, or as they are in the root: within the window either way. */
    private fun assertInWindow(bounds: DpRect) {
        val window = app.windowBounds()
        val width = window.right - window.left
        val height = window.bottom - window.top
        assertTrue(
            "$bounds is not inside $width x $height",
            bounds.left >= (-1).dp && bounds.top >= (-1).dp &&
                bounds.right <= width + 1.dp && bounds.bottom <= height + 1.dp,
        )
    }

    private fun assertSamePlace(
        was: DpRect,
        now: DpRect,
    ) {
        val moved = listOf(was.left - now.left, was.top - now.top, was.right - now.right, was.bottom - now.bottom)
        assertTrue("$was is now $now", moved.all { abs(it.value) <= 1f })
    }

    /** No new deal, the same cards, and the card was picked up [pickUps] times. */
    private fun assertSameDeal(
        dealt: Pair<Int, List<String>>,
        pickUps: Int,
    ) {
        app.settle()
        assertEquals(dealt, app.dealt())
        assertEquals(dealt.second, app.cards().map { it.athlete.key })
        assertEquals(pickUps, app.feedback.count(FeedbackEvent.PICK_UP))
    }

    companion object {
        private const val MESSI = "Q615"
        private const val RAIL_HINT = "Tap a year to turn the card to it"
        private const val SWIPE_MILLIS = 300L
        private val LIST_DRAG = 120.dp
        private const val MID_MOTION_MILLIS = 100L
        private const val QUICK_MILLIS = 32L
        private const val TOAST_MILLIS = 10_000L
        private const val PIXEL_SHARE = 0.05
        private val NAMES = listOf("Lionel Messi", "Sunil Chhetri", "Megan Rapinoe")
        private val DROPS = listOf(0.2f to 0.6f, 0.8f to 0.65f, 0.5f to 0.8f)

        private val COVER = Screen(474, 524, "xhdpi")
        private val NARROW = Screen(360, 840, "xxhdpi")
        private val WIDE_FOLD = Screen(466, 678, "xhdpi")
        private val INNER = Screen(951, 669, "420dpi")

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} {1} {2}")
        fun cases() =
            listOf(COVER to NARROW, WIDE_FOLD to INNER).flatMap { (from, to) ->
                Resize.entries.map { arrayOf(from, to, it) }
            }
    }
}
