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
)

@Dao
interface UserDao {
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
    entities = [Favorite::class, CachedAthlete::class],
    version = 1,
    exportSchema = true,
)
abstract class FanDeckDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao

    abstract fun athleteCacheDao(): AthleteCacheDao

    companion object {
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
                            ).build()
                    instance = db
                    db
                }
    }
}
