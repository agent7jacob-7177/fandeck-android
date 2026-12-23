package com.code7.fandeck.data.content

import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.Pack
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Every pack under `content/v1/` parses with the app's own models: one bad value makes a whole pack unreadable. */
class PublishedPacksTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

    private val root =
        generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "content/v1") }.first { it.exists() }

    @Test
    fun `the published index and its packs can be read by the app`() {
        val index = json.decodeFromString<ContentIndex>(File(root, "index.json").readText())
        val extras = index.extraPacks.map { Triple(it.path, it.packVersion, it.count) }
        val packs = index.packs.map { Triple(it.path, it.packVersion, it.count) } + extras
        assertTrue(packs.isNotEmpty())
        for ((path, version, count) in packs) {
            val pack = json.decodeFromString<Pack>(File(root, path).readText())
            assertEquals(path, version, pack.packVersion)
            assertEquals(path, count, pack.athletes.size)
        }
    }
}
