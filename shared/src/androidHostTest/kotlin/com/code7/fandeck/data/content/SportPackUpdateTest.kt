package com.code7.fandeck.data.content

import com.code7.fandeck.data.model.SportPackRef
import com.code7.fandeck.data.wikidata.WikimediaClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/** The updater's sport pack step (task 2117, DATA_FORMAT section 3 `sport_packs`). */
class SportPackUpdateTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
    private val bundled = mutableMapOf<String, String>()
    private val source = ContentSource { path -> bundled[path] ?: throw IOException("missing $path") }
    private lateinit var cacheDir: File

    @Before
    fun setUp() {
        cacheDir = temporaryFolder.newFolder("content")
        bundled["index.json"] = fixture("index.json")
        bundled["soccer/pack.json"] = fixture("soccer/pack.json")
    }

    private fun fixture(path: String): String = checkNotNull(javaClass.getResource("/fixtures/$path")).readText()

    private fun repository() = ContentRepository(source, Path(cacheDir.path), json, Dispatchers.Unconfined)

    private fun ref(
        sport: String,
        packId: String,
        featured: Boolean,
        version: Int = 1,
    ) = SportPackRef(sport, packId, version, 1, "$sport/$packId.json", packId, featured)

    private fun packFile(
        ref: SportPackRef,
        version: Int = ref.packVersion,
    ): String {
        val template =
            json
                .parseToJsonElement(fixture("soccer/pack.json"))
                .jsonObject["athletes"]!!
                .jsonArray
                .first()
                .jsonObject
        val athlete =
            JsonObject(template + mapOf("id" to JsonPrimitive("Q1"), "sport" to JsonPrimitive(ref.sport)))
        return JsonObject(
            mapOf(
                "schema_version" to JsonPrimitive(1),
                "pack_id" to JsonPrimitive(ref.packId),
                "pack_version" to JsonPrimitive(version),
                "sport" to JsonPrimitive(ref.sport),
                "title" to JsonPrimitive(ref.title),
                "athletes" to JsonArray(listOf(athlete)),
            ),
        ).toString()
    }

    private fun indexWith(vararg refs: SportPackRef): String {
        val base = json.parseToJsonElement(fixture("index.json")).jsonObject
        val entries =
            refs.map {
                JsonObject(
                    mapOf(
                        "sport" to JsonPrimitive(it.sport),
                        "pack_id" to JsonPrimitive(it.packId),
                        "pack_version" to JsonPrimitive(it.packVersion),
                        "count" to JsonPrimitive(it.count),
                        "path" to JsonPrimitive(it.path),
                        "title" to JsonPrimitive(it.title),
                        "featured" to JsonPrimitive(it.featured),
                    ),
                )
            }
        return JsonObject(base + ("sport_packs" to JsonArray(entries))).toString()
    }

    private fun updater(
        files: Map<String, String>,
        requested: MutableList<String>,
        content: ContentRepository,
        followed: () -> Set<String>? = { null },
    ) = ContentUpdater(
        WikimediaClient(
            MockEngine { request ->
                val path = request.url.encodedPath.substringAfter("/v1/")
                requested += path
                files[path]?.let { respond(it) } ?: respond("", HttpStatusCode.NotFound)
            },
            "1.0",
            Dispatchers.Unconfined,
        ),
        content,
        json,
        "https://example.test/v1/",
        followed,
    )

    private val stars = ref("cricket", "cricket-stars", true)
    private val nba = ref("basketball", "basketball-nba", false)

    @Test
    fun `a newer featured pack downloads, a never opened league pack does not`() =
        runTest {
            val content = repository().also { it.load() }
            val requested = mutableListOf<String>()
            val files = mapOf("index.json" to indexWith(stars, nba), stars.path to packFile(stars))
            val result = updater(files, requested, content).update()
            assertEquals(listOf("cricket-stars"), result.sportPacksUpdated)
            assertEquals(listOf("index.json", "cricket/cricket-stars.json"), requested)
            assertTrue(result.indexUpdated)
            assertFalse(result.failed)
            assertEquals(setOf("cricket-stars"), content.sportPacks.value.keys)
        }

    @Test
    fun `an installed league pack is refreshed, and an unchanged one is not requested`() =
        runTest {
            val content = repository().also { it.load() }
            assertTrue(content.installSportPack(nba, packFile(nba)))
            assertTrue(content.installSportPack(stars, packFile(stars)))
            val newer = nba.copy(packVersion = 2)
            val requested = mutableListOf<String>()
            val files = mapOf("index.json" to indexWith(stars, newer), newer.path to packFile(newer))
            val result = updater(files, requested, content).update()
            assertEquals(listOf("basketball-nba"), result.sportPacksUpdated)
            assertEquals(listOf("index.json", "basketball/basketball-nba.json"), requested)
            assertEquals(2, content.sportPacks.value["basketball-nba"]?.packVersion)
        }

    @Test
    fun `an unfollowed sport is not requested`() =
        runTest {
            val content = repository().also { it.load() }
            val tennis = ref("tennis", "tennis-stars", true)
            val requested = mutableListOf<String>()
            val files =
                mapOf(
                    "index.json" to indexWith(stars, tennis),
                    stars.path to packFile(stars),
                    tennis.path to packFile(tennis),
                )
            val result = updater(files, requested, content) { setOf("tennis") }.update()
            assertEquals(listOf("tennis-stars"), result.sportPacksUpdated)
            assertFalse(requested.any { it.startsWith("cricket/") })
            assertTrue(updater(files, mutableListOf(), content) { emptySet() }.update().sportPacksUpdated.isEmpty())
        }

    @Test
    fun `a failed sport pack blocks neither the index nor the other packs`() =
        runTest {
            val content = repository().also { it.load() }
            val tennis = ref("tennis", "tennis-stars", true)
            val requested = mutableListOf<String>()
            val files = mapOf("index.json" to indexWith(stars, tennis), tennis.path to packFile(tennis))
            val result = updater(files, requested, content).update()
            assertEquals(listOf("tennis-stars"), result.sportPacksUpdated)
            assertTrue(result.indexUpdated)
            assertTrue(result.failed)
            val installedIndex = checkNotNull(content.index.value)
            assertEquals(2, installedIndex.sportPacks.size)
            // The next run retries the failed one.
            val retry = updater(files + (stars.path to packFile(stars)), mutableListOf(), content).update()
            assertEquals(listOf("cricket-stars"), retry.sportPacksUpdated)
            assertFalse(retry.failed)
        }

    @Test
    fun `a corrupt sport pack keeps the last good copy`() =
        runTest {
            val content = repository().also { it.load() }
            assertTrue(content.installSportPack(stars, packFile(stars)))
            val newer = stars.copy(packVersion = 2)
            val files = mapOf("index.json" to indexWith(newer), newer.path to "not json")
            val result = updater(files, mutableListOf(), content).update()
            assertTrue(result.failed)
            assertTrue(result.indexUpdated)
            val kept = content.sportPacks.value.getValue("cricket-stars")
            assertEquals(1, kept.packVersion)
        }
}
