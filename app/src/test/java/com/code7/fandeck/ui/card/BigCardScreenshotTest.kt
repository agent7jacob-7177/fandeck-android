package com.code7.fandeck.ui.card

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePainter
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Award
import com.code7.fandeck.data.model.CareerStats
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.PhotoFocus
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.domain.yearFace
import com.code7.fandeck.ui.A11yChecks.talkBackWalk
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.code7.fandeck.ui.theme.TableTokens
import com.code7.fandeck.ui.theme.tableGradient
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.ui.text.intl.Locale as ComposeLocale

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class BigCardScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val json = Json { ignoreUnknownKeys = true }
    private val sports = json.decodeFromString<ContentIndex>(fixture("index.json")).sports
    private val multiSportIndex =
        json.decodeFromString<ContentIndex>(fixture("multi_sport/index_example.json")).sports
    private val sportAthletes: List<Athlete> =
        listOf("cricket", "basketball", "tennis", "baseball", "american_football")
            .map { athleteFixture("multi_sport/$it.json") } +
            json.decodeFromString<List<Athlete>>(fixture("multi_sport/card_athletes.json"))
    private val messi = athlete("Q615")
    private val lebron = athlete("Q36159")

    @Test
    fun messiFrontLight() = golden("messi_front_light", darkTheme = false) { Card(messi, null) }

    /** A photo with a focus low in the picture: the crop follows it (task 2116). */
    @Test
    fun focusFrontLight() =
        golden("focus_front_light", darkTheme = false) {
            Card(messi.copy(photo = checkNotNull(messi.photo).copy(focus = PhotoFocus(0.5f, 0.85f))), null)
        }

    @Test
    fun messiFrontDark() = golden("messi_front_dark", darkTheme = true) { Card(messi, null) }

    /** Task 1254: the all-competitions line under the note, read as one by a screen reader. */
    @Test
    fun allCompetitionsFrontLight() {
        golden("all_competitions_front_light", darkTheme = false) {
            Card(messi.copy(allCompetitions = AllCompetitionsFixture.messi), null)
        }
        composeTestRule.onNodeWithContentDescription(AllCompetitionsFixture.MESSI_DESCRIPTION).assertIsDisplayed()
    }

    @Test
    fun messi2009Light() = golden("messi_2009_light", darkTheme = false) { Card(messi, 2009) }

    @Test
    fun messi2009Dark() = golden("messi_2009_dark", darkTheme = true) { Card(messi, 2009) }

    @Test
    fun lebronFrontLight() = golden("lebron_front_light", darkTheme = false) { Card(lebron, null) }

    @Test
    fun lebronFrontDark() = golden("lebron_front_dark", darkTheme = true) { Card(lebron, null) }

    @Test
    fun lebron2009Dark() = golden("lebron_2009_dark", darkTheme = true) { Card(lebron, 2009) }

    @Test
    fun noPhotoLight() = golden("no_photo_light", darkTheme = false) { Card(messi.copy(photo = null), null) }

    /** Two-line name, positions and born line: the photo shrinks and the current club stays on the card. */
    @Test
    fun longTextLight() =
        golden("long_text_light", darkTheme = false) {
            Card(
                messi.copy(
                    name = "Maximiliano Alexander Featherstonehaugh",
                    positions = listOf("attacking midfielder", "second striker", "wing half"),
                    birthPlace = "San Fernando del Valle de Catamarca",
                ),
                null,
            )
        }

    /** The ten approved cards of `docs/design/multi-sport/cards.json`: the numbers come from the card profiles. */
    @Test
    fun cricketBatterFront() = sportGolden("kohli", "Q213854")

    @Test
    fun cricketBowlerFront() = sportGolden("bumrah", "Q16227998")

    @Test
    fun basketballNbaFront() = sportGolden("lebron_nba", "Q36159")

    @Test
    fun basketballWnbaFront() = sportGolden("wilson_wnba", "Q21623331")

    @Test
    fun tennisMenFront() = sportGolden("alcaraz", "Q85518537")

    /** Tennis has no clubs: the year face names the honours of the year (task 2041). */
    @Test
    fun tennisYearFace() {
        val player =
            sportAthlete("Q85518537").copy(
                awards = listOf(Award("French Open", PartialDate("2024")), Award("Wimbledon", PartialDate("2024"))),
            )
        golden("alcaraz_2024_light", darkTheme = false) { Card(player, 2024, multiSportIndex) }
    }

    @Test
    fun tennisWomenFront() = sportGolden("swiatek", "Q26840238")

    @Test
    fun baseballHitterFront() = sportGolden("judge", "Q16234676")

    @Test
    fun baseballPitcherFront() = sportGolden("yamamoto", "Q30935992")

    @Test
    fun footballQuarterbackFront() = sportGolden("mahomes", "Q19667998")

    @Test
    fun footballDefenderFront() = sportGolden("garrett", "Q18207047")

    /** A number the athlete does not have is left out, never guessed: Judge without his average and RBI. */
    @Test
    fun missingNumbersAreLeftOut() {
        val judge = sportAthlete("Q16234676")
        val partial =
            judge.copy(
                careerStats =
                    judge.careerStats.map { block ->
                        block.copy(stats = block.stats - setOf("batting_average", "rbi"))
                    },
            )
        golden("missing_numbers_light", darkTheme = false) { Card(partial, null, multiSportIndex) }
        composeTestRule.onNodeWithContentDescription("Home runs: 386").assertExists()
        composeTestRule.onNodeWithContentDescription("Batting average", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("RBI", substring = true).assertDoesNotExist()
    }

    /** Soccer has no card profile: its goals and appearances stay as they are. */
    @Test
    fun soccerKeepsItsCareerTotals() {
        composeTestRule.setContent { BigCard(messi, sport(messi), null) }
        composeTestRule.onNodeWithText("League and country only · cup games not counted").assertExists()
    }

    @Test
    fun aSplitNumberIsReadAsOne() {
        val kohli = sportAthlete("Q213854")
        composeTestRule.setContent { BigCard(kohli, multiSportIndex.first { it.id == kohli.sport }, null) }
        composeTestRule
            .onNodeWithContentDescription("Runs: 28,867 · Test 9,230 · ODI 15,449 · T20I 4,188")
            .assertExists()
    }

    @Test
    fun tennisRankingShowsAndIsReadAsOne() {
        val alcaraz = sportAthlete("Q85518537")
        composeTestRule.setContent { BigCard(alcaraz, multiSportIndex.first { it.id == alcaraz.sport }, null) }
        composeTestRule.onNodeWithText("World No. 3").assertIsDisplayed()
        composeTestRule.onNodeWithText("9 Nov 2026").assertIsDisplayed()
        composeTestRule.onNodeWithText("Singles · 14 Dec 2026").assertIsDisplayed()
        val stops = composeTestRule.talkBackWalk()
        val rankingStop = stops.single { it.text.contains("World No. 3") }
        assertEquals("World No. 3, 9 Nov 2026", rankingStop.text)
    }

    @Test
    fun tennisWithoutRankingShowsCoversAlone() {
        val alcaraz = sportAthlete("Q85518537")
        val retired = alcaraz.copy(careerStats = alcaraz.careerStats.filter { it.scope != "Ranking" })
        assertNull(currentRanking(retired))
        composeTestRule.setContent { BigCard(retired, multiSportIndex.first { it.id == retired.sport }, null) }
        composeTestRule.onNodeWithText("World No.", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Singles · 14 Dec 2026").assertIsDisplayed()
    }

    @Test
    fun clubAthleteWithCareerStatsShowsNoRanking() {
        val kohli = sportAthlete("Q213854")
        val withRankingBlock =
            kohli.copy(
                careerStats =
                    kohli.careerStats +
                        CareerStats(
                            scope = "Ranking",
                            stats = mapOf("current_ranking" to "1"),
                            asOf = PartialDate("2026-11-09"),
                        ),
            )
        assertNull(currentRanking(kohli))
        assertNull(currentRanking(withRankingBlock))
        composeTestRule.setContent {
            BigCard(withRankingBlock, multiSportIndex.first { it.id == withRankingBlock.sport }, null)
        }
        composeTestRule.onNodeWithText("World No.", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Now · Royal Challengers Bengaluru").assertIsDisplayed()
    }

    @Test
    fun flipTurnsToTheYearAndBack() = flips(reduceMotion = false)

    @Test
    fun reduceMotionCrossfadesToTheYearAndBack() = flips(reduceMotion = true)

    private fun flips(reduceMotion: Boolean) {
        var year by mutableStateOf<Int?>(null)
        composeTestRule.setContent { BigCard(messi, sport(messi), year, reduceMotion = reduceMotion) }
        composeTestRule.onNodeWithText("League and country only · cup games not counted").assertExists()
        year = 2009
        composeTestRule.onNodeWithText("turned 22 that year").assertExists()
        composeTestRule.onNodeWithText("League and country only · cup games not counted").assertDoesNotExist()
        composeTestRule.onNodeWithText("+10 more").assertExists()
        year = null
        composeTestRule.onNodeWithText("League and country only · cup games not counted").assertExists()
        composeTestRule.onNodeWithText("turned 22 that year").assertDoesNotExist()
    }

    @Test
    fun creditOpensTheFilePageAndTheLicence() {
        val opened = mutableListOf<String>()
        val handler =
            object : UriHandler {
                override fun openUri(uri: String) {
                    opened += uri
                }
            }
        composeTestRule.setContent {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                PhotoLoads { BigCard(messi, sport(messi), null) }
            }
        }
        composeTestRule
            .onNode(hasText("Photo: Bryan Berlin") and hasClickAction())
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule
            .onNode(hasText("CC BY-SA 4.0") and hasClickAction())
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        val photo = checkNotNull(messi.photo)
        assertEquals(listOf(photo.pageUrl, checkNotNull(photo.licenceUrl)), opened)
    }

    /** Over the initials (still loading, or the photo failed) the credit would credit nothing (task 291). */
    @OptIn(ExperimentalCoilApi::class)
    @Test
    fun theCreditShowsOnlyOnceThePhotoHasLoaded() {
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides
                    object : AsyncImagePreviewHandler {
                        override suspend fun handle(
                            imageLoader: ImageLoader,
                            request: ImageRequest,
                        ) = AsyncImagePainter.State.Error(
                            null,
                            ErrorResult(null, request, IllegalStateException("403")),
                        )
                    },
            ) {
                BigCard(messi, sport(messi), null)
            }
        }
        composeTestRule.onNodeWithText("Photo: Bryan Berlin").assertDoesNotExist()
        composeTestRule.onNodeWithText("CC BY-SA 4.0").assertDoesNotExist()
    }

    @Test
    fun theCreditShowsWithTheLoadedPhoto() {
        composeTestRule.setContent { PhotoLoads { BigCard(messi, sport(messi), null) } }
        composeTestRule.onNodeWithText("Photo: Bryan Berlin").assertExists()
    }

    /** Coil's preview path: the photo "loads" at once from a drawn bitmap, with no network. */
    @OptIn(ExperimentalCoilApi::class)
    @Composable
    private fun PhotoLoads(content: @Composable () -> Unit) {
        val image = remember { testPhoto().asImage() }
        CompositionLocalProvider(
            LocalInspectionMode provides true,
            LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            content = content,
        )
    }

    /** A licence with no link (a public domain mark, say) is plain text. */
    @Test
    fun aLicenceWithNoLinkIsNotALink() {
        val photo = checkNotNull(messi.photo).copy(licenceUrl = null)
        composeTestRule.setContent { PhotoLoads { BigCard(messi.copy(photo = photo), sport(messi), null) } }
        composeTestRule.onNode(hasText("CC BY-SA 4.0") and hasClickAction()).assertDoesNotExist()
        composeTestRule.onNodeWithText("CC BY-SA 4.0").assertExists()
    }

    @Test
    fun moreAwardsShowsThemAllAndBack() {
        composeTestRule.setContent { BigCard(messi, sport(messi), 2009, reduceMotion = true) }
        composeTestRule.onNodeWithText("Show fewer").assertDoesNotExist()
        composeTestRule.onNodeWithText("+10 more").performClick()
        val face = yearFace(messi, sport(messi), 2009)
        face.awards.forEach { composeTestRule.onNodeWithText(it.name, useUnmergedTree = true).assertExists() }
        // Ten awards fill the card: the list scrolls to "Show fewer".
        composeTestRule.onNodeWithText("Show fewer").performScrollTo().performClick()
        composeTestRule.onNodeWithText("+10 more").assertExists()
    }

    @Test
    fun aLinkWithNoAppToOpenItDoesNotCrash() {
        val handler =
            object : UriHandler {
                override fun openUri(uri: String): Unit = throw IllegalArgumentException("no activity")
            }
        composeTestRule.setContent {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                PhotoLoads { BigCard(messi, sport(messi), null) }
            }
        }
        composeTestRule.onAllNodes(hasClickAction()).onFirst().performClick()
        composeTestRule.onNodeWithText("League and country only · cup games not counted").assertExists()
    }

    @Test
    fun noBirthDateClaimsNoAge() {
        composeTestRule.setContent { BigCard(messi.copy(birthDate = null), sport(messi), 2009) }
        composeTestRule.onNodeWithText("turned", substring = true).assertDoesNotExist()
    }

    @Test
    fun currentClubIsTheLatestOpenClubSpell() {
        assertEquals("Inter Miami CF", currentClub(messi)?.teamName)
        val loan = TeamSpell("Q1", "Loan Club", TeamKind.CLUB, start = PartialDate("2025"), loan = true)
        assertEquals("Loan Club", currentClub(messi.copy(teams = messi.teams + loan))?.teamName)
        assertNull(currentClub(messi.copy(deathDate = PartialDate("2030"))))
        assertNull(currentClub(messi.copy(teams = emptyList())))
    }

    @Test
    fun datesKeepTheirPrecision() {
        assertEquals("24 Jun 1987", formatDate(PartialDate("1987-06-24"), ComposeLocale("en-GB")))
        assertEquals("Jun 1987", formatDate(PartialDate("1987-06"), ComposeLocale("en-GB")))
        assertEquals("1987", formatDate(PartialDate("1987"), ComposeLocale("en-GB")))
        assertEquals("1987-02-31", formatDate(PartialDate("1987-02-31"), ComposeLocale("en-GB")))
    }

    @Test
    fun sportBadgeShowsForEveryKnownSportAndExposesLongName() {
        val cases =
            listOf(
                Triple(messi, "SOCCER", "Soccer"),
                Triple(athleteFixture("multi_sport/cricket.json"), "CRICKET", "Cricket"),
                Triple(lebron, "BASKETBALL", "Basketball"),
                Triple(athleteFixture("multi_sport/tennis.json"), "TENNIS", "Tennis"),
                Triple(athleteFixture("multi_sport/baseball.json"), "BASEBALL", "Baseball"),
                Triple(athleteFixture("multi_sport/american_football.json"), "FOOTBALL", "American football"),
            )
        var current by mutableStateOf(cases.first().first)
        composeTestRule.setContent { PhotoLoads { BigCard(current, sportOrNull(current), null) } }
        for ((player, badgeText, contentDesc) in cases) {
            current = player
            composeTestRule.onNodeWithText(badgeText, useUnmergedTree = true).assertIsDisplayed()
            composeTestRule.onNodeWithContentDescription(contentDesc).assertIsDisplayed()
        }
    }

    @Test
    fun unknownSportShowsNoBadge() {
        val otherSport = SportConfig(id = "other", name = "Other", positionLabel = "Position")
        var current by mutableStateOf(messi.copy(sport = "other"))
        composeTestRule.setContent { PhotoLoads { BigCard(current, otherSport, null) } }
        composeTestRule.onNodeWithText("OTHER", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Other").assertDoesNotExist()
        current = messi.copy(sport = "unknown", photo = null)
        composeTestRule.onNodeWithText("UNKNOWN", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Unknown").assertDoesNotExist()
    }

    private fun fixture(path: String): String =
        checkNotNull(javaClass.classLoader?.getResource("fixtures/$path")).readText()

    private fun athleteFixture(path: String): Athlete = json.decodeFromString(fixture(path))

    private fun athlete(id: String): Athlete = athleteFixture("expected/athlete_$id.json")

    private fun sportAthlete(id: String): Athlete = sportAthletes.first { it.id == id }

    private fun sportGolden(
        name: String,
        id: String,
    ) {
        val player = sportAthlete(id)
        golden("${name}_front_light", darkTheme = false) { Card(player, null, multiSportIndex) }
    }

    private fun sport(athlete: Athlete) = sports.first { it.id == athlete.sport }

    private fun sportOrNull(athlete: Athlete) = sports.firstOrNull { it.id == athlete.sport }

    @Composable
    private fun Card(
        athlete: Athlete,
        year: Int?,
        configs: List<SportConfig> = sports,
    ) = BigCard(athlete, configs.first { it.id == athlete.sport }, year, reduceMotion = false)

    /** A stand-in photo in three bands, so the golden shows the crop. Nothing is fetched. */
    private fun testPhoto(): Bitmap {
        val bitmap = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint()
        listOf(android.graphics.Color.RED, android.graphics.Color.GRAY, android.graphics.Color.BLUE)
            .forEachIndexed { band, color ->
                paint.color = color
                canvas.drawRect(0f, band * 100f, 200f, (band + 1) * 100f, paint)
            }
        return bitmap
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun golden(
        name: String,
        darkTheme: Boolean,
        card: @Composable () -> Unit,
    ) {
        val image = testPhoto().asImage()
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { image },
            ) {
                FanDeckTheme(darkTheme = darkTheme) {
                    Box(
                        Modifier
                            .testTag("table")
                            .tableGradient(TableTokens.surface(darkTheme))
                            .padding(24.dp),
                    ) {
                        card()
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("table").captureRoboImage("src/test/screenshots/big_card_$name.png")
    }
}
