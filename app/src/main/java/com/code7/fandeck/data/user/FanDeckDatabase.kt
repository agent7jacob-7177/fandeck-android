package com.code7.fandeck.data.user

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "favorites")
data class Favorite(
    @PrimaryKey
    @ColumnInfo(name = "athlete_id")
    val athleteId: String,
    val name: String,
    val sport: String,
    @ColumnInfo(name = "added_at")
    val addedAt: Long,
    @ColumnInfo(defaultValue = "0")
    val notify: Boolean = false,
    /** JSON of [PinSnapshot]; null until the first stats check. */
    val snapshot: String? = null,
    /** Table position; null when the card has none yet. */
    val slot: Int? = null,
    val badge: String? = null,
    /**
     * Where the card was last dragged to on the table (task 555): its centre as a fraction (0..1)
     * of the table's width and height. Null when it was never moved; both are set or neither.
     */
    @ColumnInfo(name = "spot_x")
    val spotX: Float? = null,
    @ColumnInfo(name = "spot_y")
    val spotY: Float? = null,
)

/** Queries on the pin columns of `favorites`. */
interface PinDao {
    @Query("SELECT COUNT(*) FROM favorites")
    suspend fun count(): Int

    /** Turning notify on drops the old snapshot. SQLite reads `notify` here as it was before the update. */
    @Query(
        "UPDATE favorites SET name = :name, sport = :sport, " +
            "snapshot = CASE WHEN notify = 0 AND :notify = 1 THEN NULL ELSE snapshot END, " +
            "notify = :notify WHERE athlete_id = :id",
    )
    suspend fun updatePin(
        id: String,
        name: String,
        sport: String,
        notify: Boolean,
    )

    @Query("UPDATE favorites SET slot = :slot WHERE athlete_id = :id")
    suspend fun setSlot(
        id: String,
        slot: Int?,
    )

    @Query("UPDATE favorites SET spot_x = :x, spot_y = :y WHERE athlete_id = :id")
    suspend fun setSpot(
        id: String,
        x: Float?,
        y: Float?,
    )

    @Query("UPDATE favorites SET badge = :badge WHERE athlete_id = :id")
    suspend fun setBadge(
        id: String,
        badge: String?,
    )

    @Query("UPDATE favorites SET snapshot = :snapshot WHERE athlete_id = :id")
    suspend fun setSnapshot(
        id: String,
        snapshot: String?,
    )
}

@Dao
interface UserDao : PinDao {
    @Query("SELECT * FROM favorites ORDER BY added_at DESC")
    fun favorites(): Flow<List<Favorite>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE athlete_id = :id)")
    suspend fun isFavorite(id: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(favorite: Favorite)

    @Delete
    suspend fun remove(favorite: Favorite)

    @Query("DELETE FROM favorites WHERE athlete_id = :id")
    suspend fun remove(id: String)

    /**
     * Adds the row, or updates an existing one without losing its slot, badge or date.
     * The snapshot is kept too, except when notify turns on.
     * Returns false, changing nothing, when the row is new and there are already [max] rows.
     */
    @Transaction
    suspend fun pin(
        favorite: Favorite,
        max: Int,
    ): Boolean {
        val pinned = isFavorite(favorite.athleteId)
        val fits = pinned || count() < max
        when {
            pinned -> updatePin(favorite.athleteId, favorite.name, favorite.sport, favorite.notify)
            fits -> add(favorite)
        }
        return fits
    }
}

@Entity(tableName = "athlete_cache")
data class CachedAthlete(
    @PrimaryKey
    @ColumnInfo(name = "athlete_id")
    val athleteId: String,
    val json: String,
    @ColumnInfo(name = "fetched_at")
    val fetchedAt: Long,
)

@Dao
interface AthleteCacheDao {
    @Query("SELECT * FROM athlete_cache WHERE athlete_id = :id LIMIT 1")
    suspend fun get(id: String): CachedAthlete?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entry: CachedAthlete)

    @Query("DELETE FROM athlete_cache WHERE fetched_at < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long): Int
}

@Database(
    entities = [Favorite::class, CachedAthlete::class, Interest::class],
    version = 3,
    exportSchema = true,
)
abstract class FanDeckDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao

    abstract fun athleteCacheDao(): AthleteCacheDao

    abstract fun interestDao(): InterestDao

    companion object {
        val MIGRATION_1_2 =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `favorites` ADD COLUMN `notify` INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE `favorites` ADD COLUMN `snapshot` TEXT")
                    db.execSQL("ALTER TABLE `favorites` ADD COLUMN `slot` INTEGER")
                    db.execSQL("ALTER TABLE `favorites` ADD COLUMN `badge` TEXT")
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `interests` (`key` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                            "`weight` REAL NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`key`, `kind`))",
                    )
                }
            }

        /** Task 555: where a pinned card was dragged to, normalised to the table. */
        val MIGRATION_2_3 =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `favorites` ADD COLUMN `spot_x` REAL")
                    db.execSQL("ALTER TABLE `favorites` ADD COLUMN `spot_y` REAL")
                }
            }

        @Volatile
        private var instance: FanDeckDatabase? = null

        fun create(context: Context): FanDeckDatabase =
            instance
                ?: synchronized(this) {
                    val db =
                        Room
                            .databaseBuilder(
                                context.applicationContext,
                                FanDeckDatabase::class.java,
                                "fandeck.db",
                            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                            .build()
                    instance = db
                    db
                }
    }
}
