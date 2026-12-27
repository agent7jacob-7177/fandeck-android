package com.code7.fandeck.data.user

import android.content.Context
import android.content.res.AssetManager
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.code7.fandeck.data.user.FanDeckDatabase.Companion.MIGRATION_1_2
import com.code7.fandeck.data.user.FanDeckDatabase.Companion.MIGRATION_2_3
import com.code7.fandeck.data.user.FanDeckDatabase.Companion.MIGRATION_3_4
import com.code7.fandeck.data.user.FanDeckDatabase.Companion.MIGRATION_4_5
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationTest {
    @get:Rule
    val helper =
        MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FanDeckDatabase::class.java)

    @get:Rule
    val folder = TemporaryFolder()

    // MigrationTestHelper reads the exported schemas from assets, which unit tests do not package.
    @Before
    fun addSchemasToAssets() {
        val addAssetPath = AssetManager::class.java.getMethod("addAssetPath", String::class.java)
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val zip = folder.newFile("schemas.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            File("schemas").walk().filter { it.isFile }.forEach { schema ->
                out.putNextEntry(ZipEntry("assets/" + schema.relativeTo(File("schemas")).invariantSeparatorsPath))
                schema.inputStream().use { it.copyTo(out) }
            }
        }
        // 0 means the path was rejected.
        assertNotEquals(0, addAssetPath.invoke(assets, zip.absolutePath))
    }

    @Test
    fun migrationFrom1To2KeepsRows() =
        runTest {
            helper.createDatabase(NAME, 1).use { db ->
                db.execSQL("INSERT INTO favorites VALUES ('Q615', 'Lionel Messi', 'soccer', 42)")
                db.execSQL("INSERT INTO athlete_cache VALUES ('Q615', '{}', 7)")
            }

            // Validates the migrated tables against 2.json.
            helper.runMigrationsAndValidate(NAME, 2, true, MIGRATION_1_2).close()

            val context = ApplicationProvider.getApplicationContext<Context>()
            val db =
                Room
                    .databaseBuilder(context, FanDeckDatabase::class.java, NAME)
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .allowMainThreadQueries()
                    .build()
            try {
                assertEquals(
                    listOf(Favorite("Q615", "Lionel Messi", "soccer", 42)),
                    db
                        .userDao()
                        .favorites()
                        .first(),
                )
                assertEquals(CachedAthlete("Q615", "{}", 7), db.athleteCacheDao().get("Q615"))
                assertEquals(emptyList<Interest>(), db.interestDao().all().first())
            } finally {
                db.close()
            }
        }

    @Test
    fun migrationFrom2To3KeepsPinsAndAddsNoSpot() =
        runTest {
            helper.createDatabase(NAME, 2).use { db ->
                db.execSQL(
                    "INSERT INTO favorites (athlete_id, name, sport, added_at, notify, snapshot, slot, badge) " +
                        "VALUES ('Q615', 'Lionel Messi', 'soccer', 42, 1, NULL, 5, '+1 goal')",
                )
            }

            // Validates the migrated tables against 3.json.
            helper.runMigrationsAndValidate(NAME, 3, true, MIGRATION_2_3).close()

            val context = ApplicationProvider.getApplicationContext<Context>()
            val db =
                Room
                    .databaseBuilder(context, FanDeckDatabase::class.java, NAME)
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .allowMainThreadQueries()
                    .build()
            try {
                val pinned = Favorite("Q615", "Lionel Messi", "soccer", 42, notify = true, slot = 5, badge = "+1 goal")
                assertEquals(listOf(pinned), db.userDao().favorites().first())
                db.userDao().setSpot("Q615", 0.25f, 0.75f)
                assertEquals(
                    listOf(pinned.copy(spotX = 0.25f, spotY = 0.75f)),
                    db.userDao().favorites().first(),
                )
            } finally {
                db.close()
            }
        }

    @Test
    fun migrationFrom3To4KeepsEveryPinAndStartsWithoutRecordedChanges() =
        runTest {
            helper.createDatabase(NAME, 3).use { db ->
                db.execSQL(
                    "INSERT INTO favorites (athlete_id, name, sport, added_at, notify, snapshot, slot, badge, " +
                        "spot_x, spot_y) VALUES " +
                        "('Q615', 'Lionel Messi', 'soccer', 42, 1, '{}', 5, '+1 goal', 0.25, 0.75)",
                )
                db.execSQL(
                    "INSERT INTO favorites (athlete_id, name, sport, added_at, notify) " +
                        "VALUES ('Q213854', 'Virat Kohli', 'cricket', 43, 0)",
                )
            }

            // Validates the migrated tables against 4.json.
            helper.runMigrationsAndValidate(NAME, 4, true, MIGRATION_3_4).close()

            val context = ApplicationProvider.getApplicationContext<Context>()
            val db =
                Room
                    .databaseBuilder(context, FanDeckDatabase::class.java, NAME)
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .allowMainThreadQueries()
                    .build()
            try {
                val pins = db.userDao().favorites().first()
                assertEquals(
                    listOf(
                        Favorite("Q213854", "Virat Kohli", "cricket", 43),
                        Favorite(
                            "Q615",
                            "Lionel Messi",
                            "soccer",
                            42,
                            notify = true,
                            snapshot = "{}",
                            slot = 5,
                            badge = "+1 goal",
                            spotX = 0.25f,
                            spotY = 0.75f,
                        ),
                    ).sortedByDescending { it.addedAt },
                    pins,
                )
                assertEquals(listOf<String?>(null, null), pins.map { it.recordedChanges })
                db.userDao().setRecordedChanges("Q615", "[]")
                assertEquals("[]", db.userDao().recordedChanges("Q615"))
            } finally {
                db.close()
            }
        }

    @Test
    fun migrationFrom4To5KeepsEveryPinAndStartsWithNoAlertWaiting() =
        runTest {
            helper.createDatabase(NAME, 4).use { db ->
                db.execSQL(
                    "INSERT INTO favorites (athlete_id, name, sport, added_at, notify, snapshot, slot, badge, " +
                        "spot_x, spot_y, recorded_changes) VALUES " +
                        "('Q615', 'Lionel Messi', 'soccer', 42, 1, '{}', 5, '+1 goal', 0.25, 0.75, '[]')",
                )
            }

            // Validates the migrated tables against 5.json.
            helper.runMigrationsAndValidate(NAME, 5, true, MIGRATION_4_5).close()

            val context = ApplicationProvider.getApplicationContext<Context>()
            val db =
                Room
                    .databaseBuilder(context, FanDeckDatabase::class.java, NAME)
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .allowMainThreadQueries()
                    .build()
            try {
                val pinned =
                    Favorite(
                        "Q615",
                        "Lionel Messi",
                        "soccer",
                        42,
                        notify = true,
                        snapshot = "{}",
                        slot = 5,
                        badge = "+1 goal",
                        spotX = 0.25f,
                        spotY = 0.75f,
                        recordedChanges = "[]",
                    )
                assertEquals(listOf(pinned), db.userDao().favorites().first())
                db.userDao().update(pinned.copy(pendingAlert = "{}"))
                assertEquals("{}", db.userDao().find("Q615")?.pendingAlert)
            } finally {
                db.close()
            }
        }

    private companion object {
        const val NAME = "migration-test.db"
    }
}
