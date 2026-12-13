package com.code7.fandeck

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppContainerTest {
    @Serializable
    private data class Sample(
        val name: String,
        val note: String? = null,
    )

    private fun container() = androidAppContainer(ApplicationProvider.getApplicationContext<Context>())

    @Test
    fun jsonIgnoresUnknownKeys() {
        val sample = container().json.decodeFromString(Sample.serializer(), """{"name":"a","extra":1}""")
        assertEquals(Sample("a"), sample)
    }

    @Test
    fun canBeCreatedTwiceAndBuildsEverything() {
        val first = container()
        val second = container()
        assertNotSame(first, second)
        for (c in listOf(first, second)) {
            c.athleteRepository
            c.userRepository
            c.interestRepository
            c.settingsRepository
            c.youTubeFeed
            c.blueskyFeed
        }
    }

    @Test
    fun readyTurnsTrueAfterStartAndIndexIsLoaded() =
        runTest(UnconfinedTestDispatcher()) {
            val c = container()
            assertFalse(c.ready.value)
            c.start()
            assertTrue(c.ready.value)
            assertEquals(
                5,
                c.contentRepository.index.value
                    ?.sports
                    ?.size,
            )
        }
}
