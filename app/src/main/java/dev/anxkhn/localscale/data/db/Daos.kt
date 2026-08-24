package dev.anxkhn.localscale.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import dev.anxkhn.localscale.data.model.MeasurementEntity
import dev.anxkhn.localscale.data.model.ProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY slot ASC")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles ORDER BY slot ASC")
    suspend fun getAll(): List<ProfileEntity>

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun get(id: Long): ProfileEntity?

    @Query("SELECT COUNT(*) FROM profiles")
    suspend fun count(): Int

    @Insert
    suspend fun insert(profile: ProfileEntity): Long

    @Update
    suspend fun update(profile: ProfileEntity)

    @Delete
    suspend fun delete(profile: ProfileEntity)
}

@Dao
interface MeasurementDao {
    @Query("SELECT * FROM measurements WHERE profileId = :profileId ORDER BY takenAt DESC")
    fun observeForProfile(profileId: Long): Flow<List<MeasurementEntity>>

    @Query("SELECT * FROM measurements WHERE profileId = :profileId ORDER BY takenAt DESC")
    suspend fun forProfile(profileId: Long): List<MeasurementEntity>

    @Query("SELECT * FROM measurements WHERE profileId = :profileId ORDER BY takenAt DESC LIMIT 1")
    fun observeLatest(profileId: Long): Flow<MeasurementEntity?>

    @Query("SELECT * FROM measurements WHERE id = :id")
    suspend fun get(id: Long): MeasurementEntity?

    @Query("SELECT * FROM measurements ORDER BY takenAt DESC")
    suspend fun all(): List<MeasurementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(measurement: MeasurementEntity): Long

    @Delete
    suspend fun delete(measurement: MeasurementEntity)

    @Query("DELETE FROM measurements WHERE profileId = :profileId")
    suspend fun deleteForProfile(profileId: Long)
}
