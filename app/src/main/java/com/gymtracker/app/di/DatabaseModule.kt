package com.gymtracker.app.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.gymtracker.app.data.local.AppDatabase
import com.gymtracker.app.data.catalogue.CatalogueIds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.Executors
import javax.inject.Singleton

private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE workout_sessions ADD COLUMN currentExerciseId TEXT")
        db.execSQL("ALTER TABLE set_results ADD COLUMN isSkipped INTEGER NOT NULL DEFAULT 0")
    }
}

private val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Status is stored as text. Existing in-progress sessions remain resumable;
        // SAVED_INCOMPLETE is introduced as a new value when the user saves one.
    }
}

internal val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE exercises ADD COLUMN metricProfile TEXT NOT NULL DEFAULT 'BODYWEIGHT_STRENGTH'")
        db.execSQL("ALTER TABLE session_exercises ADD COLUMN metricProfile TEXT NOT NULL DEFAULT 'BODYWEIGHT_STRENGTH'")
        db.execSQL("ALTER TABLE cardio_entries ADD COLUMN distanceMeters REAL")
        db.execSQL("ALTER TABLE cardio_entries ADD COLUMN averageHeartRateBpm INTEGER")
        db.execSQL("ALTER TABLE cardio_entries ADD COLUMN maximumHeartRateBpm INTEGER")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS bodyweight_measurements (id TEXT NOT NULL, measuredAt INTEGER NOT NULL, weightKg REAL NOT NULL, PRIMARY KEY(id))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_bodyweight_measurements_measuredAt ON bodyweight_measurements(measuredAt)")

        fun profile(name: String, ids: List<String>) {
            ids.forEach { id -> db.execSQL("UPDATE exercises SET metricProfile = ? WHERE id = ?", arrayOf(name, id)) }
        }
        profile("WEIGHTED_STRENGTH", listOf(CatalogueIds.LATERAL_RAISES, CatalogueIds.DEADLIFTS))
        profile("EXPLOSIVE", listOf(CatalogueIds.BOX_JUMPS))
        profile("REP_AND_ISOMETRIC", listOf(CatalogueIds.HIP_FLEXOR_COMPRESSION))
        profile("ISOMETRIC", listOf(CatalogueIds.SIX_PLANK_VARIATIONS, CatalogueIds.RING_HOLDS, CatalogueIds.HANDSTAND_HOLDS))
        db.execSQL(
            "UPDATE session_exercises SET metricProfile = COALESCE((SELECT exercise.metricProfile FROM exercises AS exercise WHERE exercise.id = session_exercises.exerciseId), 'UNKNOWN')",
        )
    }
}

internal val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE template_exercises ADD COLUMN roundTargets TEXT")
        db.execSQL("ALTER TABLE session_exercises ADD COLUMN roundTargets TEXT")
        db.execSQL("ALTER TABLE set_results ADD COLUMN actualExecutionVariant TEXT")
        db.execSQL("ALTER TABLE workout_sessions ADD COLUMN isSynthetic INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE bodyweight_measurements ADD COLUMN isSynthetic INTEGER NOT NULL DEFAULT 0")
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "gym_tracker.db",
        )
            .addMigrations(MIGRATION_1_2)
            .addMigrations(MIGRATION_2_3)
            .addMigrations(MIGRATION_3_4)
            .addMigrations(MIGRATION_4_5)
            .setQueryExecutor(Executors.newFixedThreadPool(2))
            .setTransactionExecutor(Executors.newSingleThreadExecutor())
            .build()
}
