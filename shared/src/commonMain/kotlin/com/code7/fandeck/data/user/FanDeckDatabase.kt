package com.code7.fandeck.data.user

import androidx.room.ColumnInfo
import androidx.room.ConstructedBy
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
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
    /** JSON list of [RecordedChange] the user has not looked at yet; null when there are none. */
    @ColumnInfo(name = "recorded_changes")
    val recordedChanges: String? = null,
    /** JSON of [PendingAlert]: what a check found and the user has not been told yet; null when nothing waits. */
    @ColumnInfo(name = "pending_alert")
    val pendingAlert: String? = null,
)

/** Queries on the pin columns of `favorites`. */
interface PinDao {
    @Query("SELECT COUNT(*) FROM favorites")
    suspend fun count(): Int

    /**
     * Turning notify on drops the old snapshot, turning it off drops an alert still waiting. SQLite reads
     * `notify` here as it was before the update.
     */
    @Query(
        "UPDATE favorites SET name = :name, sport = :sport, " +
            "snapshot = CASE WHEN notify = 0 AND :notify = 1 THEN NULL ELSE snapshot END, " +
            "pending_alert = CASE WHEN :notify = 0 THEN NULL ELSE pending_alert END, " +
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

    @Query("SELECT recorded_changes FROM favorites WHERE athlete_id = :id")
    suspend fun recordedChanges(id: String): String?

    @Query("UPDATE favorites SET recorded_changes = :changes WHERE athlete_id = :id")
    suspend fun setRecordedChanges(
        id: String,
        changes: String?,
    )

    @Query("UPDATE favorites SET snapshot = :snapshot WHERE athlete_id = :id")
    suspend fun setSnapshot(
        id: String,
        snapshot: String?,
    )
}

@Dao
@Suppress("TooManyFunctions") // the queries and one-step writes of one table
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

    /** The whole row, every column, as stored. */
    @Query("SELECT * FROM favorites WHERE athlete_id = :id LIMIT 1")
    suspend fun find(id: String): Favorite?

    /** Deletes the row and returns it whole, so [restore] can put back every column. */
    @Transaction
    suspend fun takeOut(id: String): Favorite? {
        val row = find(id)
        if (row != null) remove(id)
        return row
    }

    /**
     * Puts [favorite] back as it was taken out; an existing row with the same id is kept as it is.
     * Returns false, changing nothing, when there are already [max] rows.
     */
    @Transaction
    suspend fun restore(
        favorite: Favorite,
        max: Int,
    ): Boolean {
        val exists = isFavorite(favorite.athleteId)
        val fits = exists || count() < max
        if (fits && !exists) add(favorite)
        return fits
    }

    /** Replaces the recorded changes of [id] by what [merge] makes of the stored ones, in one step. */
    @Transaction
    suspend fun mergeRecordedChanges(
        id: String,
        merge: (String?) -> String?,
    ) {
        if (isFavorite(id)) setRecordedChanges(id, merge(recordedChanges(id)))
    }

    @Update
    suspend fun update(favorite: Favorite)

    /** Replaces the row of pinned [id] by what [change] makes of the stored one, in one step. */
    @Transaction
    suspend fun edit(
        id: String,
        change: (Favorite) -> Favorite,
    ) {
        val row = find(id) ?: return
        val new = change(row)
        if (new != row) update(new)
    }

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
    version = 5,
    exportSchema = true,
)
@ConstructedBy(FanDeckDatabaseConstructor::class)
abstract class FanDeckDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao

    abstract fun athleteCacheDao(): AthleteCacheDao

    abstract fun interestDao(): InterestDao

    companion object {
        /** The database file's name, the same on Android and iOS. */
        const val NAME = "fandeck.db"

        val MIGRATION_1_2: Migration =
            sqlMigration(
                1,
                2,
                "ALTER TABLE `favorites` ADD COLUMN `notify` INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE `favorites` ADD COLUMN `snapshot` TEXT",
                "ALTER TABLE `favorites` ADD COLUMN `slot` INTEGER",
                "ALTER TABLE `favorites` ADD COLUMN `badge` TEXT",
                "CREATE TABLE IF NOT EXISTS `interests` (`key` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                    "`weight` REAL NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`key`, `kind`))",
            )

        /** Task 555: where a pinned card was dragged to, normalised to the table. */
        val MIGRATION_2_3: Migration =
            sqlMigration(
                2,
                3,
                "ALTER TABLE `favorites` ADD COLUMN `spot_x` REAL",
                "ALTER TABLE `favorites` ADD COLUMN `spot_y` REAL",
            )

        /** Task 2260: the changes an alert announced, kept until the card is opened. */
        val MIGRATION_3_4: Migration =
            sqlMigration(
                3,
                4,
                "ALTER TABLE `favorites` ADD COLUMN `recorded_changes` TEXT",
            )

        /** Task 2863: an alert that waits for the morning, or for a process that was killed before posting it. */
        val MIGRATION_4_5: Migration =
            sqlMigration(
                4,
                5,
                "ALTER TABLE `favorites` ADD COLUMN `pending_alert` TEXT",
            )
    }
}

/** Room's generated constructor of [FanDeckDatabase] for each platform. */
expect object FanDeckDatabaseConstructor : RoomDatabaseConstructor<FanDeckDatabase> {
    override fun initialize(): FanDeckDatabase
}

/**
 * A migration from [from] to [to] that runs [statements] in order. Android opens the database
 * with its own SQLite (as before the move) and migrates through `SupportSQLiteDatabase`; iOS uses
 * the bundled driver and migrates through its connection.
 */
internal expect fun sqlMigration(
    from: Int,
    to: Int,
    vararg statements: String,
): Migration
