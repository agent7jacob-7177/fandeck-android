package com.code7.fandeck.data.stats

import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.content.ContentSource
import com.code7.fandeck.data.content.athletes
import com.code7.fandeck.data.content.packAthlete
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.wikidata.WikimediaClient
import com.code7.fandeck.domain.careerTotals
import com.code7.fandeck.ui.about.AboutLinks
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemTemporaryDirectory
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

/** Fetch, store and merge together, on the real repository and HTTP client. */
class StatsUpdaterTest {
    private val cache = Path(SystemTemporaryDirectory, "stats-test-${Random.nextLong().toULong()}")
    private val requests = mutableListOf<HttpRequestData>()
    private var answer: MockRequestHandleScope.() -> io.ktor.client.request.HttpResponseData = { respond("") }

    private val bundled =
        ContentSource { path ->
            when (path) {
                "index.json" -> INDEX
                "soccer/pack.json" -> pack(StatsFixtures.MBAPPE_PACK)
                "soccer/extra.json" -> pack(StatsFixtures.HAKIMI_PACK, id = "extra")
                else -> throw IOException("not bundled: $path")
            }
        }

    private fun pack(
        athlete: String,
        id: String? = null,
        version: Int = 1,
    ): String {
        val packId = id?.let { "\"pack_id\":\"$it\"," }.orEmpty()
        return """{"pack_version":$version,$packId"sport":"soccer","athletes":[$athlete]}"""
    }

    private suspend fun repository() =
        ContentRepository(bundled, cache, StatsFixtures.json, Dispatchers.Unconfined).also { it.load() }

    private fun updater(content: ContentRepository): StatsUpdater {
        val config =
            MockEngineConfig().apply {
                dispatcher = Dispatchers.Unconfined
                addHandler { request ->
                    requests += request
                    answer()
                }
            }
        val client = WikimediaClient(MockEngine(config), "1.0", Dispatchers.Unconfined, delayFn = {})
        return StatsUpdater(client, content)
    }

    private fun serve(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
        etag: String? = null,
        cacheControl: String? = "public, max-age=14400, s-maxage=600",
    ) {
        val headers =
            listOfNotNull(
                etag?.let { HttpHeaders.ETag to listOf(it) },
                cacheControl?.let { HttpHeaders.CacheControl to listOf(it) },
            )
        answer = { respond(body, status, headersOf(*headers.toTypedArray())) }
    }

    private fun sentEtag() = requests.last().headers[HttpHeaders.IfNoneMatch]

    /** The generator's file with the two players' blocks [goals] higher and a later revision. */
    private fun newerFile(goals: Int): String {
        var text = StatsFixtures.STATS_TEXT
        listOf(StatsFixtures.mbappe(), StatsFixtures.hakimi()).forEach { athlete ->
            val block = checkNotNull(athlete.allCompetitions)
            val revid = checkNotNull(block.revid)
            val line = text.lines().single { it.startsWith("\"${athlete.id}\"") }
            val changed =
                line
                    .replace("\"revid\":$revid", "\"revid\":${revid + 1}")
                    .replace(
                        "\"all_competitions\":{\"goals\":${block.goals},",
                        "\"all_competitions\":{\"goals\":${block.goals + goals},",
                    )
            text = text.replace(line, changed)
        }
        return text
    }

    private fun goals(athlete: Athlete?) =
        careerTotals(checkNotNull(athlete), StatsFixtures.soccer).single { it.key.key == "goals" }.total

    private val packGoals = goals(StatsFixtures.mbappe())

    @Test
    fun aNewFileReachesEveryReader() =
        runTest {
            val content = repository()
            val updater = updater(content)
            serve(newerFile(2), etag = "W/\"abc\"")

            assertEquals(StatsFetch.NewFile(4.hours), updater.fetch())

            val url = requests.single().url
            assertEquals("https", url.protocol.name)
            assertEquals(Url(AboutLinks.PRIVACY).host, url.host)
            assertEquals("/fandeck/stats.json", url.encodedPath)
            assertNull(sentEtag())
            val key = StatsFixtures.MBAPPE
            assertEquals(packGoals + 2, goals(content.featured(key)))
            assertEquals(packGoals + 2, goals(content.packAthlete(key)))
            assertEquals(packGoals + 2, goals(content.athletes().single { it.id == key }))
            assertEquals(
                packGoals + 2,
                goals(
                    content.packs.value
                        .getValue("soccer")
                        .athletes
                        .single(),
                ),
            )
            assertEquals(
                goals(StatsFixtures.hakimi()) + 2,
                goals(
                    content.extraPacks.value
                        .getValue("extra")
                        .athletes
                        .single(),
                ),
            )
        }

    @Test
    fun theEtagGoesBackAsReceivedAndA304KeepsTheFile() =
        runTest {
            val content = repository()
            val updater = updater(content)
            serve(newerFile(2), etag = "W/\"abc\"")
            updater.fetch()
            serve("", HttpStatusCode.NotModified, cacheControl = "max-age=7200")

            assertEquals(StatsFetch.NotModified(2.hours), updater.fetch())

            assertEquals("W/\"abc\"", sentEtag())
            assertEquals(packGoals + 2, goals(content.packAthlete(StatsFixtures.MBAPPE)))
        }

    @Test
    fun theStoredFileAndItsEtagAreLoadedAtStart() =
        runTest {
            serve(newerFile(2), etag = "\"one\"")
            updater(repository()).fetch()

            val restarted = repository()

            assertEquals("\"one\"", restarted.statsEtag)
            assertEquals(packGoals + 2, goals(restarted.packAthlete(StatsFixtures.MBAPPE)))
            serve("", HttpStatusCode.NotModified)
            updater(restarted).fetch()
            assertEquals("\"one\"", sentEtag())
        }

    @Test
    fun aBadAnswerKeepsTheLastGoodFileAndItsEtag() =
        runTest {
            val content = repository()
            val updater = updater(content)
            serve(newerFile(2), etag = "\"good\"")
            updater.fetch()
            val good = content.stats.value
            val broken = newerFile(5).dropLast(40)
            val unknown = newerFile(5).replaceFirst("{\"v\":1", "{\"v\":2")
            // Parses as JSON and in part as the file: one player's spell has no team.
            val partly = newerFile(5).replaceFirst("\"i\":", "\"x\":")
            val answers =
                listOf(
                    { serve(broken, etag = "\"bad\"") },
                    { serve(unknown, etag = "\"bad\"") },
                    { serve(partly, etag = "\"bad\"") },
                    { serve("{\"v\":1}", etag = "\"bad\"") },
                    { serve("", HttpStatusCode.NotFound) },
                    { serve("oops", HttpStatusCode.InternalServerError) },
                    { answer = { throw IOException("offline") } },
                )

            answers.forEach { arrange ->
                arrange()
                assertIs<StatsFetch.Failed>(updater.fetch())
                serve("", HttpStatusCode.NotModified)
                updater.fetch()
                assertEquals("\"good\"", sentEtag())
                assertEquals(good, content.stats.value)
                assertEquals(packGoals + 2, goals(content.packAthlete(StatsFixtures.MBAPPE)))
            }
            val restarted = repository()
            assertEquals("\"good\"", restarted.statsEtag)
            assertEquals(good, restarted.stats.value)
        }

    @Test
    fun unknownKeysAreIgnored() =
        runTest {
            val content = repository()
            serve(newerFile(2).replaceFirst("{\"v\":1", "{\"later\":{\"a\":[1]},\"v\":1"))

            assertIs<StatsFetch.NewFile>(updater(content).fetch())
        }

    @Test
    fun maxAgeIsTheNextCheckWithinTwoAndTwentyFourHours() =
        runTest {
            val updater = updater(repository())
            val expected =
                mapOf(
                    null to 2.hours,
                    "no-cache" to 2.hours,
                    "s-maxage=50000" to 2.hours,
                    "max-age=60" to 2.hours,
                    "public, max-age=18000" to 5.hours,
                    "max-age=999999" to 24.hours,
                )

            expected.forEach { (header, next) ->
                serve(newerFile(1), cacheControl = header)
                assertEquals(next, updater.fetch().nextCheck, "$header")
            }
        }

    @Test
    fun aLaterFileWithoutAPlayerGivesThePackBack() =
        runTest {
            val content = repository()
            val updater = updater(content)
            serve(newerFile(2))
            updater.fetch()
            val without =
                newerFile(2).lines().filterNot { it.startsWith("\"${StatsFixtures.MBAPPE}\"") }.joinToString("\n")
            serve(without)

            assertIs<StatsFetch.NewFile>(updater.fetch())

            assertEquals(StatsFixtures.mbappe(), content.packAthlete(StatsFixtures.MBAPPE))
        }

    @Test
    fun aPackInstalledAfterTheFileIsMergedToo() =
        runTest {
            val content = repository()
            serve(newerFile(2))
            updater(content).fetch()

            assertTrue(content.installPack("soccer", pack(StatsFixtures.MBAPPE_PACK, version = 2)))

            val installed = content.packs.value.getValue("soccer")
            assertEquals(2, installed.packVersion)
            assertEquals(packGoals + 2, goals(installed.athletes.single()))
            // The pack itself holds a newer revision again: it wins over the stored file.
            val revid = checkNotNull(StatsFixtures.mbappe().allCompetitions?.revid)
            val corrected = StatsFixtures.MBAPPE_PACK.replace("\"revid\":$revid", "\"revid\":${revid + 2}")
            assertTrue(content.installPack("soccer", pack(corrected, version = 3)))
            assertEquals(packGoals, goals(content.packAthlete(StatsFixtures.MBAPPE)))
            assertTrue(checkNotNull(content.packAthlete(StatsFixtures.MBAPPE)).teams.any { it.kind == TeamKind.YOUTH })
        }

    private companion object {
        const val INDEX =
            """{"sports":[],"packs":[{"sport":"soccer","pack_version":1,"count":1,"path":"soccer/pack.json"}],
            "extra_packs":[{"sport":"soccer","pack_id":"extra","pack_version":1,"count":1,"bundled":true,
            "path":"soccer/extra.json","title":"Extra"}]}"""
    }
}
