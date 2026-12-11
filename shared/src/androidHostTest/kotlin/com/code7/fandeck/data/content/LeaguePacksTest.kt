package com.code7.fandeck.data.content

import com.code7.fandeck.data.model.ClubDeckRef
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.settings.DeckChoice
import com.code7.fandeck.data.wikidata.WikimediaClient
import com.code7.fandeck.domain.table.Decks
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

/** League packs beside World Cup 2026, and the Champions League club deck over them (task 819). */
class LeaguePacksTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val json = Json { ignoreUnknownKeys = true }

    private fun fixture(path: String): String = checkNotNull(javaClass.getResource("/fixtures/$path")).readText()

    private val bundled =
        ContentSource { path ->
            if (path == "index.json" || path == "soccer/pack.json") fixture(path) else throw IOException(path)
        }

    /** A repository after one update run against the published league index and packs. */
    private suspend fun updated(cache: String): ContentRepository {
        val content = ContentRepository(bundled, Path(cache), json, Dispatchers.Unconfined).also { it.load() }
        val engine =
            MockEngine { request ->
                val path = request.url.encodedPath.substringAfter("/v1/")
                val file = if (path == "index.json") "leagues/index.json" else path
                javaClass.getResource("/fixtures/$file")?.let { respond(it.readText()) }
                    ?: respond("", HttpStatusCode.NotFound)
            }
        val client = WikimediaClient(engine, "1.0", Dispatchers.Unconfined)
        val result = ContentUpdater(client, content, json, "https://example.test/v1/").update()
        assertFalse(result.failed)
        return content
    }

    private fun ContentRepository.decks() = Decks.available(extraPacks.value, index.value?.clubDecks.orEmpty())

    @Test
    fun `league packs install beside World Cup 2026 with each QID once, and again offline`() =
        runTest {
            val cache = temporaryFolder.newFolder().path
            val packs = setOf("soccer-wc2026", "soccer-epl", "soccer-laliga", "soccer-ucl-extra")
            assertEquals(packs, updated(cache).extraPacks.value.keys)

            val offline = ContentRepository(bundled, Path(cache), json, Dispatchers.Unconfined).also { it.load() }
            assertEquals(packs, offline.extraPacks.value.keys)
            val merged = offline.athletes()
            assertEquals(10, merged.size)
            assertEquals(10, merged.map { it.id }.toSet().size)
            val featured = offline.packs.value.values
            val champions = Decks.pool(DeckChoice("soccer-ucl"), featured, offline.decks())
            assertEquals(4, champions.size)
        }

    @Test
    fun `the Champions League deck holds the listed clubs' players from every pack, once each`() =
        runTest {
            val content = updated(temporaryFolder.newFolder().path)
            val decks = content.decks()
            val featured = content.packs.value.values
            val pool = Decks.pool(DeckChoice("soccer-ucl"), featured, decks)
            assertEquals(listOf("Q22279773", "Q615", "Q21621995", "Q900003"), pool.map { it.id })
            // Messi is featured too: the reviewed card stands in.
            assertTrue(pool.single { it.id == "Q615" }.reviewed)
            val team = Decks.pool(DeckChoice("soccer-ucl", "Real Madrid"), featured, decks)
            assertEquals(listOf("Q21621995"), team.map { it.id })

            val options = checkNotNull(Decks.options(DeckChoice("soccer-ucl"), decks))
            assertEquals(
                listOf("soccer-epl", "soccer-laliga", "soccer-ucl", "soccer-ucl-extra", "soccer-wc2026"),
                options.packs.map { it.packId },
            )
            // Inter Milan has no installed athlete, so it is not offered as a team.
            val champions = options.packs.single { it.packId == "soccer-ucl" }
            assertEquals(listOf("Arsenal", "Barcelona", "Celtic", "Real Madrid"), champions.teams)
            assertEquals(DeckChoice("soccer-ucl"), options.current)
        }

    @Test
    fun `a club deck is left out with no players, a taken id, another sport or an unusable entry`() =
        runTest {
            val content = updated(temporaryFolder.newFolder().path)
            val extras = content.extraPacks.value
            val good =
                content.index.value!!
                    .clubDecks
                    .single()
            for (bad in listOf(
                good.copy(clubs = listOf("Inter Milan")),
                good.copy(clubs = emptyList()),
                good.copy(sport = "cricket"),
                good.copy(deckId = "soccer-epl"),
                good.copy(deckId = "../x"),
                good.copy(title = " "),
            )) {
                val decks = Decks.available(extras, listOf(bad))
                assertEquals(bad.toString(), extras.keys, decks.keys)
                assertEquals(bad.toString(), "Premier League", decks.getValue("soccer-epl").title)
            }
            assertEquals(emptyMap<String, Any>(), Decks.available(emptyMap(), listOf(good)))
        }

    @Test
    fun `an index without club_decks has none`() {
        assertEquals(emptyList<ClubDeckRef>(), json.decodeFromString<ContentIndex>(fixture("index.json")).clubDecks)
    }
}
