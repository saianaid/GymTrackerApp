package com.gymtracker.app.data.local

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.gymtracker.app.data.catalogue.CatalogueIds
import com.gymtracker.app.di.MIGRATION_3_4
import com.gymtracker.app.di.MIGRATION_4_5
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppDatabaseMigrationTest {
    private lateinit var context: Context
    private lateinit var name: String
    private val factory = FrameworkSQLiteOpenHelperFactory()

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        name = "analytics-migration-${UUID.randomUUID()}.db"
    }

    @After fun tearDown() { context.deleteDatabase(name) }

    @Test
    fun migration3To4PreservesCompletedHistoryAndLeavesNewCardioMeasuresNull() {
        val old = factory.create(configuration(3, object : SupportSQLiteOpenHelper.Callback(3) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE exercises (id TEXT NOT NULL PRIMARY KEY)")
                db.execSQL("CREATE TABLE session_exercises (id TEXT NOT NULL PRIMARY KEY, exerciseId TEXT NOT NULL)")
                db.execSQL("CREATE TABLE cardio_entries (id TEXT NOT NULL PRIMARY KEY, sessionId TEXT NOT NULL, activityType TEXT NOT NULL, durationSeconds INTEGER NOT NULL, sortOrder INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE workout_sessions (id TEXT NOT NULL PRIMARY KEY, status TEXT NOT NULL, completedAt INTEGER)")
                db.execSQL("CREATE TABLE set_results (id TEXT NOT NULL PRIMARY KEY, actualReps INTEGER, actualWeightKg REAL)")
                db.execSQL("INSERT INTO exercises(id) VALUES('${CatalogueIds.DEADLIFTS}')")
                db.execSQL("INSERT INTO session_exercises(id,exerciseId) VALUES('exercise-1','${CatalogueIds.DEADLIFTS}')")
                db.execSQL("INSERT INTO workout_sessions(id,status,completedAt) VALUES('session-1','COMPLETED',2000)")
                db.execSQL("INSERT INTO set_results(id,actualReps,actualWeightKg) VALUES('result-1',5,100)")
                db.execSQL("INSERT INTO cardio_entries(id,sessionId,activityType,durationSeconds,sortOrder) VALUES('cardio-1','session-1','ELLIPTICAL',600,0)")
            }
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }))
        old.writableDatabase
        old.close()

        val upgraded = factory.create(configuration(4, object : SupportSQLiteOpenHelper.Callback(4) {
            override fun onCreate(db: SupportSQLiteDatabase) = Unit
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                MIGRATION_3_4.migrate(db)
            }
        }))
        val migrated = upgraded.writableDatabase
        migrated.query("SELECT status,completedAt FROM workout_sessions WHERE id='session-1'").use { cursor ->
            check(cursor.moveToFirst())
            assertEquals("COMPLETED", cursor.getString(0))
            assertEquals(2000L, cursor.getLong(1))
        }
        migrated.query("SELECT metricProfile FROM session_exercises WHERE id='exercise-1'").use { cursor ->
            check(cursor.moveToFirst())
            assertEquals("WEIGHTED_STRENGTH", cursor.getString(0))
        }
        migrated.query("SELECT actualReps,actualWeightKg FROM set_results WHERE id='result-1'").use { cursor ->
            check(cursor.moveToFirst())
            assertEquals(5, cursor.getInt(0))
            assertEquals(100.0, cursor.getDouble(1), 0.0)
        }
        migrated.query("SELECT distanceMeters,averageHeartRateBpm,maximumHeartRateBpm FROM cardio_entries WHERE id='cardio-1'").use { cursor ->
            check(cursor.moveToFirst())
            assertTrue(cursor.isNull(0))
            assertTrue(cursor.isNull(1))
            assertTrue(cursor.isNull(2))
        }
        upgraded.close()
    }

    @Test
    fun migration4To5AddsSyntheticMarkersAndVariantSnapshotsWithoutChangingExistingRows() {
        val upgraded = factory.create(configuration(4, object : SupportSQLiteOpenHelper.Callback(4) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE workout_sessions (id TEXT NOT NULL PRIMARY KEY)")
                db.execSQL("CREATE TABLE bodyweight_measurements (id TEXT NOT NULL PRIMARY KEY, measuredAt INTEGER NOT NULL, weightKg REAL NOT NULL)")
                db.execSQL("CREATE TABLE template_exercises (id TEXT NOT NULL PRIMARY KEY)")
                db.execSQL("CREATE TABLE session_exercises (id TEXT NOT NULL PRIMARY KEY)")
                db.execSQL("CREATE TABLE set_results (id TEXT NOT NULL PRIMARY KEY, actualReps INTEGER)")
                db.execSQL("INSERT INTO workout_sessions(id) VALUES('real-session')")
                db.execSQL("INSERT INTO bodyweight_measurements(id,measuredAt,weightKg) VALUES('real-measurement',1000,80.0)")
                db.execSQL("INSERT INTO template_exercises(id) VALUES('template-exercise')")
                db.execSQL("INSERT INTO session_exercises(id) VALUES('session-exercise')")
                db.execSQL("INSERT INTO set_results(id,actualReps) VALUES('result',5)")
            }
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }))
        val db = upgraded.writableDatabase
        MIGRATION_4_5.migrate(db)
        db.query("SELECT isSynthetic FROM workout_sessions WHERE id='real-session'").use { cursor ->
            check(cursor.moveToFirst()); assertEquals(0, cursor.getInt(0))
        }
        db.query("SELECT isSynthetic,weightKg FROM bodyweight_measurements WHERE id='real-measurement'").use { cursor ->
            check(cursor.moveToFirst()); assertEquals(0, cursor.getInt(0)); assertEquals(80.0, cursor.getDouble(1), 0.0)
        }
        db.query("SELECT actualReps,actualExecutionVariant FROM set_results WHERE id='result'").use { cursor ->
            check(cursor.moveToFirst()); assertEquals(5, cursor.getInt(0)); assertTrue(cursor.isNull(1))
        }
        upgraded.close()
    }

    private fun configuration(version: Int, callback: SupportSQLiteOpenHelper.Callback) =
        SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(name)
            .callback(callback)
            .build()
}
