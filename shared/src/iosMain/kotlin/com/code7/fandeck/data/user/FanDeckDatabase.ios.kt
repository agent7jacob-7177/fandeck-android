package com.code7.fandeck.data.user

import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/** The app's database at [path] (Application Support/fandeck.db), on the bundled SQLite. */
fun createFanDeckDatabase(path: String): FanDeckDatabase =
    Room
        .databaseBuilder<FanDeckDatabase>(name = path)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .addMigrations(
            FanDeckDatabase.MIGRATION_1_2,
            FanDeckDatabase.MIGRATION_2_3,
            FanDeckDatabase.MIGRATION_3_4,
            FanDeckDatabase.MIGRATION_4_5,
        ).build()

internal actual fun sqlMigration(
    from: Int,
    to: Int,
    vararg statements: String,
): Migration =
    object : Migration(from, to) {
        override fun migrate(connection: SQLiteConnection) = statements.forEach(connection::execSQL)
    }
