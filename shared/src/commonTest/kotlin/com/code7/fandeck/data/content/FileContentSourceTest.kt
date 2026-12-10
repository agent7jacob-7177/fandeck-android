package com.code7.fandeck.data.content

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.writeString
import kotlinx.serialization.json.Json
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The content cache on kotlinx-io, on each platform's file system. */
class FileContentSourceTest {
    private val dir = Path(SystemTemporaryDirectory, "content-test-${Random.nextLong().toULong()}")

    private fun write(
        path: Path,
        text: String,
    ) {
        SystemFileSystem.createDirectories(checkNotNull(path.parent))
        SystemFileSystem.sink(path).buffered().use { it.writeString(text) }
    }

    @Test
    fun readsAFileAndFailsForAMissingOne() =
        runTest {
            write(Path(dir, "soccer", "pack.json"), "{\"é\":1}")
            val source = FileContentSource(dir)
            assertEquals("{\"é\":1}", source.read("soccer/pack.json"))
            assertFailsWith<IOException> { source.read("missing.json") }
        }

    @Test
    fun anInstalledIndexIsWrittenUnderTheCacheDirectory() =
        runTest {
            val bundled = ContentSource { throw IOException("nothing bundled") }
            val repository = ContentRepository(bundled, dir, Json { ignoreUnknownKeys = true }, Dispatchers.Unconfined)
            val raw = """{"schema_version":1,"sports":[],"packs":[]}"""
            assertTrue(repository.installIndex(raw))
            assertEquals(raw, FileContentSource(dir).read("index.json"))
            assertTrue(!SystemFileSystem.exists(Path(dir, "index.json.tmp")))
        }
}
