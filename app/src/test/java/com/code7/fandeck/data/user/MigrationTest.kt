package com.code7.fandeck.data.user

import android.content.Context
import android.content.res.AssetManager
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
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
            helper.runMigrationsAndValidate(NAME, 2, true, FanDeckDatabase.MIGRATION_1_2).close()

            val context = ApplicationProvider.getApplicationContext<Context>()
            val db =
                Room
                    .databaseBuilder(context, FanDeckDatabase::class.java, NAME)
                    .addMigrations(FanDeckDatabase.MIGRATION_1_2)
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

    private companion object {
        const val NAME = "migration-test.db"
    }
}
