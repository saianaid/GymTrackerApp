package com.gymtracker.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.gymtracker.app.data.local.entity.TemplateBlockEntity
import com.gymtracker.app.data.local.entity.TemplateExerciseEntity
import com.gymtracker.app.data.local.entity.WorkoutTemplateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutTemplateDao {
    @Query("SELECT * FROM workout_templates ORDER BY name")
    fun observeAll(): Flow<List<WorkoutTemplateEntity>>

    @Query("SELECT * FROM workout_templates WHERE id = :id")
    suspend fun get(id: String): WorkoutTemplateEntity?

    @Query("SELECT * FROM template_blocks WHERE templateId = :templateId ORDER BY sortOrder")
    suspend fun getBlocks(templateId: String): List<TemplateBlockEntity>

    @Query("SELECT * FROM template_exercises WHERE blockId = :blockId ORDER BY sortOrder")
    suspend fun getExercises(blockId: String): List<TemplateExerciseEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(templates: List<WorkoutTemplateEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBlocks(blocks: List<TemplateBlockEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertExercises(exercises: List<TemplateExerciseEntity>)

    @Query("DELETE FROM template_blocks WHERE templateId = :templateId")
    suspend fun deleteBlocks(templateId: String)

    @Update
    suspend fun update(template: WorkoutTemplateEntity)
}
