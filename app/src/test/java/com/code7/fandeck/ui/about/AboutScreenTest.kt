package com.code7.fandeck.ui.about

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.code7.fandeck.ui.A11yChecks.assertNamedTargets
import com.code7.fandeck.ui.A11yChecks.assertReadsInOrder
import com.code7.fandeck.ui.A11yChecks.record
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * About & credits (tasks 917, 918) on the CI emulator's screen (320x640 mdpi): goldens, links and
 * the TalkBack walk.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [32], qualifiers = "w320dp-h640dp-mdpi")
class AboutScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val opened = mutableListOf<String>()
    private var backs = 0

    private fun show(darkTheme: Boolean = false) {
        val handler =
            object : UriHandler {
                override fun openUri(uri: String) {
                    opened += uri
                }
            }
        rule.setContent {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                FanDeckTheme(darkTheme = darkTheme) { AboutScreen(versionName = "1.2.3", onBack = { backs++ }) }
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun light() {
        show()
        rule.onRoot().captureRoboImage("src/test/screenshots/about_light.png")
    }

    @Test
    fun dark() {
        show(darkTheme = true)
        rule.onRoot().captureRoboImage("src/test/screenshots/about_dark.png")
    }

    @Test
    @Config(fontScale = 2f)
    fun fontScale2() {
        show()
        rule.onRoot().captureRoboImage("src/test/screenshots/about_font2.png")
        // Large text only scrolls: the notice is still reachable.
        rule.onNodeWithTag("about-not-affiliated").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun showsVersionSourcesAndTheNotice() {
        show()
        rule.onNodeWithTag("about-version").assertIsDisplayed()
        rule.onNodeWithText("Version 1.2.3").assertIsDisplayed()
        for (text in listOf("Wikidata", "Wikipedia", "Wikimedia Commons")) {
            rule
                .onAllNodes(hasText(text))
                .onFirst()
                .performScrollTo()
                .assertIsDisplayed()
        }
        rule.onNodeWithTag("about-not-affiliated").performScrollTo()
        rule.onNodeWithText(NOTICE).assertIsDisplayed()
    }

    @Test
    fun showsDedication() {
        show()
        rule.onNodeWithText("For my son, who always knows the stats.").assertIsDisplayed()
    }

    @Test
    fun linksOpenInTheBrowser() {
        show()
        for (label in listOf(
            "Wikidata licence: CC0 1.0",
            "Wikipedia licence: CC BY-SA 4.0",
            "Wikimedia Commons website",
            "Privacy policy",
            "Contact: support@agent7jacob.com",
        )) {
            rule
                .onNode(
                    hasText(label) and
                        androidx.compose.ui.test
                            .hasClickAction(),
                ).performScrollTo()
                .performClick()
        }
        assertEquals(
            listOf(
                AboutLinks.WIKIDATA,
                AboutLinks.WIKIPEDIA,
                AboutLinks.COMMONS,
                "https://agent7jacob.com/privacy/fandeck",
                "mailto:support@agent7jacob.com",
            ),
            opened,
        )
    }

    @Test
    fun backButtonGoesBack() {
        show()
        rule.onNodeWithTag("about-back-button").performClick()
        assertEquals(1, backs)
    }

    @Test
    fun talkBackWalk() {
        show()
        val walk = rule.assertNamedTargets().record("about")
        walk.assertReadsInOrder(
            "About & credits",
            "FanDeck",
            "Version 1.2.3",
            "For my son, who always knows the stats.",
            "Data sources",
            "Wikidata",
        )
    }

    private companion object {
        const val NOTICE =
            "FanDeck is an independent fan app. It is not affiliated with, endorsed or sponsored by FIFA, UEFA, " +
                "the Premier League, LaLiga, the Bundesliga, MLS or any club or player. " +
                "Names are used only to describe the content."
    }
}
