package com.code7.fandeck.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.ui.card.CardColors
import com.code7.fandeck.ui.card.Front
import com.code7.fandeck.ui.card.OverlaySpec
import com.code7.fandeck.ui.table.InterestSpec
import com.code7.fandeck.ui.table.PinSpec
import com.code7.fandeck.ui.table.TableSpec
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

/**
 * T18 contrast pass: every text colour of the table redesign against the surface it is drawn on,
 * at that surface's worst point (WCAG 2 contrast ratio). Text needs 4.5:1; only large text (at
 * least 24sp, or 18.66sp in bold) may go down to 3:1, and every such case is named.
 *
 * Translucent fills are composited over the worst thing that can lie under them: white (card
 * stock, linen, a bright photo) for light text, black for dark text. The table's felt is taken at
 * its brightest point, the middle of the lamp's glow.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ContrastTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private data class Check(
        val screen: String,
        val text: String,
        val ink: Color,
        val surfaces: List<Color>,
        val large: Boolean = false,
    ) {
        val ratio: Double get() = surfaces.minOf { contrast(ink, it) }
        val needed: Double get() = if (large) LARGE else NORMAL
    }

    private lateinit var light: ColorScheme
    private lateinit var dark: ColorScheme

    @Test
    fun everyTextTokenReadsAgainstItsSurface() {
        composeTestRule.setContent {
            FanDeckTheme(darkTheme = false) { light = MaterialTheme.colorScheme }
            FanDeckTheme(darkTheme = true) { dark = MaterialTheme.colorScheme }
        }
        composeTestRule.waitForIdle()
        val checks =
            table() + cards() + bigCard() + overlay() + banner() + sheets() + search() +
                sportAccentsAndStats() + sportPickerAndChips()
        File("build/a11y").mkdirs()
        File("build/a11y/contrast.md").writeText(report(checks))
        val failing = checks.filter { it.ratio < it.needed }
        assertTrue("Under the contrast bar:\n" + report(failing), failing.isEmpty())
    }

    /** The surface at its brightest: the middle of the felt under the lamp's glow. */
    private val feltLit = TableTokens.LampGlow.compositeOver(TableTokens.FeltCenter)

    /** The linen at its darkest: the edge, under the vignette. */
    private val linenDim = TableTokens.LinenVignette.compositeOver(TableTokens.LinenEdge)

    private fun glass(alpha: Float) = dark.background.copy(alpha = alpha).compositeOver(Color.White)

    private fun table() =
        listOf(
            Check("Table, felt", "logo \"Fan\" (onBackground)", dark.onBackground, listOf(feltLit)),
            Check("Table, felt", "logo \"Deck\" (amber, 22sp black)", dark.tertiary, listOf(feltLit), large = true),
            Check("Table, felt", "empty table note", dark.onBackground, listOf(feltLit)),
            Check("Table, linen", "logo \"Fan\"", light.onBackground, listOf(linenDim, Color.White)),
            Check(
                "Table, linen",
                "logo \"Deck\" (amber, 22sp black)",
                light.tertiary,
                listOf(linenDim, Color.White),
                large = true,
            ),
            Check("Table, linen", "empty table note", light.onBackground, listOf(linenDim)),
            Check("Table, both", "random-deal toast", dark.onBackground, listOf(glass(TableSpec.NOTICE_FILL))),
            Check("Table, both", "random-deal toast hint (amber)", dark.tertiary, listOf(glass(TableSpec.NOTICE_FILL))),
            Check("Table, both", "tip", dark.onBackground, listOf(glass(TableSpec.TIP_FILL))),
            Check("Table, both", "tip, bold words (amber)", dark.tertiary, listOf(glass(TableSpec.TIP_FILL))),
        )

    private val stock = listOf(TableTokens.StockTop, TableTokens.StockMid, TableTokens.StockBottom)

    private fun cards() =
        listOf(
            Check("Table card", "name (ink)", TableTokens.CardInk, stock),
            Check("Table card", "position · country (ink 2)", TableTokens.CardInkSecondary, stock),
            Check("Table card", "wildcard tag", TableTokens.WildcardTag, listOf(TableTokens.WildcardInk)),
            Check("Table card", "badge", TableTokens.WildcardInk, listOf(TableTokens.FoilBright)),
            Check(
                "Table card",
                "initials monogram (large)",
                CardColors.MintInk,
                listOf(CardColors.PitchGreen),
                large = true,
            ),
        )

    /** The year face's green at [fraction] of the card's height (`.yf`: pitch, deep at 40%, night). */
    private fun yearGreen(fraction: Float): Color =
        if (fraction <= YEAR_MID) {
            lerp(CardColors.PitchGreen, CardColors.DeepGreen, fraction / YEAR_MID)
        } else {
            lerp(CardColors.DeepGreen, CardColors.NightGreen, (fraction - YEAR_MID) / (1 - YEAR_MID))
        }

    private fun bigCard(): List<Check> {
        val credit = Color.Black.copy(alpha = Front.CREDIT_SCRIM_ALPHA).compositeOver(Color.White)
        // The header takes the top fifth; everything else lies lower, the club's numbers from about 35%.
        val header = listOf(yearGreen(0f), yearGreen(HEADER_END))
        val body = (0..10).map { yearGreen(HEADER_END + it * (1 - HEADER_END) / 10) }
        val lower = (0..10).map { yearGreen(LOWER_START + it * (1 - LOWER_START) / 10) }
        val readable = listOf(CardColors.DeepGreen, CardColors.NightGreen)
        return listOf(
            Check("Big card, front", "name, current club (ink)", TableTokens.CardInk, stock),
            Check("Big card, front", "positions · countries, totals (green)", CardColors.PitchGreen, stock),
            Check("Big card, front", "born line, stat labels (ink 2)", TableTokens.CardInkSecondary, stock),
            Check("Big card, front", "sport tag", CardColors.MintInk, listOf(CardColors.DeepGreen)),
            Check("Big card, front", "photo credit and licence links", Color.White, listOf(credit)),
            Check("Big card, year", "year (amber, 40dp black)", TableTokens.FoilBright, header, large = true),
            Check("Big card, year", "name (pale ink)", CardColors.PaleInk, header + body),
            Check("Big card, year", "age, spell years, +n more (mint)", CardColors.MintInk, header + body),
            Check("Big card, year", "awards heading (amber)", TableTokens.FoilBright, body),
            Check("Big card, year", "award count", TableTokens.WildcardInk, listOf(TableTokens.FoilBright)),
            Check("Big card, year", "stat labels, national line (dim ink)", CardColors.DimInk, lower),
            Check("Big card, year", "club numbers (white, 22dp black)", Color.White, header + body, large = true),
            Check("Big card, large text", "year, awards heading (amber)", TableTokens.FoilBright, readable),
            Check("Big card, large text", "name, teams, awards (pale ink)", CardColors.PaleInk, readable),
            Check("Big card, large text", "age, spell lines (mint)", CardColors.MintInk, readable),
        )
    }

    private fun overlay(): List<Check> {
        // The rail and the notes lie over the dimmed table: the felt-edge scrim over a white card.
        val scrim = TableTokens.FeltEdge.copy(alpha = OverlaySpec.SCRIM_ALPHA).compositeOver(Color.White)
        val back = dark.background.copy(alpha = OverlaySpec.BACK_FILL).compositeOver(scrim)
        return listOf(
            Check("Overlay", "rail year (onSurfaceVariant)", dark.onSurfaceVariant, listOf(scrim)),
            Check("Overlay", "rail label (onSurface)", dark.onSurface, listOf(scrim)),
            Check("Overlay", "rail award label", dark.onTertiaryContainer, listOf(scrim)),
            Check("Overlay", "rail loan tag, heading (primary)", dark.primary, listOf(scrim)),
            Check("Overlay", "rail award tag, star count (amber)", dark.tertiary, listOf(scrim)),
            Check("Overlay", "selected rail row", dark.onTertiary, listOf(dark.tertiary)),
            Check("Overlay", "\"Tap a year\" note", dark.onSurfaceVariant, listOf(scrim)),
            Check("Overlay", "\"Back to today\" (amber)", dark.tertiary, listOf(back)),
            Check("Overlay", "could not load note", dark.onBackground, listOf(scrim)),
            Check("Overlay", "\"back on the table\" toast", dark.onBackground, listOf(glass(OverlaySpec.TOAST_FILL))),
        )
    }

    private fun banner(): List<Check> {
        val darkFill = dark.background.copy(alpha = InterestSpec.BANNER_FILL_DARK).compositeOver(Color.White)
        val lightFill = Color.White.copy(alpha = InterestSpec.BANNER_FILL_LIGHT).compositeOver(Color.Black)
        val darkChip = dark.primary.copy(alpha = InterestSpec.CHIP_FILL).compositeOver(darkFill)
        return listOf(
            Check("Banner, dark", "\"Dealt for you\"", dark.onSurface, listOf(darkFill)),
            Check("Banner, dark", "\"Why these?\" (primary)", dark.primary, listOf(darkFill)),
            Check("Banner, dark", "interest chip", dark.onPrimaryContainer, listOf(darkChip)),
            Check("Banner, dark", "wildcard chip", dark.onTertiaryContainer, listOf(dark.onTertiary)),
            Check("Banner, light", "\"Dealt for you\"", light.onSurface, listOf(lightFill)),
            Check("Banner, light", "\"Why these?\" (primary)", light.primary, listOf(lightFill)),
            Check("Banner, light", "interest chip on linen", light.onPrimaryContainer, listOf(light.primaryContainer)),
            Check(
                "Banner, light",
                "wildcard chip on linen",
                light.onTertiaryContainer,
                listOf(light.tertiaryContainer),
            ),
        )
    }

    private fun sheets(): List<Check> =
        listOf("light" to light, "dark" to dark).flatMap { (name, colors) ->
            val sheet = colors.onSurface.copy(alpha = PinSpec.SHEET_TINT).compositeOver(colors.surface)
            val row = colors.onSurface.copy(alpha = PinSpec.SHEET_TINT).compositeOver(sheet)
            val chip =
                if (name == "dark") {
                    colors.primary.copy(alpha = InterestSpec.CHIP_FILL).compositeOver(sheet)
                } else {
                    colors.primaryContainer
                }
            listOf(
                Check("Sheets, $name", "titles, labels, blocked note", colors.onSurface, listOf(sheet, row)),
                Check("Sheets, $name", "subtitles, details, kinds", colors.onSurfaceVariant, listOf(sheet, row)),
                Check("Sheets, $name", "text buttons (primary)", colors.primary, listOf(sheet)),
                Check("Sheets, $name", "filled buttons", colors.onPrimary, listOf(colors.primary)),
                Check("Sheets, $name", "mix chip", colors.onPrimaryContainer, listOf(chip)),
            )
        }

    private fun search(): List<Check> =
        listOf("light" to light, "dark" to dark).flatMap { (name, colors) ->
            listOf(
                Check("Search, $name", "results, headings", colors.onSurface, listOf(colors.background)),
                Check("Search, $name", "field label", colors.onSurfaceVariant, listOf(colors.background)),
            )
        }

    private fun sportAccentsAndStats(): List<Check> {
        val accentChecks =
            Sports.ALL.flatMap { id ->
                val accent = checkNotNull(sportStyle(id)).accent
                listOf(
                    Check("Sport $id", "white on badge / active tile", Color.White, listOf(accent)),
                    Check("Sport $id", "accent hero number on stock", accent, stock),
                )
            }
        return accentChecks +
            listOf(
                Check("Big card, front", "stat tile value", TableTokens.CardInk, listOf(CardColors.TileFill)),
                Check("Big card, front", "stat tile label", TableTokens.CardInkSecondary, listOf(CardColors.TileFill)),
            )
    }

    private fun sportPickerAndChips(): List<Check> =
        listOf("light" to light, "dark" to dark).flatMap { (name, colors) ->
            val chipSurface = if (name == "light") linenDim else feltLit
            listOf(
                Check("Picker, $name", "off tile label", colors.onSurfaceVariant, listOf(colors.surfaceVariant)),
                Check("Notice, $name", "banner text", colors.onPrimaryContainer, listOf(colors.primaryContainer)),
                Check("Chips, $name", "selected chip", colors.onPrimary, listOf(colors.primary)),
                Check("Chips, $name", "unselected chip", colors.onBackground, listOf(chipSurface)),
                Check(
                    "Chips, $name",
                    "unselected chip border",
                    colors.onBackground.copy(alpha = 0.7f).compositeOver(chipSurface),
                    listOf(chipSurface),
                    large = true,
                ),
            )
        }

    private fun report(checks: List<Check>): String =
        buildString {
            appendLine("| Screen | Text | Ink | Worst surface | Ratio | Needs |")
            appendLine("|---|---|---|---|---|---|")
            for (check in checks) {
                val worst = check.surfaces.minBy { contrast(check.ink, it) }
                appendLine(
                    "| ${check.screen} | ${check.text} | ${hex(check.ink)} | ${hex(worst)} | " +
                        "${String.format(Locale.ROOT, "%.2f", check.ratio)}:1 | ${check.needed}:1 |",
                )
            }
        }

    private companion object {
        const val NORMAL = 4.5
        const val LARGE = 3.0
        const val YEAR_MID = 0.4f
        const val HEADER_END = 0.2f
        const val LOWER_START = 0.35f

        fun contrast(
            a: Color,
            b: Color,
        ): Double {
            val la = a.luminance().toDouble()
            val lb = b.luminance().toDouble()
            return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
        }

        fun hex(color: Color): String {
            val rgb = color.toArgb() and 0xFFFFFF
            return "#" + rgb.toString(16).uppercase(Locale.ROOT).padStart(6, '0')
        }
    }
}
