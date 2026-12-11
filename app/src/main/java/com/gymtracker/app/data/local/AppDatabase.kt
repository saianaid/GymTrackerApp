package com.gymtracker.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.gymtracker.app.data.local.dao.CategoryDao
import com.gymtracker.app.data.local.dao.ExerciseDao
import com.gymtracker.app.data.local.dao.WorkoutSessionDao
import com.gymtracker.app.data.local.dao.WorkoutTemplateDao
import com.gymtracker.app.data.local.entity.CategoryEntity
import com.gymtracker.app.data.local.entity.ExerciseComponentEntity
import com.gymtracker.app.data.local.entity.ExerciseEntity
import com.gymtracker.app.data.local.entity.CardioEntryEntity
import com.gymtracker.app.data.local.entity.SessionBlockEntity
import com.gymtracker.app.data.local.entity.SessionExerciseComponentEntity
import com.gymtracker.app.data.local.entity.SessionExerciseEntity
import com.gymtracker.app.data.local.entity.SetResultComponentEntity
import com.gymtracker.app.data.local.entity.SetResultEntity
import com.gymtracker.app.data.local.entity.TemplateBlockEntity
import com.gymtracker.app.data.local.entity.TemplateExerciseEntity
import com.gymtracker.app.data.local.entity.WorkoutSessionEntity
import com.gymtracker.app.data.local.entity.WorkoutTemplateEntity
import com.gymtracker.app.data.local.entity.BodyweightMeasurementEntity
import com.gymtracker.app.data.local.dao.BodyweightMeasurementDao

@Database(
    entities = [
        CategoryEntity::class,
        ExerciseEntity::class,
        ExerciseComponentEntity::class,
        WorkoutTemplateEntity::class,
        TemplateBlockEntity::class,
        TemplateExerciseEntity::class,
        WorkoutSessionEntity::class,
        SessionBlockEntity::class,
        SessionExerciseEntity::class,
        SessionExerciseComponentEntity::class,
        SetResultEntity::class,
        SetResultComponentEntity::class,
        CardioEntryEntity::class,
        BodyweightMeasurementEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun exerciseDao(): ExerciseDao
    abstract fun workoutTemplateDao(): WorkoutTemplateDao
    abstract fun workoutSessionDao(): WorkoutSessionDao
    abstract fun bodyweightMeasurementDao(): BodyweightMeasurementDao
}
