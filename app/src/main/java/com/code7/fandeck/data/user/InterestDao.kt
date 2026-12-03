package com.code7.fandeck.data.user

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import kotlinx.coroutines.flow.Flow

enum class InterestKind(
    val value: String,
) {
    SPORT("sport"),
    TEAM("team"),
    COUNTRY("country"),
    POSITION("position"),
}

class InterestKindConverter {
    @TypeConverter
    fun toValue(kind: InterestKind): String = kind.value

    @TypeConverter
    fun fromValue(value: String): InterestKind = InterestKind.entries.first { it.value == value }
}

@Entity(tableName = "interests", primaryKeys = ["key", "kind"])
@TypeConverters(InterestKindConverter::class)
data class Interest(
    val key: String,
    val kind: InterestKind,
    val weight: Double,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)

@Dao
@TypeConverters(InterestKindConverter::class)
interface InterestDao {
    @Query("SELECT * FROM interests")
    fun all(): Flow<List<Interest>>

    @Query("SELECT * FROM interests WHERE `key` = :key AND kind = :kind")
    suspend fun get(
        key: String,
        kind: InterestKind,
    ): Interest?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(interest: Interest)

    @Query("DELETE FROM interests")
    suspend fun clear()
}
