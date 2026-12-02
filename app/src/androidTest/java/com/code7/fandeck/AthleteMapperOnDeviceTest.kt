package com.code7.fandeck

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.code7.fandeck.data.wikidata.AthleteMapper
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Loads [AthleteMapper] on a real Android runtime. Its regular expressions are compiled when the
 * object loads, and Android's regex engine rejects some patterns the JVM used by unit tests accepts.
 */
@RunWith(AndroidJUnit4::class)
class AthleteMapperOnDeviceTest {
    @Test
    fun mapperLoadsOnAndroid() {
        assertEquals(emptyList<String>(), AthleteMapper.referencedIds(JsonObject(emptyMap())))
    }
}
