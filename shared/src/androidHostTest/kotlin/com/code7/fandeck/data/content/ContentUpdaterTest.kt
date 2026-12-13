package com.code7.fandeck.data.content

import com.code7.fandeck.data.wikidata.WikimediaClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.io.files.Path
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class ContentUpdaterTest {
    @Rule
    @JvmField
    val temporaryFolder = TemporaryFolder()

    private lateinit var cacheDir: File
    private lateinit var bundledSource: FakeContentSource
    private lateinit var json: Json
    private lateinit var testDispatcher: kotlinx.coroutines.test.TestDispatcher

    @Before
    fun setUp() {
        cacheDir = temporaryFolder.root
        bundledSource = FakeContentSource()
        testDispatcher = kotlinx.coroutines.test.StandardTestDispatcher()
        json =
            Json {
                ignoreUnknownKeys = true
                coerceInputValues = true
            }
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        temporaryFolder.delete()
        Dispatchers.resetMain()
    }

    /** Fake ContentSource backed by a Map<String, String>. */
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
    }

    // ── Helpers ──

    private fun readFixture(path: String): String =
        javaClass.getResource("/fixtures/$path")?.readText()
            ?: throw IllegalArgumentException("Resource not found: fixtures/$path")

    private fun loadIndex(): String = readFixture("index.json")

    private fun loadSoccerPack(): String = readFixture("soccer/pack.json")

    private fun makeVersion2Pack(raw: String): String {
        val obj = json.parseToJsonElement(raw).jsonObject.toMutableMap()
        obj["pack_version"] = JsonPrimitive(2)
        return json.encodeToString(
            JsonObject.serializer(),
            JsonObject(obj),
        )
    }

    private fun makeVersion2Index(raw: String): String {
        // Replace pack_version from 1 to 2 in the index
        return raw.replace("\"pack_version\": 1", "\"pack_version\": 2")
    }

    private fun newRepository(): ContentRepository =
        ContentRepository(
            bundledSource,
            Path(cacheDir.path),
            json,
            testDispatcher,
        )

    private fun newUpdater(
        engine: MockEngine,
        content: ContentRepository,
        baseUrl: String = "https://agent7jacob-7177.github.io/fandeck-android/content/v1/",
    ): ContentUpdater {
        val wikimediaClient = WikimediaClient(engine, "1.0", testDispatcher)
        return ContentUpdater(wikimediaClient, content, json, baseUrl)
    }

    // ── Tests ──

    /**
     * Test 1: the server has the same index and pack version 1.
     * update() returns UpdateResult with no updates, only index.json was requested.
     */
    @Test
    fun `update() same version returns no updates`() =
        runTest(testDispatcher) {
            val index = loadIndex()
            val pack = loadSoccerPack()

            // Load bundled content (version 1)
            bundledSource.put("index.json", index)
            bundledSource.put("soccer/pack.json", pack)
            val content = newRepository()
            content.load()

            val requestedPaths = mutableListOf<String>()
            val testBaseUrl = "https://agent7jacob-7177.github.io/fandeck-android/content/v1/"
            val engine =
                MockEngine { req ->
                    val fullPath = req.url.encodedPath.removePrefix("/")
                    // Extract the path portion of the baseUrl (everything after the host)
                    val baseUrlPath =
                        testBaseUrl
                            .substringAfter("://")
                            .substringAfter('/')
                    // baseUrlPath is now "fandeck-android/content/v1/"
                    val path =
                        if (fullPath.startsWith(baseUrlPath)) {
                            fullPath.substring(baseUrlPath.length).trimStart('/')
                        } else {
                            fullPath
                        }
                    requestedPaths.add(path)
                    if (path == "index.json") {
                        respond(index)
                    } else if (path == "soccer/pack.json") {
                        respond(pack)
                    } else {
                        respond("", HttpStatusCode.NotFound)
                    }
                }

            val updater = newUpdater(engine, content)
            val result = updater.update()

            assertFalse("indexUpdated should be false", result.indexUpdated)
            assertTrue("packsUpdated should be empty", result.packsUpdated.isEmpty())
            assertFalse("failed should be false", result.failed)
            // Only index.json was requested (pack version matches, so pack not requested)
            assertEquals(listOf("index.json"), requestedPaths)
        }

    /**
     * Test 2: the server's index says soccer pack_version 2 and serves a version-2 pack.
     * result has packsUpdated == listOf("soccer"), indexUpdated == true, failed == false.
     */
    @Test
    fun `update() server has version 2 pack installs it`() =
        runTest(testDispatcher) {
            val index = loadIndex()
            val pack = loadSoccerPack()
            val packV2 = makeVersion2Pack(pack)
            val indexV2 = makeVersion2Index(index)

            // Load bundled content (version 1)
            bundledSource.put("index.json", index)
            bundledSource.put("soccer/pack.json", pack)
            val content = newRepository()
            content.load()

            val requestedPaths = mutableListOf<String>()
            val testBaseUrl = "https://agent7jacob-7177.github.io/fandeck-android/content/v1/"
            val engine =
                MockEngine { req ->
                    val fullPath = req.url.encodedPath.removePrefix("/")
                    // Extract the path portion of the baseUrl (everything after the host)
                    val baseUrlPath =
                        testBaseUrl
                            .substringAfter("://")
                            .substringAfter('/')
                    // baseUrlPath is now "fandeck-android/content/v1/"
                    val path =
                        if (fullPath.startsWith(baseUrlPath)) {
                            fullPath.substring(baseUrlPath.length).trimStart('/')
                        } else {
                            fullPath
                        }
                    requestedPaths.add(path)
                    if (path == "index.json") {
                        respond(indexV2)
                    } else if (path == "soccer/pack.json") {
                        respond(packV2)
                    } else {
                        respond("", HttpStatusCode.NotFound)
                    }
                }

            val updater = newUpdater(engine, content)
            val result = updater.update()

            assertTrue("packsUpdated should contain soccer", result.packsUpdated.contains("soccer"))
            assertEquals(listOf("soccer"), result.packsUpdated)
            assertTrue("indexUpdated should be true", result.indexUpdated)
            assertFalse("failed should be false", result.failed)
            assertEquals(2, content.packs.value["soccer"]?.packVersion)
            assertEquals(listOf("index.json", "soccer/pack.json"), requestedPaths)
        }

    /**
     * Test 3: the index download answers 500. failed == true, nothing else requested.
     */
    @Test
    fun `update() index download 500 returns failed`() =
        runTest(testDispatcher) {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())
            val content = newRepository()
            content.load()

            val requestedPaths = mutableListOf<String>()
            val testBaseUrl = "https://agent7jacob-7177.github.io/fandeck-android/content/v1/"
            val engine =
                MockEngine { req ->
                    val fullPath = req.url.encodedPath.removePrefix("/")
                    // Extract the path portion of the baseUrl (everything after the host)
                    val baseUrlPath =
                        testBaseUrl
                            .substringAfter("://")
                            .substringAfter('/')
                    // baseUrlPath is now "fandeck-android/content/v1/"
                    val path =
                        if (fullPath.startsWith(baseUrlPath)) {
                            fullPath.substring(baseUrlPath.length).trimStart('/')
                        } else {
                            fullPath
                        }
                    requestedPaths.add(path)
                    respond("", HttpStatusCode.InternalServerError)
                }

            val updater = newUpdater(engine, content)
            val result = updater.update()

            assertTrue("failed should be true", result.failed)
            assertTrue("packsUpdated should be empty", result.packsUpdated.isEmpty())
            assertFalse("indexUpdated should be false", result.indexUpdated)
            // Only index.json was requested
            assertEquals(listOf("index.json"), requestedPaths)
        }

    /**
     * Test 4: the index body is garbage. failed == true.
     */
    @Test
    fun `update() index body garbage returns failed`() =
        runTest(testDispatcher) {
            bundledSource.put("index.json", loadIndex())
            bundledSource.put("soccer/pack.json", loadSoccerPack())
            val content = newRepository()
            content.load()

            val requestedPaths = mutableListOf<String>()
            val testBaseUrl = "https://agent7jacob-7177.github.io/fandeck-android/content/v1/"
            val engine =
                MockEngine { req ->
                    val fullPath = req.url.encodedPath.removePrefix("/")
                    // Extract the path portion of the baseUrl (everything after the host)
                    val baseUrlPath =
                        testBaseUrl
                            .substringAfter("://")
                            .substringAfter('/')
                    // baseUrlPath is now "fandeck-android/content/v1/"
                    val path =
                        if (fullPath.startsWith(baseUrlPath)) {
                            fullPath.substring(baseUrlPath.length).trimStart('/')
                        } else {
                            fullPath
                        }
                    requestedPaths.add(path)
                    respond("not json at all")
                }

            val updater = newUpdater(engine, content)
            val result = updater.update()

            assertTrue("failed should be true", result.failed)
            assertTrue("packsUpdated should be empty", result.packsUpdated.isEmpty())
            assertFalse("indexUpdated should be false", result.indexUpdated)
            assertEquals(listOf("index.json"), requestedPaths)
        }

    /**
     * Test 5: the index says version 2 but the pack download answers 404.
     * failed == true, packsUpdated is empty, installed pack is still version 1.
     */
    @Test
    fun `update() pack download 404 returns failed`() =
        runTest(testDispatcher) {
            val index = loadIndex()
            val pack = loadSoccerPack()
            val indexV2 = makeVersion2Index(index)

            // Load bundled content (version 1)
            bundledSource.put("index.json", index)
            bundledSource.put("soccer/pack.json", pack)
            val content = newRepository()
            content.load()

            val requestedPaths = mutableListOf<String>()
            val testBaseUrl = "https://agent7jacob-7177.github.io/fandeck-android/content/v1/"
            val engine =
                MockEngine { req ->
                    val fullPath = req.url.encodedPath.removePrefix("/")
                    // Extract the path portion of the baseUrl (everything after the host)
                    val baseUrlPath =
                        testBaseUrl
                            .substringAfter("://")
                            .substringAfter('/')
                    // baseUrlPath is now "fandeck-android/content/v1/"
                    val path =
                        if (fullPath.startsWith(baseUrlPath)) {
                            fullPath.substring(baseUrlPath.length).trimStart('/')
                        } else {
                            fullPath
                        }
                    requestedPaths.add(path)
                    if (path == "index.json") {
                        respond(indexV2)
                    } else {
                        respond("", HttpStatusCode.NotFound)
                    }
                }

            val indexBefore = content.index.value
            val updater = newUpdater(engine, content)
            val result = updater.update()

            assertTrue("failed should be true", result.failed)
            assertTrue("packsUpdated should be empty", result.packsUpdated.isEmpty())
            // The index must not run ahead of a pack that failed to install.
            assertFalse("indexUpdated should be false", result.indexUpdated)
            assertEquals(indexBefore, content.index.value)
            assertEquals(1, content.packs.value["soccer"]?.packVersion)
            assertEquals(listOf("index.json", "soccer/pack.json"), requestedPaths)
        }

    /**
     * Test 6: the index says version 2 but the served pack is still version 1 (install refuses).
     * failed == true, packsUpdated is empty.
     */
    @Test
    fun `update() pack still version 1 install refuses returns failed`() =
        runTest(testDispatcher) {
            val index = loadIndex()
            val pack = loadSoccerPack()
            val indexV2 = makeVersion2Index(index)

            // Load bundled content (version 1)
            bundledSource.put("index.json", index)
            bundledSource.put("soccer/pack.json", pack)
            val content = newRepository()
            content.load()

            val requestedPaths = mutableListOf<String>()
            val testBaseUrl = "https://agent7jacob-7177.github.io/fandeck-android/content/v1/"
            val engine =
                MockEngine { req ->
                    val fullPath = req.url.encodedPath.removePrefix("/")
                    // Extract the path portion of the baseUrl (everything after the host)
                    val baseUrlPath =
                        testBaseUrl
                            .substringAfter("://")
                            .substringAfter('/')
                    // baseUrlPath is now "fandeck-android/content/v1/"
                    val path =
                        if (fullPath.startsWith(baseUrlPath)) {
                            fullPath.substring(baseUrlPath.length).trimStart('/')
                        } else {
                            fullPath
                        }
                    requestedPaths.add(path)
                    if (path == "index.json") {
                        respond(indexV2)
                    } else {
                        respond(pack) // version 1 pack
                    }
                }

            val updater = newUpdater(engine, content)
            val result = updater.update()

            assertTrue("failed should be true", result.failed)
            assertTrue("packsUpdated should be empty", result.packsUpdated.isEmpty())
            assertEquals(1, content.packs.value["soccer"]?.packVersion)
            assertEquals(listOf("index.json", "soccer/pack.json"), requestedPaths)
        }

    /**
     * Test 7: a custom baseUrl is used for both requests.
     */
    @Test
    fun `update() custom baseUrl is used`() =
        runTest(testDispatcher) {
            val index = loadIndex()
            val pack = loadSoccerPack()

            bundledSource.put("index.json", index)
            bundledSource.put("soccer/pack.json", pack)
            val content = newRepository()
            content.load()

            val requestedHosts = mutableListOf<String>()
            val customBaseUrl = "https://custom.example.com/content/v1/"
            val engine =
                MockEngine { req ->
                    requestedHosts.add(req.url.host)
                    val fullPath = req.url.encodedPath.removePrefix("/")
                    // Extract the path portion of the baseUrl (everything after the host)
                    val baseUrlPath =
                        customBaseUrl
                            .substringAfter("://")
                            .substringAfter('/')
                    val path =
                        if (fullPath.startsWith(baseUrlPath)) {
                            fullPath.substring(baseUrlPath.length).trimStart('/')
                        } else {
                            fullPath
                        }
                    if (path == "index.json") {
                        respond(index)
                    } else if (path == "soccer/pack.json") {
                        respond(pack)
                    } else {
                        respond("", HttpStatusCode.NotFound)
                    }
                }

            val updater = newUpdater(engine, content, customBaseUrl)
            val result = updater.update()

            assertTrue("packsUpdated should be empty (same version)", result.packsUpdated.isEmpty())
            assertFalse("indexUpdated should be false", result.indexUpdated)
            assertFalse("failed should be false", result.failed)
            assertEquals(listOf("custom.example.com"), requestedHosts)
        }
}
