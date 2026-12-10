package com.code7.fandeck.ui

import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.card_photo_open
import com.code7.fandeck.resources.interest_share
import com.code7.fandeck.resources.rail_extra_teams_suffix
import com.code7.fandeck.resources.rail_left_prefix
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * The strings moved from Android resources to Compose Multiplatform resources, which read the XML
 * differently: no Android quoting or `\'`, and only positional `%1$s`/`%1$d` arguments.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StringResourcesTest {
    @Test
    fun convertedStringsReadAsTheyDidOnAndroid() =
        runBlocking {
            assertEquals("Left ", getString(Res.string.rail_left_prefix))
            assertEquals(" +2", getString(Res.string.rail_extra_teams_suffix, 2))
            assertEquals("40%", getString(Res.string.interest_share, 40))
            assertEquals("Open the photo's file page", getString(Res.string.card_photo_open))
        }

    @Test
    fun noStringUsesAndroidOnlySyntax() {
        val values = File("../shared/src/commonMain/composeResources/values").listFiles().orEmpty()
        val texts =
            values.flatMap { file ->
                Regex(""">([^<]*)</(?:string|item)>""").findAll(file.readText()).map { file.name to it.groupValues[1] }
            }
        val androidOnly = Regex("""^"|"$|\\'|%[sd]|%%""")
        assertEquals(emptyList<Pair<String, String>>(), texts.filter { androidOnly.containsMatchIn(it.second) })
    }
}
