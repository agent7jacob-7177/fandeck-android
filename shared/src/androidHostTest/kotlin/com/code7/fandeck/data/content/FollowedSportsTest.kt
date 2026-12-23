package com.code7.fandeck.data.content

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

/** A sport switched off hides its cards (task 2038); everything shows until the app sets the choice. */
class FollowedSportsTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun fixture(path: String): String = checkNotNull(javaClass.getResource("/fixtures/$path")).readText()

    private fun loaded(): ContentRepository {
        val files = mapOf("index.json" to fixture("index.json"), "soccer/pack.json" to fixture("soccer/pack.json"))
        val repository =
            ContentRepository(
                ContentSource { files[it] ?: throw IOException("missing $it") },
                Path(temporaryFolder.newFolder("content").path),
                Json { ignoreUnknownKeys = true },
                Dispatchers.Unconfined,
            )
        return repository
    }

    @Test
    fun soccerCardsShowUntilSoccerIsSwitchedOff() =
        runTest {
            val repository = loaded().also { it.load() }
            val before = repository.athletes()
            assertTrue(before.isNotEmpty())
            val id = before.first().id

            repository.followed.value = setOf("soccer", "cricket")
            assertEquals(before, repository.athletes())
            assertNotNull(repository.packAthlete(id))

            repository.followed.value = setOf("cricket")
            assertTrue(repository.athletes().isEmpty())
            assertNull(repository.packAthlete(id))
            assertNull(repository.featured(id))

            repository.followed.value = setOf("soccer")
            assertEquals(before, repository.athletes())
        }
}
