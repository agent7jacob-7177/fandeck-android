package com.code7.fandeck.data.content

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.io.files.Path
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class ContentRepositoryTest {
    @Rule
    @JvmField
    val temporaryFolder = TemporaryFolder()

    private lateinit var cacheDir: File
    private lateinit var bundledSource: FakeContentSource
    private lateinit var json: Json

    @Before
    fun setUp() {
        cacheDir = temporaryFolder.root
        bundledSource = FakeContentSource()
        json =
            Json {
                ignoreUnknownKeys = true
                coerceInputValues = true
            }
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        temporaryFolder.delete()
        Dispatchers.resetMain()
    }

    /**
     * Fake ContentSource backed by a Map<String, String>.
     */
    class FakeContentSource : ContentSource {
        private val data = mutableMapOf<String, String>()

        fun put(
            path: String,
            content: String,
        ) {
            data[path] = content
        }

        fun putAll(m: Map<String, String>) {
            data.putAll(m)
        }

        override suspend fun read(path: String): String {
            val content = data[path]
            if (content == null) {
                throw IOException("File not found: $path")
            }
            return content
        }

        fun size(): Int = data.size
    }

    // ── Helpers ──

    private fun readFixture(path: String): String =
        javaClass.getResource("/fixtures/$path")?.readText()
            ?: throw IllegalArgumentException("Resource not found: fixtures/$path")

    private fun loadIndex(): String = readFixture("index.json")

    private fun loadSoccerPack(): String = readFixture("soccer/pack.json")

    private fun makeVersion2Pack(raw: String): String {
        val obj = json.parseToJsonElement(raw).jsonObject.toMutableMap()
        obj["pack_version"] = kotlinx.serialization.json.JsonPrimitive(2)
        return json.encodeToString(
            kotlinx.serialization.json.JsonObject
                .serializer(),
            JsonObject(obj),
        )
    }

    private fun newRepository(
        bundled: ContentSource = bundledSource,
        cacheDir: File = this.cacheDir,
    ): ContentRepository =
        ContentRepository(
            bundled,
            Path(cacheDir.path),
            json,
            Dispatchers.Unconfined,
        )

    // ── Tests ──

    @Test
    fun `load() loads index with 5 sports from bundled`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())

            val repo = newRepository()
            repo.load()

            val idx = repo.index.value!!
            assertEquals("index should have 5 sports", 5, idx.sports.size)
        }

    @Test
    fun `load() packs soccer has 3 athletes`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())

            val repo = newRepository()
            repo.load()

            val packs = repo.packs.value
            val soccerPack = packs["soccer"]
            assertNotNull(soccerPack)
            assertEquals(3, soccerPack!!.athletes.size)
        }

    @Test
    fun `load() featured Q615 returns Messi`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())

            val repo = newRepository()
            repo.load()

            val athlete = repo.featured("Q615")
            assertNotNull(athlete)
            assertEquals("Lionel Messi", athlete!!.name)
        }

    @Test
    fun `load() featured Q0 returns null`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())

            val repo = newRepository()
            repo.load()

            assertNull(repo.featured("Q0"))
        }

    @Test
    fun `load() sport soccer has 2 team stat keys`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())

            val repo = newRepository()
            repo.load()

            val sportConfig = repo.sport("soccer")
            assertNotNull(sportConfig)
            assertEquals(2, sportConfig!!.teamStatKeys.size)
        }

    @Test
    fun `load() sport cricket has 0 team stat keys`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())

            val repo = newRepository()
            repo.load()

            val sportConfig = repo.sport("cricket")
            assertNotNull(sportConfig)
            assertEquals(0, sportConfig!!.teamStatKeys.size)
        }

    @Test
    fun `installPack version 2 returns true and writes file`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())

            val repo = newRepository()
            repo.load()

            val version2Json = makeVersion2Pack(loadSoccerPack())
            assertTrue("installPack version 2 should return true", repo.installPack("soccer", version2Json))

            val sportDir = File(cacheDir, "soccer")
            val packFile = File(sportDir, "pack.json")
            assertTrue("pack.json should exist on disk", packFile.exists())

            val loaded = json.decodeFromString<com.code7.fandeck.data.model.Pack>(packFile.readText())
            assertEquals(2, loaded.packVersion)
        }

    @Test
    fun `installPack version 2 then new repo loads version 2`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())

            val repo = newRepository()
            repo.load()

            val version2Json = makeVersion2Pack(loadSoccerPack())
            assertTrue("installPack version 2 should return true", repo.installPack("soccer", version2Json))

            // New repository on same cacheDir
            val repo2 = newRepository(bundledSource, cacheDir)
            repo2.load()

            val pack = repo2.packs.value["soccer"]
            assertNotNull(pack)
            assertEquals(2, pack!!.packVersion)
        }

    @Test
    fun `installPack version 1 again returns false`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())

            val repo = newRepository()
            repo.load()

            // Version 1 is already loaded
            val v1Json = loadSoccerPack()
            assertFalse("installing same version should return false", repo.installPack("soccer", v1Json))
        }

    @Test
    fun `installPack empty athletes returns false`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())

            val repo = newRepository()
            repo.load()

            val emptyAthletesJson =
                """
                {
                    "schema_version": 1,
                    "pack_version": 2,
                    "sport": "soccer",
                    "generated_at": "2026-12-01T00:00:00Z",
                    "licence": "CC BY-SA 4.0",
                    "athletes": []
                }
                """.trimIndent()

            assertFalse("empty athletes should return false", repo.installPack("soccer", emptyAthletesJson))
        }

    @Test
    fun `installPack sport differs returns false`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())

            val repo = newRepository()
            repo.load()

            val version2Json = makeVersion2Pack(loadSoccerPack())
            assertFalse("sport mismatch should return false", repo.installPack("cricket", version2Json))
        }

    @Test
    fun `installPack garbage text returns false`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())

            val repo = newRepository()
            repo.load()

            assertFalse("garbage should return false", repo.installPack("soccer", "garbage not json"))
        }

    @Test
    fun `installIndex garbage text returns false`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())

            val repo = newRepository()
            repo.load()

            assertFalse("garbage index should return false", repo.installIndex("garbage not json"))
        }

    @Test
    fun `corrupt cached pack falls back to bundled`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())

            // Write corrupt cached pack
            val sportDir = File(cacheDir, "soccer")
            sportDir.mkdirs()
            File(sportDir, "pack.json").writeText("{")

            val repo = newRepository()
            repo.load()

            val pack = repo.packs.value["soccer"]
            assertNotNull(pack)
            assertEquals(3, pack!!.athletes.size)
        }

    @Test
    fun `bundled source with no pack file loads index with empty packs`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            // No soccer/pack.json provided

            val repo = newRepository()
            repo.load()

            val idx = repo.index.value!!
            assertEquals(5, idx.sports.size)
            assertTrue("packs should be empty when no pack files exist", repo.packs.value.isEmpty())
        }

    @Test
    fun `installIndex succeeds and emits`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())

            val repo = newRepository()
            repo.load()

            val newIndex =
                """
                {
                    "schema_version": 1,
                    "generated_at": "2026-12-02T00:00:00Z",
                    "sports": [
                        {
                            "id": "soccer",
                            "name": "Soccer",
                            "wikidata_sport_qids": ["Q2736"],
                            "position_label": "Position",
                            "team_stat_keys": [],
                            "card_stat_keys": []
                        }
                    ],
                    "packs": []
                }
                """.trimIndent()

            assertTrue("installIndex should return true", repo.installIndex(newIndex))

            val idx = repo.index.value!!
            assertEquals("should have 1 sport after install", 1, idx.sports.size)
        }

    @Test
    fun `installPack corrupt cached index falls back to bundled`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())

            val repo = newRepository()
            repo.load()

            // Corrupt the cached index
            File(cacheDir, "index.json").writeText("{")

            // New repo should fall back to bundled
            val repo2 = newRepository(bundledSource, cacheDir)
            repo2.load()

            val idx = repo2.index.value!!
            assertEquals(5, idx.sports.size)
        }

    @Test
    fun `installPack version 1 after installIndex with pack returns true`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())

            val repo = newRepository()
            repo.load()

            // Install a new index with a different pack version
            val newIndex =
                """
                {
                    "schema_version": 1,
                    "generated_at": "2026-12-02T00:00:00Z",
                    "sports": [
                        {
                            "id": "soccer",
                            "name": "Soccer",
                            "wikidata_sport_qids": ["Q2736"],
                            "position_label": "Position",
                            "team_stat_keys": [],
                            "card_stat_keys": []
                        }
                    ],
                    "packs": [
                        {
                            "sport": "soccer",
                            "pack_version": 1,
                            "count": 3,
                            "path": "soccer/pack.json"
                        }
                    ]
                }
                """.trimIndent()

            repo.installIndex(newIndex)

            // Now install a pack with version 2
            val version2Json = makeVersion2Pack(loadSoccerPack())
            assertTrue("should return true for version 2", repo.installPack("soccer", version2Json))
        }

    @Test
    fun `FileContentSource reads existing file`() =
        runTest {
            val testDir = temporaryFolder.newFolder("testfiles")
            val file = File(testDir, "test.txt")
            file.writeText("hello world")

            val source = FileContentSource(Path(testDir.path))
            val content = source.read("test.txt")
            assertEquals("hello world", content)
        }

    @Test
    fun `FileContentSource throws IOException for missing file`() =
        runTest {
            val testDir = temporaryFolder.root
            val source = FileContentSource(Path(testDir.path))

            try {
                source.read("nonexistent.txt")
                org.junit.Assert.fail("Should have thrown IOException")
            } catch (e: IOException) {
                assertTrue("exception message should contain path", e.message?.contains("nonexistent.txt") == true)
            }
        }

    @Test
    fun `load() leaves the index empty and does not throw when nothing can be read`() =
        runTest {
            val repo = newRepository()
            repo.load()

            assertEquals(null, repo.index.value)
            assertEquals(emptyMap<String, Any>(), repo.packs.value)
        }

    @Test
    fun `load() does not throw when the bundled index is corrupt`() =
        runTest {
            bundledSource.put("index.json", "{")

            val repo = newRepository()
            repo.load()

            assertEquals(null, repo.index.value)
        }

    @Test
    fun `installPack keeps fields this version does not know`() =
        runTest {
            bundledSource.put("index.json", loadIndex())
            val repo = newRepository()
            repo.load()
            val raw = loadSoccerPack().replaceFirst("{", "{\"future_field\": 7,")

            assertEquals(true, repo.installPack("soccer", raw))

            assertEquals(raw, File(File(cacheDir, "soccer"), "pack.json").readText())
        }

    @Test
    fun `installIndex creates the cache directory when it is missing`() =
        runTest {
            val missing = File(cacheDir, "not-there-yet")
            val repo = newRepository(cacheDir = missing)

            assertEquals(true, repo.installIndex(loadIndex()))

            assertEquals(
                5,
                newRepository(cacheDir = missing)
                    .also { it.load() }
                    .index.value
                    ?.sports
                    ?.size,
            )
        }
}
