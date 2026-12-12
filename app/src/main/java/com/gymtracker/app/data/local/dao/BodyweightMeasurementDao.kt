package com.gymtracker.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.gymtracker.app.data.local.entity.BodyweightMeasurementEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BodyweightMeasurementDao {
    @Query("SELECT * FROM bodyweight_measurements ORDER BY measuredAt DESC, id DESC")
    fun observeAll(): Flow<List<BodyweightMeasurementEntity>>

    @Query("SELECT * FROM bodyweight_measurements WHERE id = :id")
    suspend fun getById(id: String): BodyweightMeasurementEntity?

    @Query("SELECT * FROM bodyweight_measurements ORDER BY measuredAt DESC, id DESC LIMIT 1")
    suspend fun getLatest(): BodyweightMeasurementEntity?

    @Query("SELECT * FROM bodyweight_measurements WHERE measuredAt <= :at ORDER BY measuredAt DESC, id DESC LIMIT 1")
    suspend fun getLatestOnOrBefore(at: Long): BodyweightMeasurementEntity?

    @Query("SELECT * FROM bodyweight_measurements ORDER BY ABS(measuredAt - :at), CASE WHEN measuredAt <= :at THEN 0 ELSE 1 END, measuredAt DESC LIMIT 1")
    suspend fun getClosest(at: Long): BodyweightMeasurementEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(measurement: BodyweightMeasurementEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(measurements: List<BodyweightMeasurementEntity>)

    @Query("DELETE FROM bodyweight_measurements WHERE isSynthetic = 1")
    suspend fun deleteSyntheticMeasurements()

    @Update
    suspend fun update(measurement: BodyweightMeasurementEntity)

    @Query("DELETE FROM bodyweight_measurements WHERE id = :id")
    suspend fun delete(id: String)
}
