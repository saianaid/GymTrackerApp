package com.gymtracker.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.gymtracker.app.data.catalogue.CatalogueIds
import com.gymtracker.app.data.catalogue.CatalogueSeeder
import com.gymtracker.app.data.local.AppDatabase
import com.gymtracker.app.domain.model.AnalyticsDateRange
import com.gymtracker.app.domain.model.CardioActivityType
import com.gymtracker.app.domain.model.ExerciseMetricProfile
import com.gymtracker.app.domain.model.PersonalRecordType
import com.gymtracker.app.domain.model.SetResultInput
import com.gymtracker.app.domain.model.TrainingTotals
import com.gymtracker.app.domain.repository.BodyweightRepository
import com.gymtracker.app.domain.usecase.EstimatedOneRepMax
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomAnalyticsRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var sessions: RoomWorkoutSessionRepository
    private lateinit var analytics: RoomAnalyticsRepository
    private lateinit var bodyweight: BodyweightRepository

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        CatalogueSeeder(database).seed()
        sessions = RoomWorkoutSessionRepository(database)
        analytics = RoomAnalyticsRepository(database)
        bodyweight = RoomBodyweightRepository(database)
    }

    @After fun tearDown() { database.close() }

    @Test
    fun weightedAndBodyweightHistoryUseExerciseProfilesAndRecalculateRecordsAfterEditsAndDeletion() = runBlocking {
        val first = sessions.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid(), Instant.parse("2026-01-01T10:00:00Z"))
        val deadlift = exerciseInBlock(first, "SUPERSET", CatalogueIds.DEADLIFTS)
        sessions.recordResult(deadlift.id.asUuid(), 1, SetResultInput(actualReps = 5, actualWeightKg = 100.0, isCompleted = true))
        sessions.recordResult(deadlift.id.asUuid(), 2, SetResultInput(actualReps = 10, actualWeightKg = 80.0, isCompleted = true))
        val pullup = exerciseInBlock(first, "SUPERSET", CatalogueIds.PULL_UPS)
        sessions.recordResult(pullup.id.asUuid(), 1, SetResultInput(actualReps = 12, actualWeightKg = 10.0, isCompleted = true))
        sessions.completeSession(first, Instant.parse("2026-01-01T10:30:00Z"))

        val weightedHistory = requireNotNull(analytics.exerciseHistory(CatalogueIds.DEADLIFTS.asUuid(), zone = ZoneId.of("UTC")))
        assertEquals(ExerciseMetricProfile.WEIGHTED_STRENGTH, weightedHistory.profile)
        assertEquals(15, weightedHistory.workouts.single().totalRepetitions)
        assertEquals(1300.0, weightedHistory.workouts.single().externalLoadVolumeKgReps!!, 0.0)
        assertEquals(EstimatedOneRepMax.calculate(100.0, 5)!!, weightedHistory.workouts.single().bestSet!!.estimatedOneRepMaxKg!!, 0.0001)

        val second = sessions.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid(), Instant.parse("2026-01-02T10:00:00Z"))
        val secondDeadlift = exerciseInBlock(second, "SUPERSET", CatalogueIds.DEADLIFTS)
        sessions.recordResult(secondDeadlift.id.asUuid(), 1, SetResultInput(actualReps = 5, actualWeightKg = 100.0, isCompleted = true))
        sessions.recordResult(secondDeadlift.id.asUuid(), 2, SetResultInput(actualReps = 20, actualWeightKg = 100.0, isCompleted = true))
        sessions.completeSession(second, Instant.parse("2026-01-02T10:30:00Z"))

        val januaryFirstHistory = analytics.exerciseHistory(
            CatalogueIds.DEADLIFTS.asUuid(),
            AnalyticsDateRange.dates(LocalDate.parse("2026-01-01"), LocalDate.parse("2026-01-01")),
            ZoneId.of("UTC"),
        )
        assertEquals(1, januaryFirstHistory!!.workouts.size)

        var records = analytics.personalRecords(CatalogueIds.DEADLIFTS.asUuid())
        assertEquals(100.0, records.single { it.type == PersonalRecordType.MAXIMUM_EXTERNAL_WEIGHT }.value, 0.0)
        assertEquals(20.0, records.single { it.type == PersonalRecordType.MAXIMUM_REPETITIONS_PER_SET }.value, 0.0)
        assertEquals(2500.0, records.single { it.type == PersonalRecordType.HIGHEST_SESSION_VOLUME }.value, 0.0)
        assertEquals(166.6666667, records.single { it.type == PersonalRecordType.ESTIMATED_ONE_REP_MAX }.value, 0.0001)
        val pullupRecords = analytics.personalRecords(CatalogueIds.PULL_UPS.asUuid())
        assertTrue(pullupRecords.any { it.type == PersonalRecordType.MAXIMUM_ADDED_WEIGHT })
        assertFalse(pullupRecords.any { it.type == PersonalRecordType.ESTIMATED_ONE_REP_MAX || it.type == PersonalRecordType.HIGHEST_SESSION_VOLUME })

        sessions.updateCompletedResult(secondDeadlift.id.asUuid(), 2, SetResultInput(actualReps = 10, actualWeightKg = 70.0, isCompleted = true))
        records = analytics.personalRecords(CatalogueIds.DEADLIFTS.asUuid())
        assertEquals(1300.0, records.single { it.type == PersonalRecordType.HIGHEST_SESSION_VOLUME }.value, 0.0)
        sessions.deleteCompletedSession(second)
        records = analytics.personalRecords(CatalogueIds.DEADLIFTS.asUuid())
        assertEquals(first, records.single { it.type == PersonalRecordType.HIGHEST_SESSION_VOLUME }.sessionId)
        assertEquals(1300.0, records.single { it.type == PersonalRecordType.HIGHEST_SESSION_VOLUME }.value, 0.0)
    }

    @Test
    fun cardioStatisticsKeepUnavailableMeasurementsNullAndBodyweightHistoryIsIndependent() = runBlocking {
        val first = sessions.startBlank(Instant.parse("2026-02-01T10:00:00Z"))
        sessions.addCardioEntry(first, CardioActivityType.ELLIPTICAL, 600, distanceMeters = 2500.0, averageHeartRateBpm = 130, maximumHeartRateBpm = 150)
        sessions.completeSession(first, Instant.parse("2026-02-01T10:30:00Z"))
        val second = sessions.startBlank(Instant.parse("2026-02-02T10:00:00Z"))
        sessions.addCardioEntry(second, CardioActivityType.SPINNING, 1200)
        sessions.completeSession(second, Instant.parse("2026-02-02T10:30:00Z"))

        val cardio = analytics.cardioStatistics(zone = ZoneId.of("UTC"))
        assertEquals(2, cardio.sessionCount)
        assertEquals(1800L, cardio.totalDurationSeconds)
        assertEquals(900.0, cardio.averageDurationSeconds, 0.0)
        assertEquals(600L, cardio.durationByActivitySeconds[CardioActivityType.ELLIPTICAL])
        assertEquals(1200L, cardio.durationByActivitySeconds[CardioActivityType.SPINNING])
        assertEquals(2500.0, cardio.totalDistanceMeters!!, 0.0)
        assertEquals(130.0, cardio.averageHeartRateBpm!!, 0.0)
        val cardioTrainingTotals = analytics.trainingStatistics(zone = ZoneId.of("UTC")).totals
        assertNull(cardioTrainingTotals.totalRepetitions)
        assertNull(cardioTrainingTotals.externalLoadVolumeKgReps)
        assertNull(cardioTrainingTotals.addedWeightVolumeKgReps)

        val before = Instant.parse("2026-02-01T00:00:00Z")
        val after = Instant.parse("2026-02-03T00:00:00Z")
        val firstWeight = bodyweight.add(71.5, before)
        bodyweight.add(72.0, after)
        assertEquals(72.0, bodyweight.latest()!!.weightKg, 0.0)
        assertEquals(71.5, bodyweight.closestOnOrBefore(Instant.parse("2026-02-02T00:00:00Z"))!!.weightKg, 0.0)
        assertEquals(71.5, bodyweight.closest(Instant.parse("2026-02-01T12:00:00Z"))!!.weightKg, 0.0)
        bodyweight.update(firstWeight, 70.5, before)
        assertEquals(70.5, bodyweight.closestOnOrBefore(Instant.parse("2026-02-02T00:00:00Z"))!!.weightKg, 0.0)
        bodyweight.delete(firstWeight)
        assertNull(bodyweight.closestOnOrBefore(Instant.parse("2026-02-02T00:00:00Z")))
        assertEquals(1, bodyweight.observeMeasurements().first().size)
    }

    @Test
    fun consistencyUsesMondayWeeksAndDoesNotFailAnIncompleteCurrentWeek() = runBlocking {
        listOf("2024-12-30T12:00:00Z", "2025-01-01T12:00:00Z", "2025-01-04T12:00:00Z").forEach { time ->
            completeBlank(Instant.parse(time))
        }
        sessions.startBlank(Instant.parse("2025-01-06T08:00:00Z")) // Active sessions never count.

        var consistency = analytics.trainingConsistency(
            today = LocalDate.parse("2025-01-06"), zone = ZoneId.of("UTC"), weeklyTarget = 3,
        )
        assertEquals(1, consistency.qualifyingWeeks)
        assertEquals(1, consistency.evaluatedWeeks)
        assertEquals(100.0, consistency.qualifyingWeekPercentage, 0.0)
        assertEquals(1, consistency.currentConsecutiveQualifyingWeeks)
        assertEquals(LocalDate.parse("2025-01-06"), consistency.completedWorkoutsByWeek.keys.last())
        assertEquals(0, consistency.completedWorkoutsByWeek[LocalDate.parse("2025-01-06")])

        listOf("2025-01-06T09:00:00Z", "2025-01-07T09:00:00Z", "2025-01-11T09:00:00Z").forEach { time ->
            completeBlank(Instant.parse(time))
        }
        consistency = analytics.trainingConsistency(today = LocalDate.parse("2025-01-11"), zone = ZoneId.of("UTC"))
        assertEquals(2, consistency.currentConsecutiveQualifyingWeeks)
        assertEquals(2, consistency.longestConsecutiveQualifyingWeeks)
        assertEquals(2, consistency.qualifyingWeeks)
        assertEquals(2, consistency.evaluatedWeeks)
    }

    @Test
    fun warmupAnalyticsUsesSnapshotComponentsAndCompletedWorkoutsOnly() = runBlocking {
        val workout = sessions.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
        val plank = exerciseInBlock(workout, "WARMUP", CatalogueIds.SIX_PLANK_VARIATIONS)
        sessions.recordResult(
            plank.id.asUuid(), 1,
            SetResultInput(componentDurationsSeconds = (0..5).associateWith { 30 }, isCompleted = true),
        )
        sessions.completeSession(workout, Instant.parse("2026-03-01T10:30:00Z"))
        val unfinished = sessions.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
        val unfinishedPlank = exerciseInBlock(unfinished, "WARMUP", CatalogueIds.SIX_PLANK_VARIATIONS)
        sessions.recordResult(unfinishedPlank.id.asUuid(), 1, SetResultInput(componentDurationsSeconds = (0..5).associateWith { 60 }))

        val warmup = analytics.warmupStatistics(zone = ZoneId.of("UTC"))
        assertEquals(1, warmup.workoutFrequency)
        assertEquals(180L, warmup.totalHoldSeconds)
        assertEquals(30, warmup.bestSingleHoldSeconds)
        assertEquals(6, warmup.holdsByExercise.size)
        val plankRecords = analytics.personalRecords(CatalogueIds.SIX_PLANK_VARIATIONS.asUuid())
        assertEquals(30.0, plankRecords.single { it.type == PersonalRecordType.LONGEST_HOLD }.value, 0.0)
    }

    @Test
    fun trainingTotalsAndDateRangesExcludeActiveAndOutOfRangeSessions() = runBlocking {
        val session = sessions.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid(), Instant.parse("2026-04-04T10:00:00Z"))
        val deadlift = exerciseInBlock(session, "SUPERSET", CatalogueIds.DEADLIFTS)
        sessions.recordResult(deadlift.id.asUuid(), 1, SetResultInput(actualReps = 4, actualWeightKg = 90.0, isCompleted = true))
        sessions.completeSession(session, Instant.parse("2026-04-04T10:20:00Z"))
        val active = sessions.startBlank(Instant.parse("2026-04-05T10:00:00Z"))

        val statistics = analytics.trainingStatistics(
            AnalyticsDateRange.dates(LocalDate.parse("2026-04-04"), LocalDate.parse("2026-04-04")), ZoneId.of("UTC"),
        )
        assertEquals(1, statistics.totals.completedWorkouts)
        assertEquals(1, statistics.totals.completedSets)
        assertEquals(4L, requireNotNull(statistics.totals.totalRepetitions))
        assertEquals(360.0, requireNotNull(statistics.totals.externalLoadVolumeKgReps), 0.0)
        assertEquals(1200L, statistics.totals.totalTrainingSeconds)
        assertTrue(sessions.observeActiveSessions().first().any { it.id == active })
    }

    private suspend fun completeBlank(at: Instant) {
        val session = sessions.startBlank(at.minusSeconds(1800))
        sessions.completeSession(session, at)
    }

    private suspend fun exerciseInBlock(sessionId: UUID, type: String, exerciseId: String) =
        database.workoutSessionDao().getBlocks(sessionId.toString()).filter { it.type == type }
            .flatMap { database.workoutSessionDao().getExercises(it.id) }.first { it.exerciseId == exerciseId }

    private fun String.asUuid() = UUID.fromString(this)
}
