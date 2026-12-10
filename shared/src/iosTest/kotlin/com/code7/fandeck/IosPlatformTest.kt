package com.code7.fandeck

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.code7.fandeck.data.content.BundleContentSource
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.settings.SettingsRepository
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.data.user.createFanDeckDatabase
import com.code7.fandeck.ui.card.formatDate
import com.code7.fandeck.ui.platform.boldHtml
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.writeString
import okio.Path.Companion.toPath
import platform.Foundation.NSBundle
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The iOS actuals on the simulator: bundled-driver Room, DataStore, bundle content, formatting. */
class IosPlatformTest {
    private val dir =
        Path(SystemTemporaryDirectory, "fandeck-ios-${Random.nextLong().toULong()}").also {
            SystemFileSystem.createDirectories(it)
        }

    @Test
    fun pinsRoundTripThroughTheBundledSqliteDatabase() =
        runTest {
            val db = createFanDeckDatabase(Path(dir, FanDeckDatabase.NAME).toString())
            try {
                val users = UserRepository(db.userDao())
                assertTrue(
                    users.pin(
                        Athlete(id = "Q615", name = "Lionel Messi", sport = "soccer", reviewed = true),
                        notify = true,
                    ),
                )
                val pin = users.pins.first().single()
                assertEquals("Q615", pin.athleteId)
                assertTrue(pin.notify)
                users.unpin("Q615")
                assertEquals(emptyList(), users.pins.first())
            } finally {
                db.close()
            }
        }

    @Test
    fun settingsPersistInTheDataStoreFile() =
        runTest {
            val store =
                PreferenceDataStoreFactory.createWithPath(
                    produceFile = { "$dir/settings.preferences_pb".toPath() },
                )
            val settings = SettingsRepository(store)
            settings.setDealtForYouHidden(true)
            assertTrue(settings.dealtForYouHidden.first())
            assertTrue(SystemFileSystem.exists(Path(dir, "settings.preferences_pb")))
        }

    @Test
    fun bundledContentIsReadFromTheBundlesContentFolder() =
        runTest {
            val file = Path(dir, "content", "soccer", "pack.json")
            SystemFileSystem.createDirectories(checkNotNull(file.parent))
            SystemFileSystem.sink(file).buffered().use { it.writeString("{}") }
            val source = BundleContentSource(checkNotNull(NSBundle.bundleWithPath(dir.toString())))
            assertEquals("{}", source.read("soccer/pack.json"))
            assertFailsWith<IOException> { source.read("index.json") }
        }

    @Test
    fun datesAreFormattedAsOnAndroid() {
        val uk = Locale("en-GB")
        assertEquals("24 Jun 1987", formatDate(PartialDate("1987-06-24"), uk))
        assertEquals("Jun 1987", formatDate(PartialDate("1987-06"), uk))
        assertEquals("1987", formatDate(PartialDate("1987"), uk))
        assertEquals("1987-02-31", formatDate(PartialDate("1987-02-31"), uk))
        assertEquals("29 Feb 2000", formatDate(PartialDate("2000-02-29"), uk))
    }

    @Test
    fun boldRunsOfTheTipAreBold() {
        val text = boldHtml("<b>Tap</b> to pick up · <b>hold</b> to pin")
        assertEquals("Tap to pick up · hold to pin", text.text)
        assertEquals(listOf("Tap", "hold"), text.spanStyles.map { text.text.substring(it.start, it.end) })
        assertTrue(text.spanStyles.all { it.item.fontWeight == FontWeight.Bold })
    }
}
