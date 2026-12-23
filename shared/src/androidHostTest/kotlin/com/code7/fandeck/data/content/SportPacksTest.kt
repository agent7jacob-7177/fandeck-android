package com.code7.fandeck.data.content

import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.SportPackRef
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/** Sport packs in the repository (task 2035, DATA_FORMAT section 3 `sport_packs`, section 4b). */
class SportPacksTest {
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
        packId: String,
        featured: Boolean,
        version: Int = 1,
        sport: String = "cricket",
    ) = SportPackRef(sport, packId, version, 2, "$sport/$packId.json", packId, featured)

    /** A sport pack file whose athletes are the soccer fixture's, retagged with [ids] and [sport]. */
    private fun packFile(
        packId: String,
        ids: List<String>,
        version: Int = 1,
        sport: String = "cricket",
    ): String {
        val template =
            json
                .parseToJsonElement(fixture("soccer/pack.json"))
                .jsonObject["athletes"]!!
                .jsonArray
                .first()
                .jsonObject
        val athletes =
            ids.map { id ->
                JsonObject(template + mapOf("id" to JsonPrimitive(id), "sport" to JsonPrimitive(sport)))
            }
        return JsonObject(
            mapOf(
                "schema_version" to JsonPrimitive(1),
                "pack_id" to JsonPrimitive(packId),
                "pack_version" to JsonPrimitive(version),
                "sport" to JsonPrimitive(sport),
                "title" to JsonPrimitive(packId),
                "athletes" to JsonArray(athletes),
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

    @Test
    fun `without sport packs in the index nothing changes`() =
        runTest {
            val content = repository().also { it.load() }
            assertTrue(content.sportPacks.value.isEmpty())
            assertEquals(
                content.packs.value.values
                    .flatMap { it.athletes },
                content.athletes(),
            )
        }

    @Test
    fun `install checks id, sport, athletes and version, and survives a reload`() =
        runTest {
            val stars = ref("cricket-stars", true)
            val content = repository()
            content.load()
            assertTrue(content.installSportPack(stars, packFile("cricket-stars", listOf("Q1", "Q2"))))
            assertTrue(File(cacheDir, "sport/cricket-stars.json").exists())
            assertFalse(content.installSportPack(stars, packFile("cricket-stars", listOf("Q1"))))
            assertFalse(content.installSportPack(stars, packFile("other", listOf("Q1"), version = 2)))
            assertFalse(content.installSportPack(stars, packFile("cricket-stars", listOf("Q1"), 2, "tennis")))
            assertFalse(content.installSportPack(stars, packFile("cricket-stars", emptyList(), version = 2)))
            assertFalse(content.installSportPack(stars, "not json"))
            assertFalse(
                content.installSportPack(
                    stars.copy(path = "cricket/pack.json"),
                    packFile("cricket-stars", listOf("Q1"), 3),
                ),
            )
            assertTrue(
                content.installSportPack(stars, packFile("cricket-stars", listOf("Q1", "Q2", "Q3"), version = 2)),
            )
            assertEquals(
                3,
                content.sportPacks.value
                    .getValue("cricket-stars")
                    .athletes.size,
            )

            // Loaded only while the index lists the entry.
            assertTrue(content.installIndex(indexWith(stars)))
            val reloaded = repository().also { it.load() }
            assertEquals(
                2,
                reloaded.sportPacks.value
                    .getValue("cricket-stars")
                    .packVersion,
            )
            assertTrue(
                reloaded.sportPacks.value
                    .getValue("cricket-stars")
                    .athletes.size == 3,
            )
            File(cacheDir, "index.json").writeText(fixture("index.json"))
            assertTrue(
                repository()
                    .also { it.load() }
                    .sportPacks.value
                    .isEmpty(),
            )
        }

    @Test
    fun `one card per QID and sport with the featured pack winning`() =
        runTest {
            val stars = ref("cricket-stars", true)
            val aLeague = ref("cricket-a", false)
            val zStars = ref("zz-tennis", true, sport = "tennis")
            val content = repository().also { it.load() }
            content.installIndex(indexWith(stars, aLeague, zStars))
            content.installSportPack(aLeague, packFile("cricket-a", listOf("Q1", "Q2")))
            content.installSportPack(stars, packFile("cricket-stars", listOf("Q2", "Q3")))
            content.installSportPack(zStars, packFile("zz-tennis", listOf("Q3"), sport = "tennis"))

            val soccer =
                content.packs.value.values
                    .flatMap { it.athletes }
            val merged = content.athletes().drop(soccer.size)
            assertEquals(soccer, content.athletes().take(soccer.size))
            assertEquals(listOf("Q2", "Q3", "Q3", "Q1"), merged.map { it.id })
            assertEquals(listOf("cricket", "cricket", "tennis", "cricket"), merged.map { it.sport })
            assertEquals(
                stars.packId,
                content.sportPacks.value.keys
                    .sorted()
                    .first { it == "cricket-stars" },
            )
            assertEquals("cricket", content.packAthlete("Q1")?.sport)
            assertEquals("cricket", content.featured("Q1")?.sport)
            assertNull(content.packAthlete("Q99"))
        }

    @Test
    fun `index parses sport packs entry`() {
        val index = json.decodeFromString<ContentIndex>(indexWith(ref("cricket-stars", true)))
        assertTrue(index.sportPacks.single().usable)
    }
}
