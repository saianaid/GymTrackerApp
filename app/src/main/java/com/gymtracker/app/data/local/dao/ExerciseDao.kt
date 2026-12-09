package com.gymtracker.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import com.gymtracker.app.data.local.entity.ExerciseComponentEntity
import com.gymtracker.app.data.local.entity.ExerciseEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercises ORDER BY name")
    fun observeAll(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun getById(id: String): ExerciseEntity?

    @Query("SELECT * FROM exercises WHERE categoryId = :categoryId ORDER BY name")
    fun observeByCategory(categoryId: String): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercise_components WHERE exerciseId = :exerciseId ORDER BY position")
    suspend fun getComponents(exerciseId: String): List<ExerciseComponentEntity>

    @Upsert
    suspend fun upsertAll(exercises: List<ExerciseEntity>)

    @Query("DELETE FROM exercise_components WHERE exerciseId = :exerciseId")
    suspend fun deleteComponents(exerciseId: String)

    @Upsert
    suspend fun upsertComponents(components: List<ExerciseComponentEntity>)

    @Query("DELETE FROM exercises WHERE id NOT IN (:retainedIds)")
    suspend fun deleteNotIn(retainedIds: List<String>)
}
