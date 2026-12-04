package com.code7.fandeck.ui.table

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.DpRect
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Task 426: the note over the deck (the tip, or the first-launch toast) never lies over a card,
 * at 411dp and 320dp, at font scale 1 and 2, in light and dark, with the "Dealt for you" banner
 * shown and hidden; and the banner's wildcards chip is never cut. Each golden also checks the
 * bounds, so a regression fails even before anyone looks at the picture.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PHONE)
class TableNoteScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    /** A returning user's personalised deal: banner, tip, pinned cards and wildcards on 4 columns. */
    private val tipDeal =
        InterestSamples.dealt().copy(
            cards =
                TableSamples
                    .cards(pinned = setOf("Q3", "Q5"), wildcards = setOf("Q9", "Q10"))
                    .sortedByDescending { it.pinned },
            notice = TableNotice.TIP,
        )

    private val firstDeal =
        TableUiState.Dealt(number = 1, seed = 7L, cards = TableSamples.cards(), notice = TableNotice.RANDOM_DEAL)

    @Test
    fun phoneLight() = golden("411_light", tipDeal, darkTheme = false)

    @Test
    fun phoneDark() = golden("411_dark", tipDeal, darkTheme = true)

    @Test
    @Config(fontScale = 2f)
    fun phoneFont2Light() = golden("411_font2_light", tipDeal, darkTheme = false)

    @Test
    @Config(fontScale = 2f)
    fun phoneFont2Dark() = golden("411_font2_dark", tipDeal, darkTheme = true)

    @Test
    @Config(qualifiers = CI)
    fun narrowLight() = golden("320_light", tipDeal, darkTheme = false)

    @Test
    @Config(qualifiers = CI)
    fun narrowDark() = golden("320_dark", tipDeal, darkTheme = true)

    @Test
    @Config(qualifiers = CI, fontScale = 2f)
    fun narrowFont2Light() = golden("320_font2_light", tipDeal, darkTheme = false)

    @Test
    @Config(qualifiers = CI, fontScale = 2f)
    fun narrowFont2Dark() = golden("320_font2_dark", tipDeal, darkTheme = true)

    @Test
    @Config(qualifiers = CI, fontScale = 2f)
    fun narrowFont2BannerHidden() {
        show(tipDeal.copy(bannerHidden = true), darkTheme = true)
        assertClearOfNote(TIP)
    }

    @Test
    fun phoneBannerHidden() {
        show(tipDeal.copy(bannerHidden = true), darkTheme = false)
        assertClearOfNote(TIP)
    }

    @Test
    @Config(qualifiers = CI, fontScale = 2f)
    fun narrowFont2FirstDealToast() {
        show(firstDeal, darkTheme = false)
        assertClearOfNote(TOAST)
    }

    @Test
    @Config(fontScale = 2f)
    fun phoneFont2FirstDealToast() {
        show(firstDeal, darkTheme = true)
        assertClearOfNote(TOAST)
    }

    /** Putting the note away moves no card: its room is kept until the next deal. */
    @Test
    @Config(qualifiers = CI)
    fun dismissingTheNoteMovesNoCard() {
        var state by mutableStateOf<TableUiState>(tipDeal)
        setTable(darkTheme = false) { state }
        val before = cardBounds()
        state = tipDeal.copy(notice = null)
        composeTestRule.waitForIdle()
        assertEquals(before, cardBounds())
    }

    /** At font scale 2 on the CI screen, "+2 wildcards" is drawn whole, not cut to "+2 …". */
    @Test
    @Config(qualifiers = CI, fontScale = 2f)
    fun theWildcardsChipIsWhole() {
        show(tipDeal, darkTheme = true)
        val chip = composeTestRule.onNodeWithText("+2 wildcards", useUnmergedTree = true)
        val layout =
            chip.fetchSemanticsNode().let { node ->
                val results = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
                results.single()
            }
        assertTrue("the chip is ellipsized", layout.lineCount == 1 && !layout.isLineEllipsized(0))
    }

    private fun golden(
        name: String,
        state: TableUiState.Dealt,
        darkTheme: Boolean,
    ) {
        show(state, darkTheme)
        assertClearOfNote(TIP)
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/table_note_$name.png")
    }

    private fun show(
        state: TableUiState,
        darkTheme: Boolean,
    ) = setTable(darkTheme) { state }

    @OptIn(ExperimentalCoilApi::class)
    private fun setTable(
        darkTheme: Boolean,
        state: () -> TableUiState,
    ) {
        val image = TableSamples.photo().asImage()
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = darkTheme) {
                    TableContent(
                        state = state(),
                        onSearch = {},
                        onDealAgain = {},
                        onCardClick = {},
                        onDismissNotice = {},
                        // Every card in place and the note shown on the first frame.
                        reduceMotion = true,
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun cardBounds(): List<DpRect> =
        composeTestRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionItemInfo))
            .fetchSemanticsNodes()
            .map { node -> composeTestRule.density.run { node.boundsInRoot.toDpRect() } }

    private fun Rect.toDpRect() =
        composeTestRule.density.run { DpRect(left.toDp(), top.toDp(), right.toDp(), bottom.toDp()) }

    private fun assertClearOfNote(text: String) {
        val note = composeTestRule.onNodeWithText(text).getUnclippedBoundsInRoot()
        val cards = cardBounds()
        assertEquals(TableSamples.cards().size, cards.size)
        cards.forEach { card ->
            assertTrue("card ending at ${card.bottom} lies under the note from ${note.top}", card.bottom <= note.top)
        }
    }

    private companion object {
        const val TIP = "Tap to pick up · hold to pin · deck deals again"
        const val TOAST = "Dealt 10 cards at random"
    }
}

/** A typical phone (411dp wide, the review's emulator) and the CI emulator's screen. */
private const val PHONE = "w411dp-h891dp-xxhdpi"
private const val CI = "w320dp-h640dp-mdpi"
