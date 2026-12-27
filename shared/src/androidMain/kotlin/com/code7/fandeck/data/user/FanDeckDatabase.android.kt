package com.code7.fandeck.data.user

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.execSQL

@Volatile
private var instance: FanDeckDatabase? = null

private val lock = Any()

/** The app's database (`fandeck.db`), on Android's own SQLite, created once per process. */
fun FanDeckDatabase.Companion.create(context: Context): FanDeckDatabase =
    instance
        ?: synchronized(lock) {
            instance ?: Room
                .databaseBuilder(context.applicationContext, FanDeckDatabase::class.java, FanDeckDatabase.NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .build()
                .also { instance = it }
        }

internal actual fun sqlMigration(
    from: Int,
    to: Int,
    vararg statements: String,
): Migration =
    object : Migration(from, to) {
        override fun migrate(db: SupportSQLiteDatabase) = statements.forEach(db::execSQL)

        override fun migrate(connection: SQLiteConnection) = statements.forEach(connection::execSQL)
    }
