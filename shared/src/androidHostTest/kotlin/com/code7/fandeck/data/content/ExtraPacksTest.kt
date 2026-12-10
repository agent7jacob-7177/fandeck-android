package com.code7.fandeck.data.content

import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.ExtraPackRef
import com.code7.fandeck.data.model.Pack
import com.code7.fandeck.data.wikidata.WikimediaClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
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

/** Extra packs (task 534, DATA_FORMAT sections 3 and 4a): manifest parsing, install, load, merge, update. */
class ExtraPacksTest {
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

    private val wcIndex get() = fixture("wc2026/index.json")
    private val wcPack get() = fixture("soccer/wc2026.json")
    private val ref get() = json.decodeFromString<ContentIndex>(wcIndex).extraPacks.single()

    private fun repository() = ContentRepository(source, Path(cacheDir.path), json, Dispatchers.Unconfined)

    /** [raw] with its top-level keys replaced. */
    private fun edit(
        raw: String,
        vararg changes: Pair<String, JsonElement>,
    ): String {
        val obj = json.parseToJsonElement(raw).jsonObject.toMutableMap()
        changes.forEach { (key, value) -> obj[key] = value }
        return JsonObject(obj).toString()
    }

    private fun version(n: Int) = "pack_version" to JsonPrimitive(n)

    // ── Manifest parsing ──

    @Test
    fun `an old index has no extra packs and keeps its one featured pack`() {
        val index = json.decodeFromString<ContentIndex>(fixture("index.json"))
        assertEquals(emptyList<ExtraPackRef>(), index.extraPacks)
        assertEquals(listOf("soccer/pack.json"), index.packs.map { it.path })
    }

    @Test
    fun `a new index lists the extra pack and still one featured pack per sport`() {
        val index = json.decodeFromString<ContentIndex>(wcIndex)
        assertEquals(
            ExtraPackRef(
                "soccer",
                "soccer-wc2026",
                1,
                5,
                "soccer/wc2026.json",
                bundled = false,
                title = "World Cup 2026",
            ),
            index.extraPacks.single(),
        )
        assertTrue(index.extraPacks.single().usable)
        // What an app before task 534 reads from the new index: the same featured list as before.
        assertEquals(json.decodeFromString<ContentIndex>(fixture("index.json")).packs, index.packs)
    }

    @Test
    fun `the published index parses and is equal to the bundled one`() {
        val root = File(System.getProperty("user.dir")).let { if (File(it, "app").isDirectory) it else it.parentFile }
        val published = File(root, "content/v1/index.json").readText()
        val index = json.decodeFromString<ContentIndex>(published)
        assertTrue(index.extraPacks.all { it.usable })
        assertEquals(published, File(root, "app/src/main/assets/content/index.json").readText())
    }

    @Test
    fun `entries that could leave the app's directory or url are not usable`() {
        val good = ref
        assertTrue(good.usable)
        for (bad in listOf(
            good.copy(packId = "../soccer"),
            good.copy(packId = "Soccer"),
            good.copy(packId = ""),
            good.copy(path = "../wc2026.json"),
            good.copy(path = "/soccer/wc2026.json"),
            good.copy(path = "soccer/pack.json"),
            good.copy(path = "soccer/sub/wc.json"),
            good.copy(path = "cricket/wc2026.json"),
            good.copy(packVersion = 0),
            good.copy(title = " "),
        )) {
            assertFalse(bad.toString(), bad.usable)
        }
    }

    @Test
    fun `an extra pack athlete carries team and squad number, both optional`() {
        val pack = json.decodeFromString<Pack>(wcPack)
        assertEquals("soccer-wc2026", pack.packId)
        assertEquals("World Cup 2026", pack.title)
        val byId = pack.athletes.associateBy { it.id }
        assertEquals("Argentina", byId.getValue("Q21484126").team)
        assertEquals(22, byId.getValue("Q21484126").squadNumber)
        assertNull(byId.getValue("Q22279773").squadNumber)
        assertNull(
            json
                .decodeFromString<Pack>(fixture("soccer/pack.json"))
                .athletes
                .first()
                .team,
        )
    }

    // ── Install and version gating ──

    @Test
    fun `installs a new extra pack and stores the text as downloaded`() =
        runTest {
            val content = repository().also { it.load() }
            val raw = edit(wcPack, "future_key" to JsonPrimitive("kept"))
            assertTrue(content.installExtraPack(ref, raw))
            assertEquals(
                5,
                content.extraPacks.value
                    .getValue("soccer-wc2026")
                    .athletes.size,
            )
            assertEquals(raw, File(cacheDir, "extra/soccer-wc2026.json").readText())
            // The featured pack is left alone.
            assertEquals(
                3,
                content.packs.value
                    .getValue("soccer")
                    .athletes.size,
            )
            assertFalse(File(cacheDir, "soccer/pack.json").exists())
        }

    @Test
    fun `pack_version only goes up`() =
        runTest {
            val content = repository().also { it.load() }
            assertTrue(content.installExtraPack(ref, edit(wcPack, version(2))))
            assertFalse(content.installExtraPack(ref, edit(wcPack, version(2))))
            assertFalse(content.installExtraPack(ref, edit(wcPack, version(1))))
            assertTrue(content.installExtraPack(ref, edit(wcPack, version(3))))
            assertEquals(
                3,
                content.extraPacks.value
                    .getValue("soccer-wc2026")
                    .packVersion,
            )
        }

    @Test
    fun `an empty, corrupt or mismatched pack is ignored and the last good copy stays`() =
        runTest {
            val content = repository().also { it.load() }
            assertTrue(content.installExtraPack(ref, wcPack))
            val good = File(cacheDir, "extra/soccer-wc2026.json").readText()
            val rejected =
                listOf(
                    edit(wcPack, version(2), "athletes" to JsonArray(emptyList())),
                    "{",
                    "[]",
                    edit(wcPack, version(2), "pack_id" to JsonPrimitive("soccer-euro")),
                    edit(wcPack, version(2), "sport" to JsonPrimitive("cricket")),
                )
            for (raw in rejected) assertFalse(raw.take(40), content.installExtraPack(ref, raw))
            assertFalse(content.installExtraPack(ref.copy(packId = "../x"), edit(wcPack, version(2))))
            assertEquals(
                1,
                content.extraPacks.value
                    .getValue("soccer-wc2026")
                    .packVersion,
            )
            assertEquals(good, File(cacheDir, "extra/soccer-wc2026.json").readText())
        }

    // ── Load (offline) ──

    @Test
    fun `offline, the next start loads the installed copy`() =
        runTest {
            val first = repository().also { it.load() }
            assertTrue(first.installIndex(wcIndex))
            assertTrue(first.installExtraPack(ref, edit(wcPack, version(1))))

            val next = repository().also { it.load() }
            assertEquals(setOf("soccer-wc2026"), next.extraPacks.value.keys)
            assertEquals(
                3,
                next.packs.value
                    .getValue("soccer")
                    .athletes.size,
            )
        }

    @Test
    fun `an extra pack the index does not list is not loaded`() =
        runTest {
            repository().also { it.load() }.installExtraPack(ref, wcPack)
            // The installed index is still the old one, with no extra_packs.
            assertEquals(emptyMap<String, Pack>(), repository().also { it.load() }.extraPacks.value)
        }

    @Test
    fun `a corrupt or missing cached extra pack loads nothing and does not throw`() =
        runTest {
            bundled["index.json"] = wcIndex
            assertTrue(
                repository()
                    .also { it.load() }
                    .extraPacks.value
                    .isEmpty(),
            )
            File(cacheDir, "extra").mkdirs()
            File(cacheDir, "extra/soccer-wc2026.json").writeText("{")
            val content = repository().also { it.load() }
            assertTrue(content.extraPacks.value.isEmpty())
            assertEquals(
                3,
                content.packs.value
                    .getValue("soccer")
                    .athletes.size,
            )
        }

    @Test
    fun `a bundled extra pack is read as a seed, and a newer download wins over it`() =
        runTest {
            val bundledRef =
                json.parseToJsonElement(wcIndex).jsonObject.let { index ->
                    val entry =
                        index
                            .getValue("extra_packs")
                            .jsonArray
                            .single()
                            .jsonObject
                    JsonArray(listOf(JsonObject(entry + ("bundled" to JsonPrimitive(true)))))
                }
            bundled["index.json"] = edit(wcIndex, "extra_packs" to bundledRef)
            bundled["soccer/wc2026.json"] = wcPack
            val seeded = repository().also { it.load() }
            assertEquals(
                1,
                seeded.extraPacks.value
                    .getValue("soccer-wc2026")
                    .packVersion,
            )

            assertTrue(seeded.installExtraPack(ref.copy(bundled = true), edit(wcPack, version(4))))
            assertEquals(
                4,
                repository()
                    .also { it.load() }
                    .extraPacks.value
                    .getValue("soccer-wc2026")
                    .packVersion,
            )
        }

    // ── Merge ──

    @Test
    fun `merged athletes have each QID once and the featured card wins`() =
        runTest {
            val content = repository().also { it.load() }
            content.installExtraPack(ref, wcPack)
            val merged = content.athletes()
            assertEquals(merged.map { it.id }.distinct(), merged.map { it.id })
            // 3 featured + 5 extra, Messi (Q615) in both.
            assertEquals(7, merged.size)
            val messi = merged.single { it.id == "Q615" }
            assertTrue(messi.reviewed)
            assertNull(messi.team)
            assertEquals(messi, content.packAthlete("Q615"))
            assertEquals("Argentina", content.packAthlete("Q21484126")?.team)
            assertFalse(content.packAthlete("Q21484126")!!.reviewed)
            assertNull(content.packAthlete("Q1"))
        }

    // ── Updater ──

    private fun engine(
        files: Map<String, String>,
        requested: MutableList<String> = mutableListOf(),
    ) = MockEngine { request ->
        val path = request.url.encodedPath.substringAfter("/v1/")
        requested += path
        files[path]?.let { respond(it) } ?: respond("", HttpStatusCode.NotFound)
    }

    private fun updater(
        engine: MockEngine,
        content: ContentRepository,
    ) = ContentUpdater(
        WikimediaClient(engine, "1.0", Dispatchers.Unconfined),
        content,
        json,
        "https://example.test/v1/",
    )

    @Test
    fun `the updater downloads a new extra pack, then installs the index`() =
        runTest {
            val content = repository().also { it.load() }
            val requested = mutableListOf<String>()
            val result =
                updater(
                    engine(mapOf("index.json" to wcIndex, "soccer/wc2026.json" to wcPack), requested),
                    content,
                ).update()
            assertEquals(listOf("soccer-wc2026"), result.extraPacksUpdated)
            assertEquals(emptyList<String>(), result.packsUpdated)
            assertTrue(result.indexUpdated)
            assertFalse(result.failed)
            assertEquals(listOf("index.json", "soccer/wc2026.json"), requested)
            assertEquals(
                1,
                content.index.value
                    ?.extraPacks
                    ?.size,
            )
        }

    @Test
    fun `the updater skips an extra pack it already has at that version`() =
        runTest {
            bundled["index.json"] = wcIndex
            val content = repository().also { it.load() }
            content.installExtraPack(ref, wcPack)
            val requested = mutableListOf<String>()
            val result = updater(engine(mapOf("index.json" to wcIndex), requested), content).update()
            assertEquals(listOf("index.json"), requested)
            assertEquals(emptyList<String>(), result.extraPacksUpdated)
            assertFalse(result.failed)
        }

    @Test
    fun `a failed extra pack keeps the last good copy and holds the index back`() =
        runTest {
            val content = repository().also { it.load() }
            val emptyPack = edit(wcPack, "athletes" to JsonArray(emptyList()))
            for (files in listOf(
                mapOf("index.json" to wcIndex),
                mapOf(
                    "index.json" to wcIndex,
                    "soccer/wc2026.json" to emptyPack,
                ),
            )) {
                val result = updater(engine(files), content).update()
                assertTrue(result.failed)
                assertFalse(result.indexUpdated)
                assertTrue(content.extraPacks.value.isEmpty())
                assertTrue(
                    content.index.value
                        ?.extraPacks
                        .orEmpty()
                        .isEmpty(),
                )
            }
        }

    @Test
    fun `the extra pack's version is not compared with the featured pack's`() =
        runTest {
            // Featured soccer at version 1, extra pack at version 1: the extra pack is still new.
            val content = repository().also { it.load() }
            assertEquals(
                1,
                content.packs.value
                    .getValue("soccer")
                    .packVersion,
            )
            val result =
                updater(engine(mapOf("index.json" to wcIndex, "soccer/wc2026.json" to wcPack)), content).update()
            assertEquals(listOf("soccer-wc2026"), result.extraPacksUpdated)
            // And the featured pack was neither downloaded nor replaced.
            assertEquals(
                3,
                content.packs.value
                    .getValue("soccer")
                    .athletes.size,
            )
        }
}
