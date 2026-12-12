package com.gymtracker.app.data.repository

import androidx.room.withTransaction
import com.gymtracker.app.data.catalogue.CatalogueIds
import com.gymtracker.app.data.local.AppDatabase
import com.gymtracker.app.data.local.entity.BodyweightMeasurementEntity
import com.gymtracker.app.data.local.entity.CardioEntryEntity
import com.gymtracker.app.data.local.entity.SessionBlockEntity
import com.gymtracker.app.data.local.entity.SessionExerciseComponentEntity
import com.gymtracker.app.data.local.entity.SessionExerciseEntity
import com.gymtracker.app.data.local.entity.SetResultComponentEntity
import com.gymtracker.app.data.local.entity.SetResultEntity
import com.gymtracker.app.data.local.entity.WorkoutSessionEntity
import com.gymtracker.app.domain.model.ExecutionVariant
import com.gymtracker.app.domain.model.SessionStatus
import java.time.Instant
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Creates explicitly marked analytics fixtures in the user's current Room database. */
@Singleton
class SyntheticDatasetManager @Inject constructor(private val database: AppDatabase) {
    suspend fun regenerate(now: Instant = Instant.now()): Int = database.withTransaction {
        removeAll()
        val templateId = CatalogueIds.WORKOUT_TEMPLATE_1
        val template = requireNotNull(database.workoutTemplateDao().get(templateId)) { "Workout template is not installed." }
        val templateBlocks = database.workoutTemplateDao().getBlocks(template.id)
        val categories = database.categoryDao().getAll()
        val workoutDao = database.workoutSessionDao()
        val scheduledDates = schedule(now)
        val results = ArrayList<SetResultEntity>()
        val resultComponents = ArrayList<SetResultComponentEntity>()
        val sessions = ArrayList<WorkoutSessionEntity>()
        val blocks = ArrayList<SessionBlockEntity>()
        val sessionExercises = ArrayList<SessionExerciseEntity>()
        val components = ArrayList<SessionExerciseComponentEntity>()
        val cardio = ArrayList<CardioEntryEntity>()

        scheduledDates.forEachIndexed { workoutIndex, completedAt ->
            val sessionId = UUID.randomUUID().toString()
            val sessionBlocks = templateBlocks.map { block ->
                SessionBlockEntity(UUID.randomUUID().toString(), sessionId, block.type, block.sortOrder, block.rounds)
            }
            sessions += WorkoutSessionEntity(
                id = sessionId, templateId = template.id, templateCatalogVersion = template.catalogVersion,
                name = "Synthetic workout", status = SessionStatus.COMPLETED.name,
                startedAt = completedAt.minusSeconds(3600L + (workoutIndex % 4) * 420L).toEpochMilli(),
                completedAt = completedAt.toEpochMilli(), notes = null, currentBlockId = null,
                currentRoundNumber = 1, isSynthetic = true,
            )
            blocks += sessionBlocks
            templateBlocks.zip(sessionBlocks).forEach { (templateBlock, block) ->
                database.workoutTemplateDao().getExercises(templateBlock.id).forEach { templateExercise ->
                    val exercise = requireNotNull(database.exerciseDao().getById(templateExercise.exerciseId))
                    val exerciseId = UUID.randomUUID().toString()
                    val categoryName = categoryPath(exercise.categoryId, categories)
                    val roundTargets = RoundTargetCodec.decode(templateExercise.roundTargets)
                    sessionExercises += SessionExerciseEntity(
                        id = exerciseId, blockId = block.id, exerciseId = exercise.id,
                        exerciseNameSnapshot = exercise.name, categoryNameSnapshot = categoryName,
                        tracksReps = exercise.tracksReps, tracksDuration = exercise.tracksDuration,
                        tracksWeight = exercise.tracksWeight, sortOrder = templateExercise.sortOrder,
                        firstRound = 1, isActive = true, targetReps = templateExercise.targetReps,
                        targetDurationSeconds = templateExercise.targetDurationSeconds,
                        targetWeightKg = templateExercise.targetWeightKg,
                        metricProfile = exercise.metricProfile, roundTargets = templateExercise.roundTargets,
                    )
                    val exerciseComponents = database.exerciseDao().getComponents(exercise.id)
                    components += exerciseComponents.map { SessionExerciseComponentEntity(exerciseId, it.position, it.name) }
                    (1..block.rounds).forEach { round ->
                        val values = actualValues(exercise.id, round, workoutIndex, exercise.tracksReps, exercise.tracksDuration, exercise.tracksWeight, roundTargets[round]?.executionVariant)
                        val resultId = UUID.randomUUID().toString()
                        results += SetResultEntity(
                            id = resultId, sessionExerciseId = exerciseId, roundNumber = round,
                            actualReps = values.reps, actualDurationSeconds = values.seconds,
                            actualWeightKg = values.weight, isCompleted = true,
                            completedAt = completedAt.toEpochMilli(), actualExecutionVariant = values.variant?.name,
                        )
                        if (exercise.id == CatalogueIds.SIX_PLANK_VARIATIONS) {
                            exerciseComponents.forEach { component ->
                                resultComponents += SetResultComponentEntity(
                                    resultId, exerciseId, component.position,
                                    (34 + workoutIndex / 7 * 3 + component.position * 2 + (workoutIndex % 3)).coerceAtMost(95),
                                )
                            }
                        }
                    }
                }
            }
            if (workoutIndex % 5 == 1 || workoutIndex % 7 == 4) {
                cardio += CardioEntryEntity(
                    id = UUID.randomUUID().toString(), sessionId = sessionId,
                    activityType = if (workoutIndex % 2 == 0) "ELLIPTICAL" else "SPINNING",
                    durationSeconds = 780 + (workoutIndex % 6) * 150, sortOrder = 0,
                    distanceMeters = if (workoutIndex % 3 == 0) null else 3200.0 + workoutIndex * 42.0,
                    averageHeartRateBpm = if (workoutIndex % 4 == 0) null else 128 + workoutIndex % 24,
                    maximumHeartRateBpm = if (workoutIndex % 4 == 0) null else 154 + workoutIndex % 20,
                )
            }
        }
        workoutDao.insertSession(sessions.first())
        sessions.drop(1).forEach { workoutDao.insertSession(it) }
        workoutDao.insertBlocks(blocks)
        workoutDao.insertExercises(sessionExercises)
        workoutDao.insertComponents(components)
        workoutDao.insertResults(results)
        workoutDao.insertResultComponents(resultComponents)
        workoutDao.insertCardio(cardio)
        database.bodyweightMeasurementDao().insertAll((0..13).map { index ->
            val measuredAt = now.minus((13 - index) * 14L, ChronoUnit.DAYS)
            val gradual = index * 0.18
            val fluctuation = listOf(0.0, 0.3, -0.2, 0.15, -0.1)[index % 5]
            BodyweightMeasurementEntity(UUID.randomUUID().toString(), measuredAt.toEpochMilli(), 78.5 - gradual + fluctuation, true)
        })
        scheduledDates.size
    }

    suspend fun removeAll() = database.withTransaction {
        val dao = database.workoutSessionDao()
        dao.getSyntheticSessions().forEach { session ->
            dao.deleteResultsForSession(session.id)
            dao.deleteCardioForSession(session.id)
            dao.deleteExerciseComponentsForSession(session.id)
            dao.deleteExercisesForSession(session.id)
            dao.deleteBlocksForSession(session.id)
            dao.deleteSession(session.id)
        }
        database.bodyweightMeasurementDao().deleteSyntheticMeasurements()
    }

    private fun schedule(now: Instant): List<Instant> {
        val counts = listOf(2, 3, 2, 3, 2, 4, 2, 3, 2, 3, 2, 4, 2, 3, 2, 3, 2, 4, 2, 3, 2, 3, 2, 4, 2, 3)
        val offsets = listOf(1, 3, 5, 6)
        val zone = ZoneId.systemDefault()
        val currentMonday = now.atZone(zone).toLocalDate().with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return counts.flatMapIndexed { week, count ->
            (0 until count).map { item ->
                val date = currentMonday.minusWeeks((25 - week).toLong()).plusDays(offsets[item].toLong())
                date.atTime(8 + (week + item) % 11, 0).atZone(zone).toInstant()
            }
        }.filter { it <= now }.sorted()
    }

    private data class Actual(val reps: Int?, val seconds: Int?, val weight: Double?, val variant: ExecutionVariant?)

    private fun actualValues(
        exerciseId: String, round: Int, index: Int, tracksReps: Boolean, tracksDuration: Boolean,
        tracksWeight: Boolean, targetVariant: ExecutionVariant?,
    ): Actual {
        val progression = (index / 8) - if (index in 32..38) 2 else 0
        val variant = when (exerciseId) {
            CatalogueIds.PULL_UPS -> when {
                round == 1 -> ExecutionVariant.REGULAR
                index % 9 == 0 -> ExecutionVariant.ASSISTED
                else -> ExecutionVariant.NEGATIVE
            }
            CatalogueIds.WEIGHTED_PUSH_UPS -> ExecutionVariant.WEIGHTED
            CatalogueIds.BODYWEIGHT_ROWS -> ExecutionVariant.BODYWEIGHT
            else -> targetVariant
        }
        val reps = when (exerciseId) {
            CatalogueIds.PULL_UPS -> if (variant == ExecutionVariant.REGULAR) (3 + progression + round % 2).coerceIn(2, 10) else (5 + progression + round % 2).coerceIn(3, 12)
            CatalogueIds.WEIGHTED_PUSH_UPS -> (9 + progression + round % 3).coerceIn(7, 17)
            CatalogueIds.DIPS -> (6 + progression + round % 2).coerceIn(4, 13)
            CatalogueIds.DEADLIFTS -> (7 + progression + round % 3).coerceIn(5, 14)
            CatalogueIds.BODYWEIGHT_ROWS -> (7 + progression + round % 2).coerceIn(5, 13)
            CatalogueIds.HIP_FLEXOR_COMPRESSION -> if (round == 2) (9 + progression / 2).coerceIn(7, 15) else null
            CatalogueIds.BOX_JUMPS -> (8 + progression / 2 + round % 2).coerceIn(6, 14)
            else -> if (tracksReps) 10 + round % 2 else null
        }.takeIf { tracksReps && !(exerciseId == CatalogueIds.HIP_FLEXOR_COMPRESSION && round != 2) }
        val seconds = when (exerciseId) {
            CatalogueIds.SIX_PLANK_VARIATIONS -> 0
            CatalogueIds.HIP_FLEXOR_COMPRESSION -> if (round != 2) (10 + index / 12 + round).coerceAtMost(19) else 0
            else -> 0
        }.takeIf { tracksDuration && it > 0 }
        val weight = when (exerciseId) {
            CatalogueIds.DEADLIFTS -> (72 + (index / 7) * 2 + round % 2 * 2).coerceAtMost(100).toDouble()
            CatalogueIds.WEIGHTED_PUSH_UPS -> 5.0
            else -> null
        }.takeIf { tracksWeight }
        return Actual(reps, seconds, weight, variant)
    }

    private fun categoryPath(id: String, categories: List<com.gymtracker.app.data.local.entity.CategoryEntity>): String {
        val byId = categories.associateBy { it.id }
        val names = mutableListOf<String>()
        var category = byId[id]
        while (category != null) { names += category.name; category = category.parentId?.let(byId::get) }
        return names.asReversed().joinToString(" / ")
    }
}
