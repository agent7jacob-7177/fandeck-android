package com.code7.fandeck

import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Test

class AppContainerTest {
    @Serializable
    private data class Sample(
        val name: String,
        val note: String? = null,
    )

    @Test
    fun jsonIgnoresUnknownKeys() {
        val sample = AppContainer().json.decodeFromString(Sample.serializer(), """{"name":"a","extra":1}""")
        assertEquals(Sample("a"), sample)
    }
}
