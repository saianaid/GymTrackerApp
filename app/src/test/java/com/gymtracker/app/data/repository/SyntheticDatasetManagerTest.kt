package com.gymtracker.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.gymtracker.app.data.catalogue.CatalogueIds
import com.gymtracker.app.data.catalogue.CatalogueSeeder
import com.gymtracker.app.data.local.AppDatabase
import com.gymtracker.app.data.local.entity.BodyweightMeasurementEntity
import com.gymtracker.app.domain.model.ExecutionVariant
import com.gymtracker.app.domain.model.SessionStatus
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyntheticDatasetManagerTest {
    private lateinit var database: AppDatabase
    private lateinit var manager: SyntheticDatasetManager

    @Before fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        CatalogueSeeder(database).seed()
        manager = SyntheticDatasetManager(database)
    }

    @After fun tearDown() { database.close() }

    @Test fun regenerateAndRemoveOnlyAffectMarkedSyntheticRecords() = runBlocking {
        val sessions = database.workoutSessionDao()
        val realId = RoomWorkoutSessionRepository(database).startBlank(Instant.parse("2026-12-01T10:00:00Z"))
        val realCompletedId = RoomWorkoutSessionRepository(database).startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid(), Instant.parse("2026-11-30T10:00:00Z"))
        RoomWorkoutSessionRepository(database).completeSession(realCompletedId, Instant.parse("2026-11-30T11:00:00Z"))
        val realMeasurementId = UUID.randomUUID().toString()
        database.bodyweightMeasurementDao().insert(BodyweightMeasurementEntity(realMeasurementId, 1_700_000_000_000, 81.0))

        val count = manager.regenerate(Instant.parse("2026-12-12T12:00:00Z"))
        assertTrue(count in 50..70)
        assertEquals(count, sessions.getCompletedSessions().count { it.isSynthetic })
        assertEquals(SessionStatus.IN_PROGRESS.name, sessions.getById(realId.toString())?.status)
        assertEquals(SessionStatus.COMPLETED.name, sessions.getById(realCompletedId.toString())?.status)
        assertNotNull(database.bodyweightMeasurementDao().getById(realMeasurementId))

        val pullHistory = RoomAnalyticsRepository(database).exerciseHistory(CatalogueIds.PULL_UPS.asUuid())
        val pullVariants = pullHistory!!.workouts.map { it.executionVariant }.toSet()
        assertTrue(ExecutionVariant.REGULAR in pullVariants)
        assertTrue(ExecutionVariant.NEGATIVE in pullVariants)
        assertTrue(ExecutionVariant.ASSISTED in pullVariants)
        val cardio = RoomAnalyticsRepository(database).cardioStatistics()
        assertTrue(cardio.sessionCount > 0)
        val consistency = RoomAnalyticsRepository(database).trainingConsistency(
            today = Instant.parse("2026-12-12T12:00:00Z").atZone(java.time.ZoneId.systemDefault()).toLocalDate(),
        )
        assertTrue(consistency.completedWorkoutsByWeek.values.containsAll(listOf(2, 3, 4)))
        val warmup = RoomAnalyticsRepository(database).warmupStatistics()
        assertTrue(warmup.totalHoldSeconds > 0)

        assertEquals(count, manager.regenerate(Instant.parse("2026-12-12T12:00:00Z")))
        assertEquals(count, sessions.getCompletedSessions().count { it.isSynthetic })
        manager.removeAll()
        assertEquals(0, sessions.getCompletedSessions().count { it.isSynthetic })
        assertFalse(sessions.getById(realId.toString())?.isSynthetic ?: true)
        assertFalse(sessions.getById(realCompletedId.toString())?.isSynthetic ?: true)
        assertNotNull(database.bodyweightMeasurementDao().getById(realMeasurementId))
        assertEquals(1, database.bodyweightMeasurementDao().observeAll().first().size)
    }

    private fun String.asUuid() = UUID.fromString(this)
}
